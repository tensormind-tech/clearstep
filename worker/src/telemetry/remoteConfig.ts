import { Env } from "../types";
import { getAccessToken, parseServiceAccount, resolveFirebaseProjectId } from "./firebase";

export type AppStatusMode = "active" | "maintenance" | "temporarily_down" | "error_404";

export interface AppStatusResult {
  ok: true;
  mode: AppStatusMode;
  title: string;
  message: string;
  eta: string;
  allowOfflineGuides: boolean;
  checkedAt: string;
}

const VALID_MODES = new Set<AppStatusMode>(["active", "maintenance", "temporarily_down", "error_404"]);
const CACHE_TTL_MS = 3_000;

let memCache: { value: AppStatusResult; fetchedAtMs: number } | null = null;

interface RcParam {
  defaultValue?: { value?: string };
}

interface RcTemplate {
  parameters?: Record<string, RcParam>;
  parameterGroups?: Record<string, { parameters?: Record<string, RcParam> }>;
}

function readRcParam(template: RcTemplate, key: string): string {
  // Check top-level first (in case owner creates it outside the ClearStep group in Console), then parameterGroups.ClearStep.
  const top = template.parameters?.[key]?.defaultValue?.value;
  if (typeof top === "string") return top;
  const grp = template.parameterGroups?.ClearStep?.parameters?.[key]?.defaultValue?.value;
  if (typeof grp === "string") return grp;
  for (const g of Object.values(template.parameterGroups ?? {})) {
    const val = g?.parameters?.[key]?.defaultValue?.value;
    if (typeof val === "string") return val;
  }
  return "";
}

function defaultCopy(mode: AppStatusMode): { title: string; message: string } {
  switch (mode) {
    case "maintenance":
      return {
        title: "Under Maintenance",
        message: "We're updating ClearStep to improve reliability and safety. Please check back shortly.",
      };
    case "temporarily_down":
      return {
        title: "Temporarily Down",
        message: "ClearStep online services are temporarily paused right now. Please try again in a little while.",
      };
    case "error_404":
      return {
        title: "Service Not Found (404)",
        message: "This ClearStep screen or endpoint is currently unavailable. Please check back later.",
      };
    default:
      return { title: "", message: "" };
  }
}

function normalizeMode(raw: string): AppStatusMode {
  const low = raw.trim().toLowerCase().replace(/[\s-]+/g, "_");
  if (VALID_MODES.has(low as AppStatusMode)) return low as AppStatusMode;
  if (low === "404" || low === "not_found") return "error_404";
  if (low === "temp_down" || low === "down" || low === "outage") return "temporarily_down";
  if (low === "under_maintenance") return "maintenance";
  return "active";
}

function activeFallback(): AppStatusResult {
  return {
    ok: true,
    mode: "active",
    title: "",
    message: "",
    eta: "",
    allowOfflineGuides: true,
    checkedAt: new Date().toISOString(),
  };
}

/**
 * Reads ClearStep Remote Config flags from Firebase Admin REST API strictly on the Worker
 * (keeps zero Firebase SDK / google-services.json inside the Android APK).
 * Fails open to `active` if Remote Config is unreachable so users are never falsely locked out.
 */
export async function fetchClearStepAppStatus(env: Env, forceFresh = false): Promise<AppStatusResult> {
  const nowMs = Date.now();
  if (!forceFresh && memCache && nowMs - memCache.fetchedAtMs < CACHE_TTL_MS) {
    return memCache.value;
  }

  const sa = parseServiceAccount(env);
  if (!sa) return activeFallback();

  try {
    const token = await getAccessToken(sa);
    if (!token) return activeFallback();
    const projectId = resolveFirebaseProjectId(env, sa);

    const res = await fetch(
      `https://firebaseremoteconfig.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/remoteConfig`,
      {
        method: "GET",
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: "application/json",
        },
        signal: AbortSignal.timeout(4500),
      },
    );
    if (!res.ok) return memCache?.value ?? activeFallback();

    const tpl = (await res.json()) as RcTemplate;
    const mode = normalizeMode(readRcParam(tpl, "clearstep_app_status"));
    const defaults = defaultCopy(mode);
    const customTitle = readRcParam(tpl, "clearstep_status_title").trim().slice(0, 80);
    const customMessage = readRcParam(tpl, "clearstep_status_message").trim().slice(0, 320);
    const eta = readRcParam(tpl, "clearstep_status_eta").trim().slice(0, 64);
    const allowOfflineRaw = readRcParam(tpl, "clearstep_allow_offline_guides").trim().toLowerCase();
    const allowOfflineGuides = allowOfflineRaw !== "false";

    const result: AppStatusResult = {
      ok: true,
      mode,
      title: customTitle || defaults.title,
      message: customMessage || defaults.message,
      eta,
      allowOfflineGuides,
      checkedAt: new Date().toISOString(),
    };
    memCache = { value: result, fetchedAtMs: nowMs };
    return result;
  } catch {
    return memCache?.value ?? activeFallback();
  }
}
