import {
  deriveUserIdentity,
  getAccessToken,
  parseServiceAccount,
  resolveFirebaseProjectId,
} from "../telemetry/firebase";
import { getApiControlConfig, resolveSerpApiKey } from "../telemetry/apiConfig";
import { Env, SerpQuotaMeta } from "../types";

export const SERP_MONTHLY_LIMIT = 30;
export const SERP_BURST_LIMIT = 5;
export const SERP_COOLDOWN_MS = 3 * 60 * 60 * 1000; // 3 hours

const DEFAULT_DB_URL = "https://medintelli-team-default-rtdb.firebaseio.com";
const MAX_EXTRA_MONTHLY = 1000;
const MAX_EXTRA_BURST = 100;
// Hard anti-runaway loop guard even for exempt IPs (prevents an accidental script draining all credits).
const EXEMPT_HOURLY_CAP = 150;
const HOUR_MS = 60 * 60 * 1000;

interface QuotaDocState {
  monthKey: string;
  monthUsed: number;
  burstUsed: number;
  cooldownUntilMs: number;
  hourWindowStartMs: number;
  hourUsed: number;
  updateTime?: string;
}

interface RtdbOverride {
  exempt: boolean;
  bypassCooldown: boolean;
  extraCredits: number;
  extraBurst: number;
  resetCooldownBeforeMs: number;
  expiresAtMs: number;
}

const EMPTY_OVERRIDE: RtdbOverride = {
  exempt: false,
  bypassCooldown: false,
  extraCredits: 0,
  extraBurst: 0,
  resetCooldownBeforeMs: 0,
  expiresAtMs: 0,
};

// Per-isolate fallback + serialization lock (so double-taps cannot bypass burst count).
const memoryStore = new Map<string, QuotaDocState>();
const keyLocks = new Map<string, Promise<unknown>>();
// Brief 15s cache for RTDB overrides per ipKey to keep latency fast while Console edits apply almost instantly.
const overrideCache = new Map<string, { value: RtdbOverride; fetchedAtMs: number }>();
const OVERRIDE_CACHE_TTL_MS = 15_000;

function currentMonthKey(nowMs: number): string {
  const d = new Date(nowMs);
  const y = d.getUTCFullYear();
  const m = String(d.getUTCMonth() + 1).padStart(2, "0");
  return `${y}-${m}`;
}

function secondsUntilNextMonth(nowMs: number): number {
  const d = new Date(nowMs);
  const next = Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 1, 0, 0, 0);
  return Math.max(60, Math.ceil((next - nowMs) / 1000));
}

function resolveDbUrl(env: Env): string {
  return (env.FIREBASE_DATABASE_URL ?? DEFAULT_DB_URL).trim().replace(/\/+$/, "");
}

/** Strict key sanitizer for convenience RTDB lookups (`1.2.3.4` -> `1_2_3_4`, IPv6 `:` -> `_`). */
function safeIpRtdbKey(ipAddress: string): string | null {
  const clean = ipAddress.trim().toLowerCase();
  if (!clean || clean === "unknown") return null;
  // Reject anything that isn't IPv4/IPv6 characters before encoding as a single RTDB path segment.
  if (!/^[0-9a-f.:]+$/.test(clean)) return null;
  return clean.replace(/[.:]/g, "_").slice(0, 64);
}

function parseSafeOverride(raw: unknown, nowMs: number): RtdbOverride | null {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return null;
  const obj = raw as Record<string, unknown>;

  const expiresRaw = Number(obj.expiresAtMs ?? 0);
  const expiresAtMs = Number.isFinite(expiresRaw) && expiresRaw > 0 ? Math.floor(expiresRaw) : 0;
  // Automatically disable expired overrides (fail-closed).
  if (expiresAtMs > 0 && nowMs >= expiresAtMs) return EMPTY_OVERRIDE;

  const extraCreditsRaw = Number(obj.extraCredits ?? 0);
  const extraCredits =
    Number.isFinite(extraCreditsRaw) && extraCreditsRaw > 0
      ? Math.min(MAX_EXTRA_MONTHLY, Math.floor(extraCreditsRaw))
      : 0;

  const extraBurstRaw = Number(obj.extraBurst ?? 0);
  const extraBurst =
    Number.isFinite(extraBurstRaw) && extraBurstRaw > 0
      ? Math.min(MAX_EXTRA_BURST, Math.floor(extraBurstRaw))
      : 0;

  const resetRaw = Number(obj.resetCooldownBeforeMs ?? 0);
  const resetCooldownBeforeMs =
    Number.isFinite(resetRaw) && resetRaw > 0 ? Math.floor(resetRaw) : 0;

  return {
    exempt: obj.exempt === true,
    bypassCooldown: obj.bypassCooldown === true,
    extraCredits,
    extraBurst,
    resetCooldownBeforeMs,
    expiresAtMs,
  };
}

/**
 * Loads tamper-proof IP exception / extra-credit unlocks strictly from locked Firebase RTDB
 * (".read": false, ".write": false for clients; Admin OAuth token on Worker only).
 * Matches edge-verified CF-Connecting-IP hash (`/clearstep/serpapiOverrides/{ipKey}`)
 * or owner-friendly sanitized IP key (`/clearstep/serpapiOverrides/byIp/{ip_underscored}`).
 * Zero client headers/body fields can ever influence this lookup.
 */
async function loadRtdbOverride(
  ipKey: string,
  ipAddress: string,
  env: Env,
  token: string | null,
  nowMs: number,
): Promise<RtdbOverride> {
  if (!token) return EMPTY_OVERRIDE;

  const cached = overrideCache.get(ipKey);
  if (cached && nowMs - cached.fetchedAtMs < OVERRIDE_CACHE_TTL_MS) {
    if (cached.value.expiresAtMs > 0 && nowMs >= cached.value.expiresAtMs) {
      return EMPTY_OVERRIDE;
    }
    return cached.value;
  }

  const dbUrl = resolveDbUrl(env);
  const fetchNode = async (path: string): Promise<RtdbOverride | null> => {
    try {
      const res = await fetch(`${dbUrl}${path}.json`, {
        method: "GET",
        headers: { Authorization: `Bearer ${token}` },
        signal: AbortSignal.timeout(3500),
      });
      if (!res.ok) return null;
      const json = await res.json();
      if (json === null) return null;
      return parseSafeOverride(json, nowMs);
    } catch {
      return null;
    }
  };

  // Primary lookup: salted SHA-256 ipKey; secondary convenience lookup: sanitized CF-Connecting-IP.
  let ov = await fetchNode(`/clearstep/serpapiOverrides/${encodeURIComponent(ipKey)}`);
  if (!ov) {
    const byIpKey = safeIpRtdbKey(ipAddress);
    if (byIpKey) {
      ov = await fetchNode(`/clearstep/serpapiOverrides/byIp/${encodeURIComponent(byIpKey)}`);
    }
  }

  const finalOv = ov ?? EMPTY_OVERRIDE;
  overrideCache.set(ipKey, { value: finalOv, fetchedAtMs: nowMs });
  return finalOv;
}

function normalizeState(
  raw: QuotaDocState | null,
  ov: RtdbOverride,
  nowMs: number,
): QuotaDocState {
  const mKey = currentMonthKey(nowMs);
  const monthSame = raw?.monthKey === mKey;
  let monthUsed = monthSame ? Math.max(0, raw!.monthUsed) : 0;
  let burstUsed = raw ? Math.max(0, raw.burstUsed) : 0;
  let cooldownUntilMs = raw ? Math.max(0, raw.cooldownUntilMs) : 0;
  let hourWindowStartMs = raw ? Math.max(0, raw.hourWindowStartMs) : nowMs;
  let hourUsed = raw ? Math.max(0, raw.hourUsed) : 0;

  if (nowMs - hourWindowStartMs >= HOUR_MS) {
    hourWindowStartMs = nowMs;
    hourUsed = 0;
  }

  // One-shot cooldown reset set by admin in RTDB (does not touch other users).
  if (ov.resetCooldownBeforeMs > 0 && cooldownUntilMs > 0 && cooldownUntilMs <= ov.resetCooldownBeforeMs) {
    cooldownUntilMs = 0;
    burstUsed = 0;
  }

  if (cooldownUntilMs > 0 && nowMs >= cooldownUntilMs) {
    burstUsed = 0;
    cooldownUntilMs = 0;
  }
  if (!monthSame) {
    monthUsed = 0;
    if (cooldownUntilMs === 0) burstUsed = 0;
  }

  return {
    monthKey: mKey,
    monthUsed,
    burstUsed,
    cooldownUntilMs,
    hourWindowStartMs,
    hourUsed,
    updateTime: raw?.updateTime,
  };
}

function buildMeta(
  configured: boolean,
  allowed: boolean,
  reason: SerpQuotaMeta["reason"],
  state: QuotaDocState,
  ov: RtdbOverride,
  nowMs: number,
  opts?: { usedLive?: boolean; cacheHit?: boolean; baseMonth?: number; baseBurst?: number },
): SerpQuotaMeta {
  const baseMonth = opts?.baseMonth ?? SERP_MONTHLY_LIMIT;
  const baseBurst = opts?.baseBurst ?? SERP_BURST_LIMIT;
  const effectiveMonthLimit = ov.exempt ? 9999 : baseMonth + ov.extraCredits;
  const effectiveBurstLimit = ov.exempt || ov.bypassCooldown ? 999 : baseBurst + ov.extraBurst;
  const cooldownActive = !ov.exempt && !ov.bypassCooldown && state.cooldownUntilMs > nowMs;

  const retryAfterSec =
    reason === "loop_guard"
      ? Math.max(60, Math.ceil((state.hourWindowStartMs + HOUR_MS - nowMs) / 1000))
      : reason === "monthly_limit"
        ? secondsUntilNextMonth(nowMs)
        : cooldownActive
          ? Math.max(1, Math.ceil((state.cooldownUntilMs - nowMs) / 1000))
          : 0;

  return {
    configured,
    allowed,
    reason,
    usedLive: opts?.usedLive ?? false,
    cacheHit: opts?.cacheHit ?? false,
    exempt: ov.exempt,
    monthKey: state.monthKey,
    monthUsed: state.monthUsed,
    monthLimit: effectiveMonthLimit,
    burstUsed: state.burstUsed,
    burstLimit: effectiveBurstLimit,
    cooldownUntilMs: cooldownActive ? state.cooldownUntilMs : null,
    retryAfterSec,
  };
}

function docUrlFor(projectId: string, ipKey: string): string {
  return `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/(default)/documents/clearstep/serpapi/limits/${encodeURIComponent(ipKey)}`;
}

interface FsQuotaJson {
  updateTime?: string;
  fields?: {
    monthKey?: { stringValue?: string };
    monthUsed?: { integerValue?: string };
    burstUsed?: { integerValue?: string };
    cooldownUntilMs?: { integerValue?: string };
    hourWindowStartMs?: { integerValue?: string };
    hourUsed?: { integerValue?: string };
  };
}

function parseFsQuota(json: FsQuotaJson): QuotaDocState {
  const f = json.fields ?? {};
  return {
    monthKey: f.monthKey?.stringValue ?? "",
    monthUsed: Number(f.monthUsed?.integerValue ?? "0") || 0,
    burstUsed: Number(f.burstUsed?.integerValue ?? "0") || 0,
    cooldownUntilMs: Number(f.cooldownUntilMs?.integerValue ?? "0") || 0,
    hourWindowStartMs: Number(f.hourWindowStartMs?.integerValue ?? "0") || 0,
    hourUsed: Number(f.hourUsed?.integerValue ?? "0") || 0,
    updateTime: json.updateTime,
  };
}

async function readFsQuota(
  projectId: string,
  token: string,
  ipKey: string,
): Promise<{ state: QuotaDocState | null; exists: boolean; ok: boolean }> {
  try {
    const res = await fetch(docUrlFor(projectId, ipKey), {
      method: "GET",
      headers: { Authorization: `Bearer ${token}` },
      signal: AbortSignal.timeout(4500),
    });
    if (res.status === 404) return { state: null, exists: false, ok: true };
    if (!res.ok) return { state: null, exists: false, ok: false };
    const json = (await res.json()) as FsQuotaJson;
    return { state: parseFsQuota(json), exists: true, ok: true };
  } catch {
    return { state: null, exists: false, ok: false };
  }
}

async function writeFsQuota(
  projectId: string,
  token: string,
  ipKey: string,
  next: QuotaDocState,
  monthLimit: number,
  burstLimit: number,
  exempt: boolean,
  exists: boolean,
  expectedUpdateTime?: string,
): Promise<{ ok: boolean; conflict: boolean; updateTime?: string }> {
  const qs = new URLSearchParams();
  if (exists && expectedUpdateTime) {
    qs.set("currentDocument.updateTime", expectedUpdateTime);
  } else if (!exists) {
    qs.set("currentDocument.exists", "false");
  }
  const url = `${docUrlFor(projectId, ipKey)}?${qs.toString()}`;
  const body = {
    fields: {
      monthKey: { stringValue: next.monthKey },
      monthUsed: { integerValue: String(next.monthUsed) },
      burstUsed: { integerValue: String(next.burstUsed) },
      cooldownUntilMs: { integerValue: String(next.cooldownUntilMs) },
      hourWindowStartMs: { integerValue: String(next.hourWindowStartMs) },
      hourUsed: { integerValue: String(next.hourUsed) },
      monthLimit: { integerValue: String(monthLimit) },
      burstLimit: { integerValue: String(burstLimit) },
      exempt: { booleanValue: exempt },
      updatedAtMs: { integerValue: String(Date.now()) },
    },
  };
  try {
    const res = await fetch(url, {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(4500),
    });
    if (res.status === 409 || res.status === 412) {
      return { ok: false, conflict: true };
    }
    if (!res.ok) return { ok: false, conflict: false };
    const saved = (await res.json()) as { updateTime?: string };
    return { ok: true, conflict: false, updateTime: saved.updateTime };
  } catch {
    return { ok: false, conflict: false };
  }
}

async function mirrorUsageToRtdb(
  env: Env,
  token: string | null,
  ipKey: string,
  username: string,
  next: QuotaDocState,
  monthLimit: number,
  burstLimit: number,
  exempt: boolean,
): Promise<void> {
  if (!token) return;
  await fetch(`${resolveDbUrl(env)}/clearstep/serpapiUsage/${encodeURIComponent(ipKey)}.json`, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      username,
      monthKey: next.monthKey,
      monthUsed: next.monthUsed,
      monthLimit,
      burstUsed: next.burstUsed,
      burstLimit,
      cooldownUntilMs: next.cooldownUntilMs > Date.now() ? next.cooldownUntilMs : 0,
      exempt,
      updatedAtMs: Date.now(),
    }),
    signal: AbortSignal.timeout(3500),
  }).catch(() => undefined);
}

async function withKeyLock<T>(ipKey: string, fn: () => Promise<T>): Promise<T> {
  const prev = keyLocks.get(ipKey) ?? Promise.resolve();
  let release!: () => void;
  const mine = new Promise<void>((resolve) => { release = resolve; });
  const chained = prev.then(() => mine);
  keyLocks.set(ipKey, chained);
  await prev;
  try {
    return await fn();
  } finally {
    release();
    if (keyLocks.get(ipKey) === chained) keyLocks.delete(ipKey);
  }
}

function evaluateLimits(
  cur: QuotaDocState,
  ov: RtdbOverride,
  nowMs: number,
  baseMonth = SERP_MONTHLY_LIMIT,
): SerpQuotaMeta["reason"] {
  if (ov.exempt) {
    return cur.hourUsed >= EXEMPT_HOURLY_CAP ? "loop_guard" : "ok";
  }
  if (cur.monthUsed >= baseMonth + ov.extraCredits) {
    return "monthly_limit";
  }
  if (!ov.bypassCooldown && cur.cooldownUntilMs > nowMs) {
    return "cooldown";
  }
  return "ok";
}

function advanceUsage(
  cur: QuotaDocState,
  ov: RtdbOverride,
  nowMs: number,
  baseBurst = SERP_BURST_LIMIT,
): QuotaDocState {
  const effBurst = baseBurst + ov.extraBurst;
  const nextBurst = ov.exempt || ov.bypassCooldown ? 0 : cur.burstUsed + 1;
  const triggersCooldown = !ov.exempt && !ov.bypassCooldown && nextBurst >= effBurst;
  return {
    monthKey: cur.monthKey,
    monthUsed: cur.monthUsed + 1,
    burstUsed: ov.exempt || ov.bypassCooldown ? cur.burstUsed : Math.min(effBurst, nextBurst),
    cooldownUntilMs: triggersCooldown ? nowMs + SERP_COOLDOWN_MS : 0,
    hourWindowStartMs: cur.hourWindowStartMs,
    hourUsed: cur.hourUsed + 1,
  };
}

async function recordCacheHitToRtdb(request: Request, env: Env): Promise<void> {
  const sa = parseServiceAccount(env);
  if (!sa) return;
  const token = await getAccessToken(sa);
  if (!token) return;
  const { ipKey, username } = await deriveUserIdentity(request, env);
  const url = `${resolveDbUrl(env)}/clearstep/serpapiUsage/${encodeURIComponent(ipKey)}.json`;
  const prev = await fetch(url, { headers: { Authorization: `Bearer ${token}` }, signal: AbortSignal.timeout(2500) })
    .then((r) => (r.ok ? r.json() : null))
    .catch(() => null) as { cacheHits?: number } | null;
  const nextHits = (Number(prev?.cacheHits ?? 0) || 0) + 1;
  await fetch(url, {
    method: "PATCH",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify({ username, cacheHits: nextHits, updatedAtMs: Date.now() }),
    signal: AbortSignal.timeout(2500),
  }).catch(() => undefined);
}

export async function getSerpQuotaStatus(request: Request, env: Env): Promise<SerpQuotaMeta> {
  const apiCfg = await getApiControlConfig(env);
  const configured = Boolean(resolveSerpApiKey(env, apiCfg));
  const nowMs = Date.now();
  const { ipKey, ipAddress } = await deriveUserIdentity(request, env);

  let raw = memoryStore.get(ipKey) ?? null;
  let ov = EMPTY_OVERRIDE;
  const sa = parseServiceAccount(env);
  if (sa) {
    const token = await getAccessToken(sa);
    if (token) {
      const projectId = resolveFirebaseProjectId(env, sa);
      const [fsRead, rtdbOv] = await Promise.all([
        readFsQuota(projectId, token, ipKey),
        loadRtdbOverride(ipKey, ipAddress, env, token, nowMs),
      ]);
      ov = rtdbOv;
      if (fsRead.ok) {
        raw = fsRead.state;
        if (raw) memoryStore.set(ipKey, raw);
      }
    }
  }

  const state = normalizeState(raw, ov, nowMs);
  if (!configured) return buildMeta(false, false, "not_configured", state, ov, nowMs, { baseMonth: apiCfg.serpapiMonthlyLimit, baseBurst: apiCfg.serpapiBurstLimit });
  const verdict = evaluateLimits(state, ov, nowMs, apiCfg.serpapiMonthlyLimit);
  return buildMeta(true, verdict === "ok", verdict, state, ov, nowMs, { baseMonth: apiCfg.serpapiMonthlyLimit, baseBurst: apiCfg.serpapiBurstLimit });
}

/**
 * Atomically checks RTDB overrides + reserves 1 live SerpApi credit per salted IP hash.
 * Base limits follow live RTDB `/clearstep/apiConfig` (default: 30/mo, 5 burst -> 3h cooldown).
 */
export async function reserveSerpQuota(request: Request, env: Env): Promise<SerpQuotaMeta> {
  const apiCfg = await getApiControlConfig(env);
  const configured = Boolean(resolveSerpApiKey(env, apiCfg));
  const { ipKey, ipAddress, username } = await deriveUserIdentity(request, env);

  if (!configured) {
    const empty = normalizeState(memoryStore.get(ipKey) ?? null, EMPTY_OVERRIDE, Date.now());
    return buildMeta(false, false, "not_configured", empty, EMPTY_OVERRIDE, Date.now(), { baseMonth: apiCfg.serpapiMonthlyLimit, baseBurst: apiCfg.serpapiBurstLimit });
  }

  return withKeyLock(ipKey, async () => {
    const sa = parseServiceAccount(env);
    const token = sa ? await getAccessToken(sa) : null;
    const projectId = sa ? resolveFirebaseProjectId(env, sa) : "";
    const ov = await loadRtdbOverride(ipKey, ipAddress, env, token, Date.now());
    const effMonth = ov.exempt ? 9999 : apiCfg.serpapiMonthlyLimit + ov.extraCredits;
    const effBurst = ov.exempt || ov.bypassCooldown ? 999 : apiCfg.serpapiBurstLimit + ov.extraBurst;

    if (sa && token) {
      for (let attempt = 0; attempt < 2; attempt++) {
        const nowMs = Date.now();
        const fsRead = await readFsQuota(projectId, token, ipKey);
        if (!fsRead.ok) break;

        const cur = normalizeState(fsRead.state, ov, nowMs);
        const verdict = evaluateLimits(cur, ov, nowMs, apiCfg.serpapiMonthlyLimit);
        if (verdict !== "ok") {
          memoryStore.set(ipKey, cur);
          return buildMeta(true, false, verdict, cur, ov, nowMs, { baseMonth: apiCfg.serpapiMonthlyLimit, baseBurst: apiCfg.serpapiBurstLimit });
        }

        const next = advanceUsage(cur, ov, nowMs, apiCfg.serpapiBurstLimit);
        const fsWrite = await writeFsQuota(
          projectId,
          token,
          ipKey,
          next,
          effMonth,
          effBurst,
          ov.exempt,
          fsRead.exists,
          fsRead.state?.updateTime,
        );
        if (fsWrite.ok) {
          next.updateTime = fsWrite.updateTime;
          memoryStore.set(ipKey, next);
          await mirrorUsageToRtdb(env, token, ipKey, username, next, effMonth, effBurst, ov.exempt);
          return buildMeta(true, true, "ok", next, ov, nowMs, { usedLive: true, cacheHit: false, baseMonth: apiCfg.serpapiMonthlyLimit, baseBurst: apiCfg.serpapiBurstLimit });
        }
        if (!fsWrite.conflict) break;
      }
    }

    // Isolate memory fallback if Firestore is temporarily unreachable (fail-closed against abuse).
    const nowMs = Date.now();
    const cur = normalizeState(memoryStore.get(ipKey) ?? null, ov, nowMs);
    const verdict = evaluateLimits(cur, ov, nowMs, apiCfg.serpapiMonthlyLimit);
    if (verdict !== "ok") {
      return buildMeta(true, false, verdict, cur, ov, nowMs, { baseMonth: apiCfg.serpapiMonthlyLimit, baseBurst: apiCfg.serpapiBurstLimit });
    }
    const next = advanceUsage(cur, ov, nowMs, apiCfg.serpapiBurstLimit);
    memoryStore.set(ipKey, next);
    return buildMeta(true, true, "ok", next, ov, nowMs, { usedLive: true, cacheHit: false, baseMonth: apiCfg.serpapiMonthlyLimit, baseBurst: apiCfg.serpapiBurstLimit });
  });
}

/** Refunds 1 credit if an upstream SerpApi call failed due to network/5xx error (not user fault). */
export async function refundSerpQuota(request: Request, env: Env): Promise<void> {
  const { ipKey, ipAddress, username } = await deriveUserIdentity(request, env);
  await withKeyLock(ipKey, async () => {
    const nowMs = Date.now();
    const sa = parseServiceAccount(env);
    const token = sa ? await getAccessToken(sa) : null;
    const projectId = sa ? resolveFirebaseProjectId(env, sa) : "";
    const ov = await loadRtdbOverride(ipKey, ipAddress, env, token, nowMs);
    const effMonth = ov.exempt ? 9999 : SERP_MONTHLY_LIMIT + ov.extraCredits;
    const effBurst = ov.exempt || ov.bypassCooldown ? 999 : SERP_BURST_LIMIT + ov.extraBurst;

    if (sa && token) {
      const fsRead = await readFsQuota(projectId, token, ipKey);
      if (fsRead.ok && fsRead.exists && fsRead.state) {
        const cur = fsRead.state;
        const nextBurst = Math.max(0, cur.burstUsed - 1);
        const next: QuotaDocState = {
          monthKey: cur.monthKey || currentMonthKey(nowMs),
          monthUsed: Math.max(0, cur.monthUsed - 1),
          burstUsed: nextBurst,
          hourWindowStartMs: cur.hourWindowStartMs || nowMs,
          hourUsed: Math.max(0, cur.hourUsed - 1),
          cooldownUntilMs: cur.burstUsed >= effBurst && nextBurst < effBurst ? 0 : cur.cooldownUntilMs,
        };
        const fsWrite = await writeFsQuota(
          projectId,
          token,
          ipKey,
          next,
          effMonth,
          effBurst,
          ov.exempt,
          true,
          cur.updateTime,
        );
        if (fsWrite.ok) {
          next.updateTime = fsWrite.updateTime;
          memoryStore.set(ipKey, next);
          await mirrorUsageToRtdb(env, token, ipKey, username, next, effMonth, effBurst, ov.exempt);
          return;
        }
      }
    }

    const mem = memoryStore.get(ipKey);
    if (mem) {
      const nextBurst = Math.max(0, mem.burstUsed - 1);
      memoryStore.set(ipKey, {
        ...mem,
        monthUsed: Math.max(0, mem.monthUsed - 1),
        burstUsed: nextBurst,
        hourUsed: Math.max(0, mem.hourUsed - 1),
        cooldownUntilMs: mem.burstUsed >= effBurst && nextBurst < effBurst ? 0 : mem.cooldownUntilMs,
      });
    }
  });
}

export function createSerpQuotaContext(request: Request, env: Env) {
  let lastMeta: SerpQuotaMeta | null = null;
  let liveReservedThisRequest = false;
  return {
    consumeOnce: async (): Promise<SerpQuotaMeta> => {
      if (liveReservedThisRequest && lastMeta) return lastMeta;
      const meta = await reserveSerpQuota(request, env);
      lastMeta = meta;
      if (meta.allowed && meta.usedLive) liveReservedThisRequest = true;
      return meta;
    },
    refundIfNeeded: async () => {
      if (liveReservedThisRequest) {
        liveReservedThisRequest = false;
        await refundSerpQuota(request, env);
        lastMeta = null;
      }
    },
    getStatus: async (): Promise<SerpQuotaMeta> => {
      if (lastMeta) return lastMeta;
      lastMeta = await getSerpQuotaStatus(request, env);
      return lastMeta;
    },
    recordCacheHit: async () => {
      if (lastMeta && lastMeta.usedLive) return;
      const status = await getSerpQuotaStatus(request, env);
      lastMeta = { ...status, cacheHit: true, usedLive: false };
      await recordCacheHitToRtdb(request, env).catch(() => undefined);
    },
    peekMeta: (): SerpQuotaMeta | null => lastMeta,
  };
}

export type SerpQuotaContext = ReturnType<typeof createSerpQuotaContext>;
