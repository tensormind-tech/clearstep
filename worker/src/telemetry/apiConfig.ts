import { Env } from "../types";
import { getAccessToken, parseServiceAccount } from "./firebase";

const DEFAULT_DB_URL = "https://medintelli-team-default-rtdb.firebaseio.com";
const CONFIG_CACHE_TTL_MS = 15_000;

export type KeySlot = "primary" | "backup" | "disabled";

export interface ApiControlConfig {
  serpapiEnabled: boolean;
  serpapiSlot: KeySlot;
  groqEnabled: boolean;
  groqSlot: KeySlot;
  medOverviewEnabled: boolean;
  medRateLimitPerMin: number;
  medCooldownSec: number;
  serpapiMonthlyLimit: number;
  serpapiBurstLimit: number;
  updatedAtMs: number;
}

export const DEFAULT_API_CONFIG: ApiControlConfig = {
  serpapiEnabled: true,
  serpapiSlot: "primary",
  groqEnabled: true,
  groqSlot: "primary",
  medOverviewEnabled: true,
  medRateLimitPerMin: 8,
  medCooldownSec: 3,
  serpapiMonthlyLimit: 30,
  serpapiBurstLimit: 5,
  updatedAtMs: 0,
};

let cache: { cfg: ApiControlConfig; fetchedAtMs: number } | null = null;

function clampInt(raw: unknown, fallback: number, min: number, max: number): number {
  const n = Number(raw);
  if (!Number.isFinite(n)) return fallback;
  return Math.max(min, Math.min(max, Math.round(n)));
}

function parseSlot(raw: unknown): KeySlot {
  if (raw === "backup" || raw === "disabled" || raw === "primary") return raw;
  return "primary";
}

function resolveDbUrl(env: Env): string {
  return (env.FIREBASE_DATABASE_URL ?? DEFAULT_DB_URL).trim().replace(/\/+$/, "");
}

/**
 * Loads live API kill-switches, key-slot selection, and rate limits strictly from locked
 * Firebase RTDB `/clearstep/apiConfig` (Admin OAuth only — zero secret key values stored here).
 * Cached 15s per isolate so Dashboard toggles propagate almost instantly without redeploys.
 */
export async function getApiControlConfig(env: Env): Promise<ApiControlConfig> {
  const nowMs = Date.now();
  if (cache && nowMs - cache.fetchedAtMs < CONFIG_CACHE_TTL_MS) {
    return cache.cfg;
  }

  const sa = parseServiceAccount(env);
  if (!sa) return DEFAULT_API_CONFIG;

  try {
    const token = await getAccessToken(sa);
    if (!token) return cache?.cfg ?? DEFAULT_API_CONFIG;
    const res = await fetch(`${resolveDbUrl(env)}/clearstep/apiConfig.json`, {
      method: "GET",
      headers: { Authorization: `Bearer ${token}` },
      signal: AbortSignal.timeout(3000),
    });
    if (!res.ok) return cache?.cfg ?? DEFAULT_API_CONFIG;
    const raw = (await res.json()) as Record<string, unknown> | null;
    if (!raw || typeof raw !== "object") {
      cache = { cfg: DEFAULT_API_CONFIG, fetchedAtMs: nowMs };
      return DEFAULT_API_CONFIG;
    }

    const cfg: ApiControlConfig = {
      serpapiEnabled: raw.serpapiEnabled !== false,
      serpapiSlot: parseSlot(raw.serpapiSlot),
      groqEnabled: raw.groqEnabled !== false,
      groqSlot: parseSlot(raw.groqSlot),
      medOverviewEnabled: raw.medOverviewEnabled !== false,
      medRateLimitPerMin: clampInt(raw.medRateLimitPerMin, 8, 1, 120),
      medCooldownSec: clampInt(raw.medCooldownSec, 3, 0, 60),
      serpapiMonthlyLimit: clampInt(raw.serpapiMonthlyLimit, 30, 1, 1000),
      serpapiBurstLimit: clampInt(raw.serpapiBurstLimit, 5, 1, 100),
      updatedAtMs: Number(raw.updatedAtMs ?? 0) || 0,
    };
    cache = { cfg, fetchedAtMs: nowMs };
    return cfg;
  } catch {
    return cache?.cfg ?? DEFAULT_API_CONFIG;
  }
}

export function resolveSerpApiKey(env: Env, cfg: ApiControlConfig): string {
  if (!cfg.serpapiEnabled || cfg.serpapiSlot === "disabled") return "";
  const primary = (env.SERPAPI_API_KEY ?? "").trim();
  const backup = (env.SERPAPI_API_KEY_BACKUP ?? "").trim();
  if (cfg.serpapiSlot === "backup") return backup || primary;
  return primary || backup;
}

export function resolveGroqApiKey(env: Env, cfg: ApiControlConfig): string {
  if (!cfg.groqEnabled || cfg.groqSlot === "disabled") return "";
  const primary = (env.GROQ_API_KEY ?? "").trim();
  const backup = (env.GROQ_API_KEY_BACKUP ?? "").trim();
  if (cfg.groqSlot === "backup") return backup || primary;
  return primary || backup;
}
