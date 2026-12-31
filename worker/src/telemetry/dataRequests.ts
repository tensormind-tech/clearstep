import { z } from "zod";
import { Env } from "../types";
import { checkIpBan } from "./bans";
import {
  extractApproxGeo,
  getAccessToken,
  logLandingEvent,
  parseServiceAccount,
  resolveFirebaseProjectId,
} from "./firebase";

const DEFAULT_DB_URL = "https://medintelli-team-default-rtdb.firebaseio.com";
const COOLDOWN_MS = 60 * 1000;          // 60s per-IP cooldown
const MAX_IP_PER_HOUR = 3;            // Max 3 requests/hour per IP
const MAX_REQUESTS_PER_EMAIL_DAY = 2; // Max 2/day per canonical email (prevents dot/plus tricks)
const MAX_GLOBAL_PER_DAY = 30;        // Dashboard & Resend flood breaker
const MIN_HUMAN_SUBMIT_MS = 1000;

const DEFAULT_ALLOWED_HOST_SUFFIXES = [
  "tensormind.app",
  "netlify.app",
  "pages.dev",
  "clearstep.web.app",
  "clearstep.firebaseapp.com",
  "medintelli-team.web.app",
  "medintelli-team.firebaseapp.com",
];

const DEFAULT_ALLOWED_EXACT_HOSTS = new Set([
  "localhost",
  "127.0.0.1",
  "medintelli-tensormind.netlify.app",
  "tensormind.app",
]);

export const REASON_LABELS: Record<string, string> = {
  privacy: "Privacy concerns",
  no_longer_needed: "No longer using ClearStep",
  wrong_email: "Submitted wrong email address",
  did_not_request: "I didn't request this email",
  other: "Other reason",
};

export const DataRemovalSchema = z.object({
  email: z.string().trim().toLowerCase().email().max(180),
  reason: z.enum(["privacy", "no_longer_needed", "wrong_email", "did_not_request", "other"]),
  details: z.string().trim().max(320).optional(),
  website: z.string().max(120).optional(),
  formElapsedMs: z.number().finite().min(0).max(86_400_000).optional(),
});

async function sha256Hex(input: string): Promise<string> {
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input)));
  return Array.from(digest).map((b) => b.toString(16).padStart(2, "0")).join("");
}

function canonicalizeEmail(raw: string): string {
  const clean = raw.trim().toLowerCase();
  const at = clean.lastIndexOf("@");
  if (at <= 0) return clean;
  let local = clean.slice(0, at).split("+")[0];
  const domain = clean.slice(at + 1);
  if (domain === "gmail.com") local = local.replace(/\./g, "");
  return `${local}@${domain}`;
}

function isAllowedOrigin(request: Request, env: Env): boolean {
  const raw = request.headers.get("Origin");
  if (!raw) return false;
  try {
    const u = new URL(raw);
    const host = u.hostname.toLowerCase();
    const isLocal = host === "localhost" || host === "127.0.0.1";
    if (u.protocol !== "https:" && !(isLocal && u.protocol === "http:")) return false;
    const extra = (env.ALLOWED_LANDING_ORIGINS ?? "").split(",").map((s) => s.trim().toLowerCase()).filter(Boolean);
    if (extra.includes(host) || extra.includes(u.origin.toLowerCase())) return true;
    if (DEFAULT_ALLOWED_EXACT_HOSTS.has(host)) return true;
    return DEFAULT_ALLOWED_HOST_SUFFIXES.some((suf) => host === suf || host.endsWith(`.${suf}`));
  } catch {
    return false;
  }
}

function isBotUa(request: Request): boolean {
  const ua = (request.headers.get("User-Agent") ?? "").trim();
  if (!ua || ua.length < 16) return true;
  return /(curl|wget|python-requests|python-urllib|httpx|aiohttp|postman|insomnia|httpie|scrapy|phantomjs|go-http-client)/i.test(ua);
}

function escHtml(v: string): string {
  return v.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
}

function resolveDbUrl(env: Env): string {
  return (env.FIREBASE_DATABASE_URL ?? DEFAULT_DB_URL).trim().replace(/\/+$/, "");
}

function buildAckEmailHtml(requestId: string, email: string, reasonLabel: string): string {
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width,initial-scale=1">
  <meta name="color-scheme" content="light only">
  <meta name="supported-color-schemes" content="light only">
  <style>:root, html, body { color-scheme: light only !important; background-color: #eef6fa !important; }</style>
</head>
<body style="margin:0;padding:0;background-color:#eef6fa;color:#0b2d48;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Arial,sans-serif;">
  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="padding:30px 14px;background-color:#eef6fa;">
    <tr><td align="center">
      <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="max-width:540px;background:#ffffff;border-radius:20px;border:1px solid #d5e7f0;overflow:hidden;">
        <tr><td style="height:4px;background:linear-gradient(90deg,#0b2d48,#0d9488,#2dd4bf);font-size:0;line-height:0;">&nbsp;</td></tr>
        <tr><td style="padding:26px 30px 24px;">
          <div style="font-size:21px;font-weight:800;letter-spacing:-0.03em;margin-bottom:14px;">Clear<span style="color:#0d9488;">Step</span></div>
          <h1 style="margin:0 0 10px;font-size:22px;font-weight:800;color:#0b2d48;">We received your data removal request</h1>
          <p style="margin:0 0 16px;font-size:14.5px;line-height:1.6;color:#334e68;">
            We received your request to remove <strong>${escHtml(email)}</strong> and any associated release records from ClearStep.
          </p>
          <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background:#f4f9fc;border:1px solid #deecf3;border-radius:12px;margin-bottom:16px;">
            <tr><td style="padding:12px 16px;font-size:13px;line-height:1.6;color:#334e68;">
              <strong>Request ID:</strong> ${escHtml(requestId)}<br>
              <strong>Reason:</strong> ${escHtml(reasonLabel)}<br>
              <strong>Status:</strong> Pending review (usually removed within 48 hours)
            </td></tr>
          </table>
          <p style="margin:0;font-size:13px;line-height:1.55;color:#627d98;">
            Need anything else? Reply or email <a href="mailto:help@tensormind.app" style="color:#0d9488;font-weight:600;">help@tensormind.app</a>.
          </p>
        </td></tr>
      </table>
    </td></tr>
  </table>
</body>
</html>`;
}

export async function handleDataRemovalRequest(
  request: Request,
  env: Env,
  countryCode: string,
  countryName: string,
  headers: Record<string, string>,
  ctx: ExecutionContext,
): Promise<Response> {
  if (!isAllowedOrigin(request, env) || isBotUa(request)) {
    return new Response(JSON.stringify({ ok: false, error: "Automated or unauthorized requests are blocked." }), { status: 403, headers });
  }

  const contentLen = Number(request.headers.get("content-length") ?? "0");
  if (contentLen > 4_096) {
    return new Response(JSON.stringify({ ok: false, error: "Payload too large" }), { status: 413, headers });
  }

  const body = await request.json().catch(() => ({}));
  const parsed = DataRemovalSchema.safeParse(body);
  if (!parsed.success) {
    return new Response(
      JSON.stringify({ ok: false, error: "Please enter a valid email address and select a reason." }),
      { status: 400, headers },
    );
  }

  if ((parsed.data.website ?? "").trim().length > 0) {
    return new Response(
      JSON.stringify({ ok: true, requestId: `DR-${crypto.randomUUID().slice(0, 8).toUpperCase()}`, message: "Request submitted." }),
      { status: 200, headers },
    );
  }
  if (typeof parsed.data.formElapsedMs === "number" && parsed.data.formElapsedMs < MIN_HUMAN_SUBMIT_MS) {
    return new Response(JSON.stringify({ ok: false, error: "Please wait a moment and try again." }), { status: 429, headers });
  }

  const ban = await checkIpBan(request, env, true);
  if (ban.banned) {
    return new Response(
      JSON.stringify({ ok: false, error: "Form requests from this network are restricted. Email help@tensormind.app directly." }),
      { status: 403, headers },
    );
  }

  const emailKey = (await sha256Hex(`clearstep-email-v1:${parsed.data.email}`)).slice(0, 28);
  const canonKey = (await sha256Hex(`clearstep-email-v1:${canonicalizeEmail(parsed.data.email)}`)).slice(0, 28);
  const sa = parseServiceAccount(env);
  if (!sa) {
    return new Response(JSON.stringify({ ok: false, error: "Request service temporarily unavailable." }), { status: 503, headers });
  }
  const token = await getAccessToken(sa);
  if (!token) {
    return new Response(JSON.stringify({ ok: false, error: "Request service temporarily unavailable." }), { status: 503, headers });
  }

  const dbUrl = resolveDbUrl(env);
  const now = Date.now();
  const hourBucket = Math.floor(now / 3_600_000);
  const dayBucket = new Date(now).toISOString().slice(0, 10);

  const ipCoolPath = `${dbUrl}/clearstep/drCooldown/${encodeURIComponent(ban.identity.ipKey)}.json`;
  const ipHourPath = `${dbUrl}/clearstep/drIpHour/${encodeURIComponent(ban.identity.ipKey)}/${hourBucket}.json`;
  const emDayPath = `${dbUrl}/clearstep/drDailyEmail/${encodeURIComponent(canonKey)}/${dayBucket}.json`;
  const globalDayPath = `${dbUrl}/clearstep/drGlobal/${dayBucket}.json`;
  const pendingPath = `${dbUrl}/clearstep/drPending/${encodeURIComponent(canonKey)}.json`;

  const readJson = async (url: string) => {
    const r = await fetch(url, { headers: { Authorization: `Bearer ${token}` }, signal: AbortSignal.timeout(4000) }).catch(() => null);
    return r?.ok ? await r.json().catch(() => null) : null;
  };
  const [lastIpRaw, ipHourRaw, emDayRaw, globalRaw, pendingRaw] = await Promise.all([
    readJson(ipCoolPath),
    readJson(ipHourPath),
    readJson(emDayPath),
    readJson(globalDayPath),
    readJson(pendingPath),
  ]);

  const lastIpMs = Number(lastIpRaw ?? 0) || 0;
  const ipHourCount = Number(ipHourRaw ?? 0) || 0;
  const emDayCount = Number(emDayRaw ?? 0) || 0;
  const globalCount = Number(globalRaw ?? 0) || 0;

  if (pendingRaw && typeof pendingRaw === "string") {
    return new Response(
      JSON.stringify({ ok: false, error: `A removal request (${pendingRaw}) for this email is already pending review.` }),
      { status: 429, headers: { ...headers, "Retry-After": "3600" } },
    );
  }
  if (now - lastIpMs < COOLDOWN_MS) {
    const wait = Math.max(1, Math.ceil((COOLDOWN_MS - (now - lastIpMs)) / 1000));
    return new Response(
      JSON.stringify({ ok: false, error: `Please wait ${wait}s before submitting another request.` }),
      { status: 429, headers: { ...headers, "Retry-After": String(wait) } },
    );
  }
  if (ipHourCount >= MAX_IP_PER_HOUR) {
    const wait = Math.max(60, Math.ceil(((hourBucket + 1) * 3_600_000 - now) / 1000));
    return new Response(
      JSON.stringify({ ok: false, error: "Too many requests from your network. Please try again later." }),
      { status: 429, headers: { ...headers, "Retry-After": String(wait) } },
    );
  }
  if (emDayCount >= MAX_REQUESTS_PER_EMAIL_DAY) {
    return new Response(
      JSON.stringify({ ok: false, error: "A removal request for this email was already submitted today." }),
      { status: 429, headers: { ...headers, "Retry-After": "3600" } },
    );
  }
  if (globalCount >= MAX_GLOBAL_PER_DAY) {
    return new Response(
      JSON.stringify({ ok: false, error: "Daily request capacity reached. Please email help@tensormind.app directly." }),
      { status: 503, headers: { ...headers, "Retry-After": "3600" } },
    );
  }

  const requestId = `DR-${crypto.randomUUID().slice(0, 8).toUpperCase()}`;
  const reasonLabel = REASON_LABELS[parsed.data.reason] ?? "Other reason";
  const details = (parsed.data.details ?? "").trim().slice(0, 320);
  const geo = extractApproxGeo(request);
  const projectId = resolveFirebaseProjectId(env, sa);
  const docName = `projects/${projectId}/databases/(default)/documents/clearstep/landing/dataRemovalRequests/${requestId}`;

  const fsTask = fetch(
    `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/(default)/documents:commit`,
    {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        writes: [
          {
            update: {
              name: docName,
              fields: {
                requestId: { stringValue: requestId },
                email: { stringValue: parsed.data.email },
                emailKey: { stringValue: emailKey },
                canonKey: { stringValue: canonKey },
                reason: { stringValue: parsed.data.reason },
                reasonLabel: { stringValue: reasonLabel },
                details: { stringValue: details },
                status: { stringValue: "pending" },
                username: { stringValue: ban.identity.username },
                ipKey: { stringValue: ban.identity.ipKey },
                ipAddress: { stringValue: ban.identity.ipAddress },
                deviceType: { stringValue: ban.identity.deviceType },
                countryCode: { stringValue: countryCode },
                approxLocation: { stringValue: geo.approxLocation },
              },
            },
            updateTransforms: [{ fieldPath: "requestedAt", setToServerValue: "REQUEST_TIME" }],
          },
        ],
      }),
      signal: AbortSignal.timeout(6000),
    },
  );

  const rtdbTask = fetch(`${dbUrl}/clearstep/dataRemovalRequests/${encodeURIComponent(requestId)}.json`, {
    method: "PUT",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      requestId,
      email: parsed.data.email,
      emailKey,
      reason: parsed.data.reason,
      reasonLabel,
      details,
      status: "pending",
      username: ban.identity.username,
      ipKey: ban.identity.ipKey,
      ipAddress: ban.identity.ipAddress,
      deviceType: ban.identity.deviceType,
      approxLocation: geo.approxLocation,
      requestedAt: new Date(now).toISOString(),
    }),
    signal: AbortSignal.timeout(5000),
  });

  await Promise.allSettled([
    fsTask,
    rtdbTask,
    fetch(ipCoolPath, {
      method: "PUT",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify(now),
      signal: AbortSignal.timeout(4000),
    }).catch(() => undefined),
    fetch(emDayPath, {
      method: "PUT",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify(emDayCount + 1),
      signal: AbortSignal.timeout(4000),
    }).catch(() => undefined),
    fetch(ipHourPath, {
      method: "PUT",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify(ipHourCount + 1),
      signal: AbortSignal.timeout(4000),
    }).catch(() => undefined),
    fetch(globalDayPath, {
      method: "PUT",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify(globalCount + 1),
      signal: AbortSignal.timeout(4000),
    }).catch(() => undefined),
    fetch(pendingPath, {
      method: "PUT",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify(requestId),
      signal: AbortSignal.timeout(4000),
    }).catch(() => undefined),
    logLandingEvent(request, env, {
      eventId: `LP-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
      event: "data_removal_request",
      section: "CTA_FOOTER",
      label: parsed.data.reason,
      countryCode,
      countryName,
    }),
  ]);

  // Optional non-blocking acknowledgment email via Resend
  const resendKey = (env.RESEND_API_KEY ?? "").trim();
  if (resendKey.length >= 8) {
    ctx.waitUntil(
      fetch("https://api.resend.com/emails", {
        method: "POST",
        headers: { Authorization: `Bearer ${resendKey}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          from: (env.EMAIL_FROM ?? "ClearStep <noreply@tensormind.app>").trim(),
          to: [parsed.data.email],
          subject: `ClearStep data removal request received (${requestId})`,
          html: buildAckEmailHtml(requestId, parsed.data.email, reasonLabel),
          text: `ClearStep received your data removal request (${requestId}) for ${parsed.data.email}.\nReason: ${reasonLabel}\nStatus: Pending review.\nQuestions? Email help@tensormind.app`,
        }),
        signal: AbortSignal.timeout(8000),
      }).catch(() => undefined),
    );
  }

  return new Response(
    JSON.stringify({
      ok: true,
      requestId,
      message: `Your removal request (${requestId}) has been received. For urgent help, email help@tensormind.app.`,
    }),
    { status: 200, headers: { ...headers, "Cache-Control": "no-store" } },
  );
}
