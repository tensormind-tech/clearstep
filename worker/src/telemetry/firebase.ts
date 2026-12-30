import { Env } from "../types";

const DEFAULT_PROJECT_ID = "medintelli-team";
const DEFAULT_DB_URL = "https://medintelli-team-default-rtdb.firebaseio.com";
const DEFAULT_SALT_TAG = "clearstep-telemetry-v1";
const OAUTH_SCOPE = [
  "https://www.googleapis.com/auth/datastore",
  "https://www.googleapis.com/auth/firebase.database",
  "https://www.googleapis.com/auth/userinfo.email",
].join(" ");

// Friendly deterministic Reddit-style handles (backend-only; never sent to Android UI).
const ADJECTIVES = [
  "Calm", "Quiet", "Bright", "Swift", "Gentle", "Warm", "Clear", "Steady",
  "Kind", "Brave", "Silver", "Amber", "Misty", "Sunny", "Fresh", "Crisp",
  "Sage", "Blue", "Teal", "Coral", "Pine", "Soft", "Bold", "Keen",
  "Nimble", "Serene", "Lucky", "Noble", "Velvet", "Solar", "Lunar", "Coastal",
  "Meadow", "Harbor", "Cedar", "Maple", "River", "Cloud", "Stone", "Drift",
  "Frost", "Spark", "Glow", "Echo", "Wave", "Breeze", "Dawn", "Dusk",
  "Golden", "Ivory", "Jade", "Indigo", "Pebble", "Willow", "Birch", "Aspen",
  "Prairie", "Summit", "Canyon", "Valley", "Beacon", "Compass", "Anchor", "Haven",
];

const NOUNS = [
  "River", "Pine", "Harbor", "Cedar", "Maple", "Willow", "Beacon", "Sparrow",
  "Lantern", "Meadow", "Canyon", "Forest", "Brook", "Ridge", "Breeze", "Cloud",
  "Pebble", "Summit", "Anchor", "Compass", "Finch", "Robin", "Otter", "Badger",
  "Heron", "Wren", "Lark", "Panda", "Koala", "Fox", "Deer", "Owl",
  "Crane", "Tern", "Dove", "Seal", "Falcon", "Lynx", "Moose", "Elk",
  "Fern", "Moss", "Reed", "Sage", "Clover", "Lotus", "Iris", "Aster",
  "Spruce", "Alder", "Hazel", "Rowan", "Linden", "Birch", "Juniper", "Laurel",
  "Trail", "Path", "Bridge", "Garden", "Cove", "Bay", "Lake", "Peak",
];

export const ALLOWED_SECTIONS = new Set([
  "SPLASH",
  "CONSENT",
  "LEGAL",
  "ENTRY",
  "HOME",
  "CHECKING",
  "REPORT",
  "MEDICINES",
  "OFFLINE",
  "HISTORY",
  "QUIZ",
  "BLOCKED",
  "URGENT_LOCK",
]);

interface ServiceAccount {
  client_email: string;
  private_key: string;
  project_id?: string;
}

interface TokenCache {
  token: string;
  expiresAtMs: number;
  email: string;
}

let cachedToken: TokenCache | null = null;

function base64UrlEncodeBytes(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlEncodeJson(obj: unknown): string {
  return base64UrlEncodeBytes(new TextEncoder().encode(JSON.stringify(obj)));
}

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const clean = pem
    .replace(/\\n/g, "\n")
    .replace(/-----BEGIN [A-Z ]+-----/g, "")
    .replace(/-----END [A-Z ]+-----/g, "")
    .replace(/\s+/g, "");
  const binary = atob(clean);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes.buffer;
}

function parseServiceAccount(env: Env): ServiceAccount | null {
  const raw = (env.FIREBASE_SERVICE_ACCOUNT ?? "").trim();
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as Partial<ServiceAccount>;
    if (!parsed.client_email || !parsed.private_key) return null;
    return {
      client_email: parsed.client_email,
      private_key: parsed.private_key,
      project_id: parsed.project_id,
    };
  } catch {
    return null;
  }
}

async function getAccessToken(sa: ServiceAccount): Promise<string | null> {
  const nowMs = Date.now();
  if (cachedToken && cachedToken.email === sa.client_email && cachedToken.expiresAtMs - 120_000 > nowMs) {
    return cachedToken.token;
  }

  try {
    const iat = Math.floor(nowMs / 1000);
    const exp = iat + 3600;
    const header = base64UrlEncodeJson({ alg: "RS256", typ: "JWT" });
    const claims = base64UrlEncodeJson({
      iss: sa.client_email,
      scope: OAUTH_SCOPE,
      aud: "https://oauth2.googleapis.com/token",
      iat,
      exp,
    });
    const signingInput = `${header}.${claims}`;

    const cryptoKey = await crypto.subtle.importKey(
      "pkcs8",
      pemToArrayBuffer(sa.private_key),
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["sign"],
    );
    const sig = await crypto.subtle.sign(
      "RSASSA-PKCS1-v1_5",
      cryptoKey,
      new TextEncoder().encode(signingInput),
    );
    const assertion = `${signingInput}.${base64UrlEncodeBytes(new Uint8Array(sig))}`;

    const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: `grant_type=${encodeURIComponent("urn:ietf:params:oauth:grant-type:jwt-bearer")}&assertion=${encodeURIComponent(assertion)}`,
      signal: AbortSignal.timeout(5000),
    });
    if (!tokenRes.ok) return null;

    const data = (await tokenRes.json()) as { access_token?: string; expires_in?: number };
    if (!data.access_token) return null;

    cachedToken = {
      token: data.access_token,
      expiresAtMs: nowMs + (data.expires_in ?? 3600) * 1000,
      email: sa.client_email,
    };
    return cachedToken.token;
  } catch {
    return null;
  }
}

export interface TelemetryIdentity {
  ipKey: string;
  username: string;
}

/**
 * Produces a salted SHA-256 IP key (raw IP is NEVER persisted) plus a deterministic
 * Reddit-style backend-only username (e.g. "CalmRiver-418").
 */
export async function deriveUserIdentity(request: Request, env: Env): Promise<TelemetryIdentity> {
  const ip = (request.headers.get("CF-Connecting-IP") ?? "unknown").trim() || "unknown";
  const salt = (env.IP_HASH_SALT ?? "").trim() || DEFAULT_SALT_TAG;
  const digest = new Uint8Array(
    await crypto.subtle.digest("SHA-256", new TextEncoder().encode(`${salt}:${ip}`)),
  );
  const hex = Array.from(digest)
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
  const ipKey = hex.slice(0, 24);
  const adj = ADJECTIVES[digest[0] % ADJECTIVES.length];
  const noun = NOUNS[digest[1] % NOUNS.length];
  const num = 100 + (((digest[2] << 8) | digest[3]) % 900);
  return { ipKey, username: `${adj}${noun}-${num}` };
}

type FsValue =
  | { stringValue: string }
  | { integerValue: string }
  | { booleanValue: boolean }
  | { nullValue: null }
  | { mapValue: { fields: Record<string, FsValue> } };

function toFsValue(v: unknown): FsValue | null {
  if (v === undefined) return null;
  if (v === null) return { nullValue: null };
  if (typeof v === "string") return { stringValue: v.slice(0, 240) };
  if (typeof v === "boolean") return { booleanValue: v };
  if (typeof v === "number" && Number.isFinite(v)) return { integerValue: String(Math.round(v)) };
  return { stringValue: String(v).slice(0, 240) };
}

function routeToFieldKey(route: string): string {
  switch (route) {
    case "/api/triage": return "triage";
    case "/api/quiz-analyze": return "quizAnalyze";
    case "/api/medicine": return "medicine";
    case "/api/followup": return "followup";
    case "/api/urgent-explain": return "urgentExplain";
    case "/api/region": return "region";
    case "/api/health": return "health";
    default: return "other";
  }
}

async function sendGa4Event(
  env: Env,
  clientId: string,
  eventName: string,
  params: Record<string, string | number>,
): Promise<void> {
  const measurementId = (env.GA4_MEASUREMENT_ID ?? "").trim();
  const apiSecret = (env.GA4_API_SECRET ?? "").trim();
  if (!measurementId || !apiSecret) return;

  const url = `https://www.google-analytics.com/mp/collect?measurement_id=${encodeURIComponent(measurementId)}&api_secret=${encodeURIComponent(apiSecret)}`;
  await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      client_id: clientId,
      non_personalized_ads: true,
      events: [{ name: eventName, params }],
    }),
    signal: AbortSignal.timeout(4000),
  }).catch(() => undefined);
}

export interface ApiLogPayload {
  requestId: string;
  route: string;
  method: string;
  status: number;
  latencyMs: number;
  countryCode: string;
  countryName?: string;
  meta?: Record<string, string | number | boolean | null | undefined>;
}

/**
 * Logs EXACTLY ONE apiLogs/{requestId} document inside clearstep_users/{ipKey}/apiLogs/,
 * updates the user aggregate counters in Firestore, mirrors live summary metrics in RTDB,
 * and emits an optional server-side GA4 Measurement Protocol event.
 * Zero symptom text, medicine names, or quiz answers are ever persisted.
 */
export async function logApiEvent(
  request: Request,
  env: Env,
  payload: ApiLogPayload,
): Promise<void> {
  try {
    const { ipKey, username } = await deriveUserIdentity(request, env);
    const routeKey = routeToFieldKey(payload.route);
    const safeCountry = (payload.countryCode || "GLOBAL").toUpperCase().slice(0, 8);
    const safeCountryName = (payload.countryName || safeCountry).slice(0, 64);

    // Fire optional GA4 event in parallel (independent of Firebase credentials).
    const gaTask = sendGa4Event(env, ipKey, "clearstep_api_call", {
      route: routeKey,
      status_code: payload.status,
      latency_ms: Math.max(0, Math.round(payload.latencyMs)),
      country_code: safeCountry,
    });

    const sa = parseServiceAccount(env);
    if (!sa) {
      await gaTask;
      return;
    }

    const token = await getAccessToken(sa);
    if (!token) {
      await gaTask;
      return;
    }

    const projectId = (env.FIREBASE_PROJECT_ID ?? sa.project_id ?? DEFAULT_PROJECT_ID).trim();
    const dbUrl = (env.FIREBASE_DATABASE_URL ?? DEFAULT_DB_URL).trim().replace(/\/+$/, "");
    const rootDocName = `projects/${projectId}/databases/(default)/documents/clearstep/telemetry`;
    const userDocName = `${rootDocName}/users/${ipKey}`;
    const logDocName = `${userDocName}/apiLogs/${payload.requestId}`;

    const metaFields: Record<string, FsValue> = {};
    if (payload.meta) {
      for (const [k, v] of Object.entries(payload.meta)) {
        const fsVal = toFsValue(v);
        if (fsVal) metaFields[k.slice(0, 32)] = fsVal;
      }
    }

    const commitBody = {
      writes: [
        // 0. Root ClearStep telemetry folder summary doc: clearstep/telemetry
        {
          update: {
            name: rootDocName,
            fields: {
              app: { stringValue: "ClearStep" },
              lastRoute: { stringValue: payload.route },
            },
          },
          updateMask: {
            fieldPaths: ["app", "lastRoute"],
          },
          updateTransforms: [
            { fieldPath: "lastUpdatedAt", setToServerValue: "REQUEST_TIME" },
            { fieldPath: "totalApiCalls", increment: { integerValue: "1" } },
            { fieldPath: `byRoute.${routeKey}`, increment: { integerValue: "1" } },
          ],
        },
        // 1. Upsert user summary doc inside clearstep/telemetry/users/{ipKey} (raw IP never stored)
        {
          update: {
            name: userDocName,
            fields: {
              username: { stringValue: username },
              ipHash: { stringValue: ipKey },
              countryCode: { stringValue: safeCountry },
              countryName: { stringValue: safeCountryName },
              lastRoute: { stringValue: payload.route },
            },
          },
          updateMask: {
            fieldPaths: ["username", "ipHash", "countryCode", "countryName", "lastRoute"],
          },
          updateTransforms: [
            { fieldPath: "lastSeenAt", setToServerValue: "REQUEST_TIME" },
            { fieldPath: "totalApiCalls", increment: { integerValue: "1" } },
            { fieldPath: `apiCounts.${routeKey}`, increment: { integerValue: "1" } },
          ],
        },
        // 2. EXACTLY ONE log document per API call inside clearstep/telemetry/users/{ipKey}/apiLogs/{requestId}
        {
          update: {
            name: logDocName,
            fields: {
              requestId: { stringValue: payload.requestId },
              username: { stringValue: username },
              route: { stringValue: payload.route },
              method: { stringValue: payload.method },
              status: { integerValue: String(payload.status) },
              latencyMs: { integerValue: String(Math.max(0, Math.round(payload.latencyMs))) },
              countryCode: { stringValue: safeCountry },
              meta: { mapValue: { fields: metaFields } },
            },
          },
          updateTransforms: [
            { fieldPath: "timestamp", setToServerValue: "REQUEST_TIME" },
          ],
        },
      ],
    };

    const fsTask = fetch(
      `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/(default)/documents:commit`,
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${token}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify(commitBody),
        signal: AbortSignal.timeout(5000),
      },
    ).catch(() => undefined);

    const rtdbPatch: Record<string, unknown> = {
      "stats/totalApiCalls": { ".sv": { increment: 1 } },
      [`stats/byRoute/${routeKey}`]: { ".sv": { increment: 1 } },
      "stats/lastUpdatedAt": { ".sv": "timestamp" },
      [`users/${ipKey}/username`]: username,
      [`users/${ipKey}/countryCode`]: safeCountry,
      [`users/${ipKey}/lastRoute`]: payload.route,
      [`users/${ipKey}/lastSeenAt`]: { ".sv": "timestamp" },
      [`users/${ipKey}/totalApiCalls`]: { ".sv": { increment: 1 } },
    };

    const rtdbTask = fetch(`${dbUrl}/clearstep.json`, {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(rtdbPatch),
      signal: AbortSignal.timeout(5000),
    }).catch(() => undefined);

    await Promise.allSettled([fsTask, rtdbTask, gaTask]);
  } catch {
    // Telemetry must NEVER break health-access endpoints.
  }
}

/**
 * Records how long a user stayed on a given app section WITHOUT creating an apiLogs entry
 * (keeps apiLogs strictly 1 document per real API call).
 */
export async function logSectionDwell(
  request: Request,
  env: Env,
  rawSection: string,
  rawDurationMs: number,
  countryCode: string,
  countryName?: string,
): Promise<void> {
  try {
    const section = rawSection.trim().toUpperCase();
    if (!ALLOWED_SECTIONS.has(section)) return;
    const durationMs = Math.max(1000, Math.min(3_600_000, Math.round(rawDurationMs)));

    const { ipKey, username } = await deriveUserIdentity(request, env);
    const safeCountry = (countryCode || "GLOBAL").toUpperCase().slice(0, 8);
    const safeCountryName = (countryName || safeCountry).slice(0, 64);

    const gaTask = sendGa4Event(env, ipKey, "section_time", {
      section_name: section,
      duration_ms: durationMs,
      country_code: safeCountry,
    });

    const sa = parseServiceAccount(env);
    if (!sa) {
      await gaTask;
      return;
    }

    const token = await getAccessToken(sa);
    if (!token) {
      await gaTask;
      return;
    }

    const projectId = (env.FIREBASE_PROJECT_ID ?? sa.project_id ?? DEFAULT_PROJECT_ID).trim();
    const dbUrl = (env.FIREBASE_DATABASE_URL ?? DEFAULT_DB_URL).trim().replace(/\/+$/, "");
    const rootDocName = `projects/${projectId}/databases/(default)/documents/clearstep/telemetry`;
    const userDocName = `${rootDocName}/users/${ipKey}`;

    const commitBody = {
      writes: [
        {
          update: {
            name: rootDocName,
            fields: {
              app: { stringValue: "ClearStep" },
              lastSection: { stringValue: section },
            },
          },
          updateMask: {
            fieldPaths: ["app", "lastSection"],
          },
          updateTransforms: [
            { fieldPath: "lastUpdatedAt", setToServerValue: "REQUEST_TIME" },
            { fieldPath: "totalTimeMs", increment: { integerValue: String(durationMs) } },
          ],
        },
        {
          update: {
            name: userDocName,
            fields: {
              username: { stringValue: username },
              ipHash: { stringValue: ipKey },
              countryCode: { stringValue: safeCountry },
              countryName: { stringValue: safeCountryName },
              lastSection: { stringValue: section },
            },
          },
          updateMask: {
            fieldPaths: ["username", "ipHash", "countryCode", "countryName", "lastSection"],
          },
          updateTransforms: [
            { fieldPath: "lastSeenAt", setToServerValue: "REQUEST_TIME" },
            { fieldPath: "totalTimeMs", increment: { integerValue: String(durationMs) } },
            { fieldPath: `sectionTimeMs.${section}`, increment: { integerValue: String(durationMs) } },
          ],
        },
      ],
    };

    const fsTask = fetch(
      `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/(default)/documents:commit`,
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${token}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify(commitBody),
        signal: AbortSignal.timeout(5000),
      },
    ).catch(() => undefined);

    const rtdbPatch: Record<string, unknown> = {
      "stats/totalTimeMs": { ".sv": { increment: durationMs } },
      "stats/lastUpdatedAt": { ".sv": "timestamp" },
      [`users/${ipKey}/username`]: username,
      [`users/${ipKey}/countryCode`]: safeCountry,
      [`users/${ipKey}/lastSection`]: section,
      [`users/${ipKey}/lastSeenAt`]: { ".sv": "timestamp" },
      [`users/${ipKey}/totalTimeMs`]: { ".sv": { increment: durationMs } },
      [`users/${ipKey}/sectionTimeMs/${section}`]: { ".sv": { increment: durationMs } },
    };

    const rtdbTask = fetch(`${dbUrl}/clearstep.json`, {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(rtdbPatch),
      signal: AbortSignal.timeout(5000),
    }).catch(() => undefined);

    await Promise.allSettled([fsTask, rtdbTask, gaTask]);
  } catch {
    // Non-fatal silent telemetry.
  }
}
