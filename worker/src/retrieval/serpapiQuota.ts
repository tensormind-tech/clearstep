import {
  deriveUserIdentity,
  getAccessToken,
  parseServiceAccount,
  resolveFirebaseProjectId,
} from "../telemetry/firebase";
import { Env, SerpQuotaMeta } from "../types";

export const SERP_MONTHLY_LIMIT = 30;
export const SERP_BURST_LIMIT = 5;
export const SERP_COOLDOWN_MS = 3 * 60 * 60 * 1000; // 3 hours

interface QuotaDocState {
  monthKey: string;
  monthUsed: number;
  burstUsed: number;
  cooldownUntilMs: number;
  updateTime?: string;
}

// Per-isolate fallback + serialization lock (so double-taps cannot bypass burst count).
const memoryStore = new Map<string, QuotaDocState>();
const keyLocks = new Map<string, Promise<unknown>>();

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

function normalizeState(raw: QuotaDocState | null, nowMs: number): QuotaDocState {
  const mKey = currentMonthKey(nowMs);
  const monthSame = raw?.monthKey === mKey;
  let monthUsed = monthSame ? Math.max(0, raw!.monthUsed) : 0;
  let burstUsed = raw ? Math.max(0, raw.burstUsed) : 0;
  let cooldownUntilMs = raw ? Math.max(0, raw.cooldownUntilMs) : 0;

  if (cooldownUntilMs > 0 && nowMs >= cooldownUntilMs) {
    burstUsed = 0;
    cooldownUntilMs = 0;
  }
  if (!monthSame) {
    monthUsed = 0;
    // Note: keep an active short 3h cooldown across midnight month rollovers to prevent abuse.
    if (cooldownUntilMs === 0) burstUsed = 0;
  }

  return {
    monthKey: mKey,
    monthUsed,
    burstUsed,
    cooldownUntilMs,
    updateTime: raw?.updateTime,
  };
}

function buildMeta(
  configured: boolean,
  allowed: boolean,
  reason: SerpQuotaMeta["reason"],
  state: QuotaDocState,
  nowMs: number,
  opts?: { usedLive?: boolean; cacheHit?: boolean },
): SerpQuotaMeta {
  const retryAfterSec =
    reason === "monthly_limit"
      ? secondsUntilNextMonth(nowMs)
      : state.cooldownUntilMs > nowMs
        ? Math.max(1, Math.ceil((state.cooldownUntilMs - nowMs) / 1000))
        : 0;
  return {
    configured,
    allowed,
    reason,
    usedLive: opts?.usedLive ?? false,
    cacheHit: opts?.cacheHit ?? false,
    monthKey: state.monthKey,
    monthUsed: state.monthUsed,
    monthLimit: SERP_MONTHLY_LIMIT,
    burstUsed: state.burstUsed,
    burstLimit: SERP_BURST_LIMIT,
    cooldownUntilMs: state.cooldownUntilMs > nowMs ? state.cooldownUntilMs : null,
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
  };
}

function parseFsQuota(json: FsQuotaJson): QuotaDocState {
  const f = json.fields ?? {};
  return {
    monthKey: f.monthKey?.stringValue ?? "",
    monthUsed: Number(f.monthUsed?.integerValue ?? "0") || 0,
    burstUsed: Number(f.burstUsed?.integerValue ?? "0") || 0,
    cooldownUntilMs: Number(f.cooldownUntilMs?.integerValue ?? "0") || 0,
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
      monthLimit: { integerValue: String(SERP_MONTHLY_LIMIT) },
      burstLimit: { integerValue: String(SERP_BURST_LIMIT) },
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

export async function getSerpQuotaStatus(request: Request, env: Env): Promise<SerpQuotaMeta> {
  const configured = Boolean((env.SERPAPI_API_KEY ?? "").trim());
  const nowMs = Date.now();
  const { ipKey } = await deriveUserIdentity(request, env);

  let raw = memoryStore.get(ipKey) ?? null;
  const sa = parseServiceAccount(env);
  if (sa) {
    const token = await getAccessToken(sa);
    if (token) {
      const projectId = resolveFirebaseProjectId(env, sa);
      const fsRead = await readFsQuota(projectId, token, ipKey);
      if (fsRead.ok) {
        raw = fsRead.state;
        if (raw) memoryStore.set(ipKey, raw);
      }
    }
  }

  const state = normalizeState(raw, nowMs);
  if (!configured) {
    return buildMeta(false, false, "not_configured", state, nowMs);
  }
  if (state.monthUsed >= SERP_MONTHLY_LIMIT) {
    return buildMeta(true, false, "monthly_limit", state, nowMs);
  }
  if (state.cooldownUntilMs > nowMs) {
    return buildMeta(true, false, "cooldown", state, nowMs);
  }
  return buildMeta(true, true, "ok", state, nowMs);
}

/**
 * Atomically checks and reserves 1 live SerpApi credit for the caller (per salted IP hash).
 * Policy: 30 uses / UTC month; after 5 uses, enforces a 3-hour cooldown.
 */
export async function reserveSerpQuota(request: Request, env: Env): Promise<SerpQuotaMeta> {
  const configured = Boolean((env.SERPAPI_API_KEY ?? "").trim());
  const { ipKey } = await deriveUserIdentity(request, env);

  if (!configured) {
    const empty = normalizeState(memoryStore.get(ipKey) ?? null, Date.now());
    return buildMeta(false, false, "not_configured", empty, Date.now());
  }

  return withKeyLock(ipKey, async () => {
    const sa = parseServiceAccount(env);
    const token = sa ? await getAccessToken(sa) : null;
    const projectId = sa ? resolveFirebaseProjectId(env, sa) : "";

    if (sa && token) {
      // Try atomic optimistic update (up to 2 attempts on contention).
      for (let attempt = 0; attempt < 2; attempt++) {
        const nowMs = Date.now();
        const fsRead = await readFsQuota(projectId, token, ipKey);
        if (!fsRead.ok) break; // fall through to isolate memory guard

        const cur = normalizeState(fsRead.state, nowMs);
        if (cur.monthUsed >= SERP_MONTHLY_LIMIT) {
          memoryStore.set(ipKey, cur);
          return buildMeta(true, false, "monthly_limit", cur, nowMs);
        }
        if (cur.cooldownUntilMs > nowMs) {
          memoryStore.set(ipKey, cur);
          return buildMeta(true, false, "cooldown", cur, nowMs);
        }

        const nextBurst = cur.burstUsed + 1;
        const next: QuotaDocState = {
          monthKey: cur.monthKey,
          monthUsed: cur.monthUsed + 1,
          burstUsed: Math.min(SERP_BURST_LIMIT, nextBurst),
          cooldownUntilMs: nextBurst >= SERP_BURST_LIMIT ? nowMs + SERP_COOLDOWN_MS : 0,
        };

        const fsWrite = await writeFsQuota(
          projectId,
          token,
          ipKey,
          next,
          fsRead.exists,
          fsRead.state?.updateTime,
        );
        if (fsWrite.ok) {
          next.updateTime = fsWrite.updateTime;
          memoryStore.set(ipKey, next);
          return buildMeta(true, true, "ok", next, nowMs, { usedLive: true, cacheHit: false });
        }
        if (!fsWrite.conflict) break;
      }
    }

    // Isolate memory fallback if Firestore is temporarily unreachable.
    const nowMs = Date.now();
    const cur = normalizeState(memoryStore.get(ipKey) ?? null, nowMs);
    if (cur.monthUsed >= SERP_MONTHLY_LIMIT) {
      return buildMeta(true, false, "monthly_limit", cur, nowMs);
    }
    if (cur.cooldownUntilMs > nowMs) {
      return buildMeta(true, false, "cooldown", cur, nowMs);
    }
    const nextBurst = cur.burstUsed + 1;
    const next: QuotaDocState = {
      monthKey: cur.monthKey,
      monthUsed: cur.monthUsed + 1,
      burstUsed: Math.min(SERP_BURST_LIMIT, nextBurst),
      cooldownUntilMs: nextBurst >= SERP_BURST_LIMIT ? nowMs + SERP_COOLDOWN_MS : 0,
    };
    memoryStore.set(ipKey, next);
    return buildMeta(true, true, "ok", next, nowMs, { usedLive: true, cacheHit: false });
  });
}

/** Refunds 1 credit if an upstream SerpApi call failed due to network/5xx error (not user fault). */
export async function refundSerpQuota(request: Request, env: Env): Promise<void> {
  const { ipKey } = await deriveUserIdentity(request, env);
  await withKeyLock(ipKey, async () => {
    const nowMs = Date.now();
    const sa = parseServiceAccount(env);
    const token = sa ? await getAccessToken(sa) : null;
    const projectId = sa ? resolveFirebaseProjectId(env, sa) : "";

    if (sa && token) {
      const fsRead = await readFsQuota(projectId, token, ipKey);
      if (fsRead.ok && fsRead.exists && fsRead.state) {
        const cur = fsRead.state;
        const nextBurst = Math.max(0, cur.burstUsed - 1);
        const next: QuotaDocState = {
          monthKey: cur.monthKey || currentMonthKey(nowMs),
          monthUsed: Math.max(0, cur.monthUsed - 1),
          burstUsed: nextBurst,
          // Only lift cooldown if it was just triggered by the failed 5th call
          cooldownUntilMs: cur.burstUsed >= SERP_BURST_LIMIT && nextBurst < SERP_BURST_LIMIT ? 0 : cur.cooldownUntilMs,
        };
        const fsWrite = await writeFsQuota(projectId, token, ipKey, next, true, cur.updateTime);
        if (fsWrite.ok) {
          next.updateTime = fsWrite.updateTime;
          memoryStore.set(ipKey, next);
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
        cooldownUntilMs: mem.burstUsed >= SERP_BURST_LIMIT && nextBurst < SERP_BURST_LIMIT ? 0 : mem.cooldownUntilMs,
      });
    }
  });
}

export function createSerpQuotaContext(request: Request, env: Env) {
  let lastMeta: SerpQuotaMeta | null = null;
  let liveReservedThisRequest = false;
  return {
    consumeOnce: async (): Promise<SerpQuotaMeta> => {
      // Never charge more than 1 quota credit during a single request lifecycle.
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
    },
    peekMeta: (): SerpQuotaMeta | null => lastMeta,
  };
}

export type SerpQuotaContext = ReturnType<typeof createSerpQuotaContext>;
