import { Env } from "../types";
import { deriveUserIdentity, getAccessToken, parseServiceAccount, TelemetryIdentity } from "./firebase";

export type BanScope = "all" | "download";

export interface BanCheckResult {
  banned: boolean;
  scope?: BanScope;
  reason?: string;
  identity: TelemetryIdentity;
}

interface BanRecord {
  active?: boolean;
  scope?: string;
  reason?: string;
  ipAddress?: string;
  ipKey?: string;
}

interface CachedBan {
  banned: boolean;
  scope?: BanScope;
  reason?: string;
  fetchedAtMs: number;
}

const BAN_CACHE_TTL_MS = 3_000;
const banCache = new Map<string, CachedBan>();

export function sanitizeIpKey(ip: string): string {
  return ip.trim().toLowerCase().replace(/\./g, "_").replace(/:/g, "-").replace(/[^a-z0-9_\-]/g, "");
}

function normalizeScope(raw?: string): BanScope {
  return raw === "download" ? "download" : "all";
}

function resolveDbUrl(env: Env): string {
  return (env.FIREBASE_DATABASE_URL ?? "https://medintelli-team-default-rtdb.firebaseio.com")
    .trim()
    .replace(/\/+$/, "");
}

async function fetchBanNode(dbUrl: string, path: string, token: string): Promise<BanRecord | null> {
  const res = await fetch(`${dbUrl}/${path}.json`, {
    method: "GET",
    headers: { Authorization: `Bearer ${token}` },
    signal: AbortSignal.timeout(3500),
  });
  if (!res.ok) return null;
  const val = (await res.json()) as BanRecord | null;
  if (!val || typeof val !== "object" || val.active === false) return null;
  return val;
}

/**
 * Checks whether the requester is banned via EITHER:
 *  - /clearstep/bans/{ipKey}       (row-click bans using Worker's salted hash key)
 *  - /clearstep/bansByIp/{safeIp}  (manual IP bans entered directly in the local dashboard)
 * Fails open on transient RTDB errors so legitimate users are never locked out.
 */
export async function checkIpBan(
  request: Request,
  env: Env,
  forceFresh = false,
): Promise<BanCheckResult> {
  const identity = await deriveUserIdentity(request, env);
  const nowMs = Date.now();

  if (!forceFresh) {
    const cached = banCache.get(identity.ipKey);
    if (cached && nowMs - cached.fetchedAtMs < BAN_CACHE_TTL_MS) {
      return {
        banned: cached.banned,
        scope: cached.scope,
        reason: cached.reason,
        identity,
      };
    }
  }

  const sa = parseServiceAccount(env);
  if (!sa) return { banned: false, identity };

  try {
    const token = await getAccessToken(sa);
    if (!token) return { banned: false, identity };

    const dbUrl = resolveDbUrl(env);
    const safeIp = identity.ipAddress !== "unknown" ? sanitizeIpKey(identity.ipAddress) : "";

    const [byKey, byIp] = await Promise.all([
      fetchBanNode(dbUrl, `clearstep/bans/${encodeURIComponent(identity.ipKey)}`, token),
      safeIp ? fetchBanNode(dbUrl, `clearstep/bansByIp/${encodeURIComponent(safeIp)}`, token) : Promise.resolve(null),
    ]);

    const hit = byKey ?? byIp;
    const entry: CachedBan = hit
      ? {
          banned: true,
          scope: normalizeScope(hit.scope),
          reason: typeof hit.reason === "string" ? hit.reason.slice(0, 120) : undefined,
          fetchedAtMs: nowMs,
        }
      : { banned: false, fetchedAtMs: nowMs };

    if (banCache.size > 1000) banCache.clear();
    banCache.set(identity.ipKey, entry);

    return {
      banned: entry.banned,
      scope: entry.scope,
      reason: entry.reason,
      identity,
    };
  } catch {
    return { banned: false, identity };
  }
}

export function clearBanCacheFor(ipKey?: string) {
  if (ipKey) banCache.delete(ipKey);
  else banCache.clear();
}
