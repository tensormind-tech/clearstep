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
const EMAIL_TOKEN_TTL_MS = 15 * 60 * 1000;   // 15 minutes
const EMAIL_TOKEN_MAX_USES = 3;              // Tolerates email-scanner pre-fetch while capping shares
const COOLDOWN_MS = 30 * 1000;               // 30-second cooldown per IP & per canonical email
const MAX_EMAIL_REQUESTS_PER_HOUR = 5;       // Per-IP hourly cap
const MAX_REQUESTS_PER_EMAIL_DAY = 3;        // Prevents email-bombing a victim across rotating IPs
const MAX_GLOBAL_EMAILS_PER_DAY = 85;        // Protects Resend 100/day free cap from bot floods
const MIN_HUMAN_SUBMIT_MS = 1200;            // Rejects instant automated form posts

const ALLOWED_EMAIL_DOMAINS = new Set([
  "gmail.com",
  "outlook.com",
  "hotmail.com",
]);

const DISALLOWED_EMAIL_ERROR = "T63-undefine";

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

export const DownloadRequestSchema = z.object({
  email: z.string().trim().toLowerCase().email().max(180),
  agreed: z.literal(true),
  source: z.string().trim().max(48).optional(),
  continueUrl: z.string().trim().url().max(320),
  website: z.string().max(120).optional(), // Honeypot field — bots fill it, humans leave empty
  formElapsedMs: z.number().finite().min(0).max(86_400_000).optional(),
});

export const DownloadVerifySchema = z.object({
  email: z.string().trim().toLowerCase().email().max(180),
  oobCodeOrLink: z.string().trim().min(6).max(2048),
  agreed: z.literal(true),
});

interface DownloadTokenPayload {
  emailKey: string;
  email: string;
  ipKey: string;
  kind: "email" | "session";
  exp: number;
  jti: string;
}

function b64uEncode(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function b64uDecode(input: string): Uint8Array | null {
  try {
    const pad = input.length % 4 === 0 ? "" : "=".repeat(4 - (input.length % 4));
    const bin = atob(input.replace(/-/g, "+").replace(/_/g, "/") + pad);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  } catch {
    return null;
  }
}

function constantTimeEq(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

function escHtml(v: string): string {
  return v
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

async function sha256Hex(input: string): Promise<string> {
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input)));
  return Array.from(digest).map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function resolveSigningSecret(env: Env): Promise<string | null> {
  const direct = (env.DOWNLOAD_TOKEN_SECRET ?? "").trim();
  if (direct.length >= 16) return direct;
  const sa = parseServiceAccount(env);
  if (!sa?.private_key) return null;
  return b64uEncode(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(`clearstep-dl-token-v1:${sa.private_key}`))));
}

async function signDownloadToken(payload: DownloadTokenPayload, env: Env): Promise<string> {
  const secret = await resolveSigningSecret(env);
  if (!secret) throw new Error("TOKEN_SECRET_MISSING");
  const payloadB64 = b64uEncode(new TextEncoder().encode(JSON.stringify(payload)));
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(payloadB64)));
  return `${payloadB64}.${b64uEncode(sig)}`;
}

async function verifyDownloadToken(token: string, env: Env): Promise<DownloadTokenPayload | null> {
  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const secret = await resolveSigningSecret(env);
  if (!secret) return null;
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const expectedSig = b64uEncode(new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(parts[0]))));
  if (!constantTimeEq(parts[1], expectedSig)) return null;
  const decoded = b64uDecode(parts[0]);
  if (!decoded) return null;
  try {
    const parsed = JSON.parse(new TextDecoder().decode(decoded)) as DownloadTokenPayload;
    if (!parsed.emailKey || !parsed.email || !parsed.ipKey || typeof parsed.exp !== "number") return null;
    if (Date.now() > parsed.exp) return null;
    return parsed;
  } catch {
    return null;
  }
}

async function emailToDocKey(email: string): Promise<string> {
  return (await sha256Hex(`clearstep-email-v1:${email.trim().toLowerCase()}`)).slice(0, 28);
}

/**
 * Normalizes Gmail dot/plus aliases and Outlook/Hotmail plus aliases so one mailbox
 * cannot bypass cooldowns or daily limits with a.b+1@gmail.com / a.b+2@gmail.com.
 */
function canonicalizeEmail(email: string): { allowed: boolean; canonical: string; domain: string } {
  const clean = email.trim().toLowerCase();
  const at = clean.lastIndexOf("@");
  if (at <= 0 || at !== clean.indexOf("@")) return { allowed: false, canonical: "", domain: "" };
  const rawLocal = clean.slice(0, at);
  const domain = clean.slice(at + 1);
  if (!ALLOWED_EMAIL_DOMAINS.has(domain)) return { allowed: false, canonical: "", domain };
  if (!rawLocal || rawLocal.length > 64) return { allowed: false, canonical: "", domain };
  let local = rawLocal.split("+")[0];
  if (domain === "gmail.com") local = local.replace(/\./g, "");
  if (!local || local.length < 2) return { allowed: false, canonical: "", domain };
  return { allowed: true, canonical: `${local}@${domain}`, domain };
}

function isAllowedOriginHeader(request: Request, env: Env): boolean {
  const origin = request.headers.get("Origin");
  if (!origin) return false;
  return Boolean(isAllowedContinueUrl(origin, env));
}

function isObviousBotUserAgent(request: Request): boolean {
  const ua = (request.headers.get("User-Agent") ?? "").trim();
  if (!ua || ua.length < 16) return true;
  return /(curl|wget|python-requests|python-urllib|httpx|aiohttp|postman|insomnia|httpie|scrapy|phantomjs|go-http-client|libwww-perl|java\/)/i.test(ua);
}

function isAllowedContinueUrl(raw: string, env: Env): URL | null {
  let u: URL;
  try {
    u = new URL(raw);
  } catch {
    return null;
  }
  const host = u.hostname.toLowerCase();
  const isLocal = host === "localhost" || host === "127.0.0.1";
  if (u.protocol !== "https:" && !(isLocal && u.protocol === "http:")) return null;

  const extra = (env.ALLOWED_LANDING_ORIGINS ?? "").split(",").map((s) => s.trim().toLowerCase()).filter(Boolean);
  if (extra.includes(host) || extra.includes(u.origin.toLowerCase())) return u;
  if (DEFAULT_ALLOWED_EXACT_HOSTS.has(host)) return u;
  if (DEFAULT_ALLOWED_HOST_SUFFIXES.some((suf) => host === suf || host.endsWith(`.${suf}`))) return u;
  return null;
}

export function extractOobCode(raw: string): string {
  const trimmed = raw.trim();
  if (!trimmed) return "";
  if (trimmed.includes("oobCode=")) {
    try {
      const code = new URL(trimmed).searchParams.get("oobCode")?.trim();
      if (code) return code;
    } catch {
      const m = trimmed.match(/[?&]oobCode=([^&\s]+)/);
      if (m?.[1]) return decodeURIComponent(m[1]).trim();
    }
  }
  return trimmed.replace(/[^A-Za-z0-9_\-]/g, "");
}

function resolveDbUrl(env: Env): string {
  return (env.FIREBASE_DATABASE_URL ?? DEFAULT_DB_URL).trim().replace(/\/+$/, "");
}

async function checkEmailRateLimits(
  ipKey: string,
  canonEmailKey: string,
  env: Env,
): Promise<{ allowed: boolean; retryAfterSec: number; reason: string; status: number }> {
  const sa = parseServiceAccount(env);
  if (!sa) return { allowed: true, retryAfterSec: 0, reason: "ok", status: 200 };
  const token = await getAccessToken(sa);
  if (!token) return { allowed: true, retryAfterSec: 0, reason: "ok", status: 200 };

  const dbUrl = resolveDbUrl(env);
  const now = Date.now();
  const hourBucket = Math.floor(now / 3_600_000);
  const dayBucket = new Date(now).toISOString().slice(0, 10);

  const ipCoolPath = `${dbUrl}/clearstep/dlCooldown/ip/${encodeURIComponent(ipKey)}.json`;
  const emCoolPath = `${dbUrl}/clearstep/dlCooldown/email/${encodeURIComponent(canonEmailKey)}.json`;
  const ipHourPath = `${dbUrl}/clearstep/downloadRate/${encodeURIComponent(ipKey)}/${hourBucket}.json`;
  const emDayPath = `${dbUrl}/clearstep/dlDailyEmail/${encodeURIComponent(canonEmailKey)}/${dayBucket}.json`;
  const globalDayPath = `${dbUrl}/clearstep/dlGlobal/${dayBucket}.json`;

  const readNum = async (url: string): Promise<number> => {
    const r = await fetch(url, { headers: { Authorization: `Bearer ${token}` }, signal: AbortSignal.timeout(4000) });
    if (!r.ok) return 0;
    const n = Number((await r.json()) ?? 0);
    return Number.isFinite(n) ? n : 0;
  };
  const writeVal = (url: string, val: number) =>
    fetch(url, {
      method: "PUT",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify(val),
      signal: AbortSignal.timeout(4000),
    }).catch(() => undefined);

  try {
    const [lastIpMs, lastEmMs, ipHourCount, emDayCount, globalDayCount] = await Promise.all([
      readNum(ipCoolPath),
      readNum(emCoolPath),
      readNum(ipHourPath),
      readNum(emDayPath),
      readNum(globalDayPath),
    ]);

    if (now - lastIpMs < COOLDOWN_MS) {
      const wait = Math.max(1, Math.ceil((COOLDOWN_MS - (now - lastIpMs)) / 1000));
      return { allowed: false, retryAfterSec: wait, reason: `Please wait ${wait} seconds before requesting another link.`, status: 429 };
    }
    if (now - lastEmMs < COOLDOWN_MS) {
      const wait = Math.max(1, Math.ceil((COOLDOWN_MS - (now - lastEmMs)) / 1000));
      return { allowed: false, retryAfterSec: wait, reason: `A link was just sent to this mailbox. Please wait ${wait} seconds.`, status: 429 };
    }
    if (ipHourCount >= MAX_EMAIL_REQUESTS_PER_HOUR) {
      const wait = Math.max(60, Math.ceil(((hourBucket + 1) * 3_600_000 - now) / 1000));
      return { allowed: false, retryAfterSec: wait, reason: `Too many requests from your network. Please wait ${Math.ceil(wait / 60)} minutes.`, status: 429 };
    }
    if (emDayCount >= MAX_REQUESTS_PER_EMAIL_DAY) {
      return { allowed: false, retryAfterSec: 3600, reason: "Daily link limit reached for this email address. Please check your inbox or try again tomorrow.", status: 429 };
    }
    if (globalDayCount >= MAX_GLOBAL_EMAILS_PER_DAY) {
      return { allowed: false, retryAfterSec: 3600, reason: "Daily email delivery capacity reached. Please try again tomorrow.", status: 503 };
    }

    await Promise.allSettled([
      writeVal(ipCoolPath, now),
      writeVal(emCoolPath, now),
      writeVal(ipHourPath, ipHourCount + 1),
      writeVal(emDayPath, emDayCount + 1),
      writeVal(globalDayPath, globalDayCount + 1),
    ]);
    return { allowed: true, retryAfterSec: 0, reason: "ok", status: 200 };
  } catch {
    return { allowed: true, retryAfterSec: 0, reason: "ok", status: 200 };
  }
}

async function checkAndBumpEmailTokenUse(jti: string, env: Env): Promise<boolean> {
  const sa = parseServiceAccount(env);
  if (!sa) return true;
  const token = await getAccessToken(sa);
  if (!token) return true;

  const dbUrl = resolveDbUrl(env);
  const path = `${dbUrl}/clearstep/dlUses/${encodeURIComponent(jti)}.json`;
  try {
    const res = await fetch(path, { headers: { Authorization: `Bearer ${token}` }, signal: AbortSignal.timeout(4000) });
    const used = res.ok ? Number((await res.json()) ?? 0) : 0;
    if (Number.isFinite(used) && used >= EMAIL_TOKEN_MAX_USES) return false;
    await fetch(path, {
      method: "PUT",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify((Number.isFinite(used) ? used : 0) + 1),
      signal: AbortSignal.timeout(4000),
    }).catch(() => undefined);
    return true;
  } catch {
    return true;
  }
}

async function upsertDownloadDoc(
  env: Env,
  emailKey: string,
  fields: Record<string, { stringValue?: string; booleanValue?: boolean; integerValue?: string }>,
  mask: string[],
  transforms: Array<Record<string, unknown>>,
  rtdbPatch: Record<string, unknown>,
) {
  const sa = parseServiceAccount(env);
  if (!sa) return;
  const token = await getAccessToken(sa);
  if (!token) return;

  const projectId = resolveFirebaseProjectId(env, sa);
  const dbUrl = resolveDbUrl(env);
  const docName = `projects/${projectId}/databases/(default)/documents/clearstep/landing/verifiedDownloads/${emailKey}`;

  const fsTask = fetch(
    `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/(default)/documents:commit`,
    {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        writes: [{ update: { name: docName, fields }, updateMask: { fieldPaths: mask }, updateTransforms: transforms }],
      }),
      signal: AbortSignal.timeout(5000),
    },
  ).catch(() => undefined);

  const rtdbTask = fetch(`${dbUrl}/clearstep/verifiedDownloads/${encodeURIComponent(emailKey)}.json`, {
    method: "PATCH",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify(rtdbPatch),
    signal: AbortSignal.timeout(5000),
  }).catch(() => undefined);

  await Promise.allSettled([fsTask, rtdbTask]);
}

/**
 * SaaS-grade, table-based transactional HTML email (bulletproof in Gmail, Outlook, Apple Mail).
 * Zero external image dependencies, zero trackers, high inbox deliverability.
 */
export function buildDownloadEmailHtml(recipientEmail: string, downloadUrl: string, version: string, available: boolean): string {
  const safeEmail = escHtml(recipientEmail);
  const safeUrl = escHtml(downloadUrl);
  const safeVer = escHtml(version);
  const ctaLabel = available ? `Verify &amp; Download ClearStep APK` : `Verify Email &amp; Check Release`;
  const heroHeading = available ? "Your ClearStep download is ready" : "Confirm your email for ClearStep";
  const heroCopy = available
    ? "Thank you for confirming the educational safety notice. Tap the button below to verify your email and start your private Android APK download."
    : "Thank you for confirming the educational safety notice. Tap the button below to verify your email — you'll be unlocked as soon as the signed Android APK is published.";

  return `<!doctype html>
<html lang="en" xmlns:v="urn:schemas-microsoft-com:vml">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <meta name="color-scheme" content="light only" />
  <meta name="supported-color-schemes" content="light only" />
  <title>ClearStep — Verify &amp; Download</title>
  <style>:root, html, body { color-scheme: light only !important; background-color: #eef6fa !important; } [data-ogsc] body, [data-ogsb] body { background-color: #eef6fa !important; color: #0b2d48 !important; }</style>
</head>
<body style="margin:0;padding:0;background-color:#eef6fa;color:#0b2d48;-webkit-font-smoothing:antialiased;">
  <!-- Preheader text (hidden inside email body, shown in inbox snippet) -->
  <div style="display:none;font-size:1px;color:#eef6fa;line-height:1px;max-height:0;max-width:0;opacity:0;overflow:hidden;">
    One tap to verify your email and unlock ClearStep v${safeVer} for Android. Link expires in 15 minutes.
  </div>

  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#eef6fa;padding:34px 14px;">
    <tr>
      <td align="center">
        <!-- Main Card -->
        <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="max-width:580px;background-color:#ffffff;border-radius:22px;border:1px solid #d5e7f0;overflow:hidden;box-shadow:0 18px 44px rgba(11,45,72,0.08);">
          <!-- Gradient Accent Strip -->
          <tr>
            <td style="height:5px;line-height:5px;font-size:0;background:#0d9488;background-image:linear-gradient(90deg,#0b2d48 0%,#0d9488 58%,#2dd4bf 100%);">&nbsp;</td>
          </tr>

          <!-- Top Brand Header -->
          <tr>
            <td style="padding:26px 34px 18px;border-bottom:1px solid #e9f2f7;">
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0">
                <tr>
                  <td align="left" valign="middle">
                    <table role="presentation" cellspacing="0" cellpadding="0" border="0">
                      <tr>
                        <td align="center" valign="middle" width="38" height="38" style="width:38px;height:38px;background-color:#0b2d48;border-radius:10px;padding:10px 8px;">
                          <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="21" style="width:21px;border-collapse:collapse;">
                            <tr><td width="7" style="height:3px;font-size:0;line-height:0;"></td><td width="7" style="height:3px;font-size:0;line-height:0;"></td><td width="7" style="height:3px;background:#ffffff;font-size:0;line-height:0;"></td></tr>
                            <tr><td width="7" style="height:4px;font-size:0;line-height:0;"></td><td width="7" style="height:4px;border-right:3px solid #ffffff;font-size:0;line-height:0;"></td><td width="7" style="height:4px;font-size:0;line-height:0;"></td></tr>
                            <tr><td width="7" style="height:3px;font-size:0;line-height:0;"></td><td width="7" style="height:3px;background:#ffffff;font-size:0;line-height:0;"></td><td width="7" style="height:3px;font-size:0;line-height:0;"></td></tr>
                            <tr><td width="7" style="height:4px;border-right:3px solid #ffffff;font-size:0;line-height:0;"></td><td width="7" style="height:4px;font-size:0;line-height:0;"></td><td width="7" style="height:4px;font-size:0;line-height:0;"></td></tr>
                            <tr><td width="7" style="height:3px;background:#ffffff;font-size:0;line-height:0;"></td><td width="7" style="height:3px;font-size:0;line-height:0;"></td><td width="7" style="height:3px;font-size:0;line-height:0;"></td></tr>
                          </table>
                        </td>
                        <td style="padding-left:11px;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Arial,sans-serif;font-size:22px;font-weight:800;letter-spacing:-0.03em;color:#0b2d48;">
                          Clear<span style="color:#0d9488;">Step</span>
                        </td>
                      </tr>
                    </table>
                  </td>
                  <td align="right" valign="middle">
                    <span style="display:inline-block;padding:5px 12px;border-radius:999px;background-color:#e6f6f4;border:1px solid #b4e4dd;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Arial,sans-serif;font-size:11.5px;font-weight:700;color:#0b6e69;letter-spacing:0.02em;">
                      Verified Release
                    </span>
                  </td>
                </tr>
              </table>
            </td>
          </tr>

          <!-- Hero Content -->
          <tr>
            <td style="padding:32px 34px 10px;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Arial,sans-serif;">
              <h1 style="margin:0 0 12px;font-size:26px;font-weight:800;line-height:1.2;letter-spacing:-0.03em;color:#0b2d48;">
                ${heroHeading}
              </h1>
              <p style="margin:0 0 24px;font-size:15.5px;line-height:1.6;color:#334e68;">
                ${heroCopy}
              </p>

              <!-- Primary CTA Button -->
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin-bottom:22px;">
                <tr>
                  <td align="center">
                    <table role="presentation" cellspacing="0" cellpadding="0" border="0">
                      <tr>
                        <td align="center" style="border-radius:999px;background-color:#0d9488;background-image:linear-gradient(135deg,#0d9488 0%,#0b7a75 100%);">
                          <a href="${safeUrl}" target="_blank" rel="noopener" style="display:inline-block;padding:15px 32px;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Arial,sans-serif;font-size:15.5px;font-weight:700;color:#ffffff;text-decoration:none;border-radius:999px;letter-spacing:-0.01em;">
                            ${ctaLabel} &nbsp;&rarr;
                          </a>
                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
              </table>

              <!-- Metadata Pills Row -->
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f9fc;border:1px solid #deecf3;border-radius:14px;margin-bottom:26px;">
                <tr>
                  <td width="33%" align="center" style="padding:12px 8px;border-right:1px solid #deecf3;">
                    <div style="font-size:10.5px;font-weight:700;color:#627d98;text-transform:uppercase;letter-spacing:0.06em;">Version</div>
                    <div style="font-size:14px;font-weight:800;color:#0b2d48;margin-top:2px;">v${safeVer}</div>
                  </td>
                  <td width="34%" align="center" style="padding:12px 8px;border-right:1px solid #deecf3;">
                    <div style="font-size:10.5px;font-weight:700;color:#627d98;text-transform:uppercase;letter-spacing:0.06em;">Platform</div>
                    <div style="font-size:14px;font-weight:800;color:#0b2d48;margin-top:2px;">Android 7.0+</div>
                  </td>
                  <td width="33%" align="center" style="padding:12px 8px;">
                    <div style="font-size:10.5px;font-weight:700;color:#627d98;text-transform:uppercase;letter-spacing:0.06em;">Link Valid</div>
                    <div style="font-size:14px;font-weight:800;color:#0d9488;margin-top:2px;">15 min · ${EMAIL_TOKEN_MAX_USES} uses</div>
                  </td>
                </tr>
              </table>

              <!-- Feature Highlights -->
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin-bottom:24px;">
                <tr>
                  <td width="33%" valign="top" style="padding:0 5px 0 0;">
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#eef6fd;border-radius:12px;border:1px solid #d5e6f8;">
                      <tr>
                        <td style="padding:12px 10px;text-align:center;">
                          <div style="font-size:15px;font-weight:800;color:#1562ad;">22 Rules</div>
                          <div style="font-size:11.5px;color:#3f5870;margin-top:2px;">On-device safety</div>
                        </td>
                      </tr>
                    </table>
                  </td>
                  <td width="34%" valign="top" style="padding:0 3px;">
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#eaf8f5;border-radius:12px;border:1px solid #c7ebe3;">
                      <tr>
                        <td style="padding:12px 10px;text-align:center;">
                          <div style="font-size:15px;font-weight:800;color:#0b7a72;">6 Languages</div>
                          <div style="font-size:11.5px;color:#3f5870;margin-top:2px;">Full RTL Arabic</div>
                        </td>
                      </tr>
                    </table>
                  </td>
                  <td width="33%" valign="top" style="padding:0 0 0 5px;">
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f2f1fd;border-radius:12px;border:1px solid #dcd9fa;">
                      <tr>
                        <td style="padding:12px 10px;text-align:center;">
                          <div style="font-size:15px;font-weight:800;color:#5442cc;">Zero Accounts</div>
                          <div style="font-size:11.5px;color:#3f5870;margin-top:2px;">Offline SOS ready</div>
                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
              </table>

              <!-- 3-Step Quick Install Guide -->
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f8fbfd;border:1px solid #e1edf3;border-radius:14px;margin-bottom:22px;">
                <tr>
                  <td style="padding:18px 20px;">
                    <div style="font-size:13px;font-weight:800;color:#0b2d48;text-transform:uppercase;letter-spacing:0.05em;margin-bottom:10px;">
                      Quick Android Install
                    </div>
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0">
                      <tr>
                        <td width="26" valign="top" style="padding:3px 0 8px;">
                          <span style="display:inline-block;width:20px;height:20px;line-height:20px;text-align:center;border-radius:999px;background-color:#0b2d48;color:#ffffff;font-size:11px;font-weight:700;">1</span>
                        </td>
                        <td style="padding:3px 0 8px 6px;font-size:13.5px;color:#334e68;line-height:1.45;">
                          Open the downloaded <strong>ClearStep-v${safeVer}.apk</strong> on your Android phone.
                        </td>
                      </tr>
                      <tr>
                        <td width="26" valign="top" style="padding:3px 0 8px;">
                          <span style="display:inline-block;width:20px;height:20px;line-height:20px;text-align:center;border-radius:999px;background-color:#0b2d48;color:#ffffff;font-size:11px;font-weight:700;">2</span>
                        </td>
                        <td style="padding:3px 0 8px 6px;font-size:13.5px;color:#334e68;line-height:1.45;">
                          If prompted, allow <strong>"Install unknown apps"</strong> for your browser.
                        </td>
                      </tr>
                      <tr>
                        <td width="26" valign="top" style="padding:3px 0 0;">
                          <span style="display:inline-block;width:20px;height:20px;line-height:20px;text-align:center;border-radius:999px;background-color:#0d9488;color:#ffffff;font-size:11px;font-weight:700;">3</span>
                        </td>
                        <td style="padding:3px 0 0 6px;font-size:13.5px;color:#334e68;line-height:1.45;">
                          Tap <strong>Install</strong> &amp; open ClearStep — emergency SOS guides work even offline.
                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
              </table>

              <!-- Serious Safety Notice -->
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#fef2f2;border:1px solid #fecaca;border-radius:12px;margin-bottom:20px;">
                <tr>
                  <td style="padding:13px 16px;font-size:12.5px;line-height:1.5;color:#991b1b;">
                    <strong>Important Educational Notice:</strong> ClearStep is an educational hackathon prototype — <strong>not</strong> a medical diagnosis, prescription, or substitute for a licensed doctor or emergency services.
                  </td>
                </tr>
              </table>

              <!-- Fallback Plain Link -->
              <p style="margin:0 0 24px;font-size:12px;line-height:1.55;color:#627d98;word-break:break-all;">
                Button not working? Paste this private link into your browser:<br />
                <a href="${safeUrl}" style="color:#0d9488;text-decoration:underline;">${safeUrl}</a>
              </p>
            </td>
          </tr>

          <!-- Footer -->
          <tr>
            <td style="padding:18px 34px;background-color:#f4f9fc;border-top:1px solid #e1edf3;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Arial,sans-serif;font-size:11.5px;line-height:1.55;color:#627d98;text-align:center;">
              <strong style="color:#0b2d48;">ClearStep</strong> · Healthcare Access &amp; Equity · <span style="color:#0d9488;">tensormind.app</span><br />
              Requested for <strong>${safeEmail}</strong>. Didn't request this download? You can safely ignore this email.<br />
              &copy; 2026 ClearStep · Educational Prototype · Zero marketing emails, ever.
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>`;
}

function buildDownloadEmailText(downloadUrl: string, version: string, available: boolean): string {
  return [
    "ClearStep — Verified Android Release Access",
    "",
    available
      ? `Your ClearStep v${version} APK download is ready.`
      : `Confirm your email for ClearStep v${version} (APK release coming soon).`,
    "",
    "Tap this private link to verify your email and download:",
    downloadUrl,
    `(Valid for 15 minutes · max ${EMAIL_TOKEN_MAX_USES} opens)`,
    "",
    "Quick Android Install:",
    `1. Open the downloaded ClearStep-v${version}.apk`,
    '2. If prompted, allow "Install unknown apps" for your browser',
    "3. Tap Install and open ClearStep (SOS guides work offline)",
    "",
    "Important Notice: ClearStep is an educational hackathon prototype — not a medical diagnosis, prescription, or substitute for a licensed doctor or emergency services.",
    "",
    "Didn't request this? Safely ignore this email.",
    "— ClearStep (tensormind.app)",
  ].join("\n");
}

function buildHtmlStatusPage(
  title: string,
  badge: string,
  message: string,
  tone: "ok" | "warn" | "err",
  extraHtml = "",
  autoDownloadUrl = "",
  verifiedEmail = "",
): Response {
  const palette = {
    ok: {
      pillBgLight: "#e4f8f2", pillBorderLight: "#9be2ce", pillTxtLight: "#06664e",
      pillBgDark: "rgba(16,185,129,0.16)", pillBorderDark: "rgba(52,211,153,0.40)", pillTxtDark: "#6ee7b7",
      iconBg: "linear-gradient(145deg,#0d9488,#14b8a6)", iconShadow: "rgba(13,148,136,0.34)",
      iconSvg: `<path d="M5 13l4 4L19 7" stroke="#fff" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round"/>`,
      dot: "#10b981",
    },
    warn: {
      pillBgLight: "#fff6e5", pillBorderLight: "#f4d292", pillTxtLight: "#8a4f04",
      pillBgDark: "rgba(245,158,11,0.16)", pillBorderDark: "rgba(251,191,36,0.42)", pillTxtDark: "#fcd34d",
      iconBg: "linear-gradient(145deg,#d97706,#f59e0b)", iconShadow: "rgba(217,119,6,0.32)",
      iconSvg: `<path d="M12 8v5m0 3.5h.01" stroke="#fff" stroke-width="2.8" stroke-linecap="round"/><circle cx="12" cy="12" r="9.5" stroke="#fff" stroke-width="2"/>`,
      dot: "#f59e0b",
    },
    err: {
      pillBgLight: "#fef0f0", pillBorderLight: "#f6bcbc", pillTxtLight: "#a61b1b",
      pillBgDark: "rgba(239,68,68,0.16)", pillBorderDark: "rgba(248,113,113,0.42)", pillTxtDark: "#fca5a5",
      iconBg: "linear-gradient(145deg,#dc2626,#ef4444)", iconShadow: "rgba(220,38,38,0.32)",
      iconSvg: `<path d="M15 9l-6 6M9 9l6 6" stroke="#fff" stroke-width="2.8" stroke-linecap="round"/><circle cx="12" cy="12" r="9.5" stroke="#fff" stroke-width="2"/>`,
      dot: "#ef4444",
    },
  }[tone];

  const refreshTag = autoDownloadUrl
    ? `<meta http-equiv="refresh" content="1;url=${escHtml(autoDownloadUrl)}">`
    : "";
  const emailChip = verifiedEmail
    ? `<div class="email-chip"><span class="email-dot"></span><span>${escHtml(verifiedEmail)}</span><span class="email-tag">Verified</span></div>`
    : "";

  const html = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width,initial-scale=1">
  <meta name="color-scheme" content="light only">
  ${refreshTag}
  <title>${escHtml(title)} — ClearStep</title>
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
  <link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=Plus+Jakarta+Sans:wght@600;700;800&display=swap" rel="stylesheet">
  <style>
    :root, html, body {
      color-scheme: light only;
      forced-color-adjust: none;
    }
    :root {
      --bg: #f1f9fc;
      --orb1: rgba(94, 234, 212, 0.36);
      --orb2: rgba(147, 213, 253, 0.34);
      --dot-grid: rgba(11, 45, 72, 0.055);
      --card: rgba(255, 255, 255, 0.96);
      --card-border: rgba(11, 45, 72, 0.09);
      --card-shadow: 0 28px 70px rgba(11, 45, 72, 0.11), 0 4px 14px rgba(11, 45, 72, 0.04);
      --ink: #0b2d48;
      --body: #3e5871;
      --muted: #627d98;
      --surface: #f4f9fc;
      --surface-b: #dcebf3;
      --pill-bg: ${palette.pillBgLight};
      --pill-b: ${palette.pillBorderLight};
      --pill-txt: ${palette.pillTxtLight};
      --tile-b-bg: #eef6fd; --tile-b-bd: #d5e6f8; --tile-b-ink: #1562ad;
      --tile-t-bg: #eaf8f5; --tile-t-bd: #c5ebe2; --tile-t-ink: #0b7a72;
      --tile-p-bg: #f2f1fd; --tile-p-bd: #dcd9fa; --tile-p-ink: #5442cc;
    }
    *, *::before, *::after { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100dvh;
      display: grid;
      place-items: center;
      padding: 28px 16px;
      font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif;
      color: var(--ink);
      background:
        radial-gradient(circle at 18% 18%, var(--orb1), transparent 40%),
        radial-gradient(circle at 84% 82%, var(--orb2), transparent 42%),
        var(--bg);
      position: relative;
      overflow-x: hidden;
      -webkit-font-smoothing: antialiased;
    }
    .grid-bg {
      position: fixed;
      inset: 0;
      pointer-events: none;
      background-image: radial-gradient(var(--dot-grid) 1.2px, transparent 1.2px);
      background-size: 28px 28px;
      mask-image: radial-gradient(circle at center, black 40%, transparent 90%);
    }
    .card {
      position: relative;
      z-index: 1;
      max-width: 520px;
      width: 100%;
      background: var(--card);
      backdrop-filter: blur(18px);
      -webkit-backdrop-filter: blur(18px);
      border: 1px solid var(--card-border);
      border-radius: 26px;
      box-shadow: var(--card-shadow);
      overflow: hidden;
    }
    .accent-bar {
      height: 4px;
      background: linear-gradient(90deg, #0b2d48 0%, #0d9488 55%, #2dd4bf 100%);
    }
    .head {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      padding: 20px 26px 16px;
      border-bottom: 1px solid var(--surface-b);
    }
    .brand {
      display: inline-flex;
      align-items: center;
      gap: 10px;
      text-decoration: none;
      color: var(--ink);
    }
    .logo {
      display: inline-grid;
      place-items: center;
      width: 34px;
      height: 34px;
      border-radius: 10px;
      background: #0b2d48;
      border: 1px solid rgba(255,255,255,0.14);
      box-shadow: 0 6px 16px rgba(11,45,72,0.22);
    }
    .word {
      font-family: 'Plus Jakarta Sans', 'Inter', sans-serif;
      font-size: 20px;
      font-weight: 800;
      letter-spacing: -0.03em;
    }
    .word span { color: #0d9488; }
    .badge {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 5px 12px;
      border-radius: 999px;
      background: var(--pill-bg);
      border: 1px solid var(--pill-b);
      color: var(--pill-txt);
      font-size: 11px;
      font-weight: 700;
      letter-spacing: 0.04em;
      text-transform: uppercase;
      white-space: nowrap;
    }
    .badge-dot {
      width: 7px;
      height: 7px;
      border-radius: 50%;
      background: ${palette.dot};
      box-shadow: 0 0 0 3px ${palette.pillBorderLight};
    }
    .body {
      padding: 28px 28px 24px;
      text-align: center;
    }
    .hero-icon {
      width: 64px;
      height: 64px;
      margin: 0 auto 18px;
      border-radius: 20px;
      background: ${palette.iconBg};
      box-shadow: 0 14px 30px ${palette.iconShadow};
      display: grid;
      place-items: center;
    }
    @media (prefers-reduced-motion: no-preference) {
      .hero-icon { animation: popIn 0.45s cubic-bezier(0.22, 1, 0.36, 1) both; }
      @keyframes popIn { from { opacity: 0; transform: scale(0.84) translateY(8px); } to { opacity: 1; transform: scale(1) translateY(0); } }
    }
    h1 {
      margin: 0 0 10px;
      font-family: 'Plus Jakarta Sans', 'Inter', sans-serif;
      font-size: 26px;
      font-weight: 800;
      letter-spacing: -0.03em;
      line-height: 1.18;
    }
    .lead {
      margin: 0 auto 18px;
      max-width: 400px;
      font-size: 14.5px;
      line-height: 1.6;
      color: var(--body);
    }
    .email-chip {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      max-width: 100%;
      padding: 7px 10px 7px 13px;
      margin: 0 auto 22px;
      border-radius: 999px;
      background: var(--surface);
      border: 1px solid var(--surface-b);
      font-size: 13px;
      font-weight: 600;
      color: var(--ink);
      word-break: break-all;
    }
    .email-dot {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      background: #10b981;
      flex-shrink: 0;
    }
    .email-tag {
      padding: 2px 8px;
      border-radius: 999px;
      background: var(--pill-bg);
      color: var(--pill-txt);
      font-size: 10.5px;
      font-weight: 700;
      letter-spacing: 0.03em;
      text-transform: uppercase;
      flex-shrink: 0;
    }
    .cta {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 8px;
      padding: 14px 28px;
      margin: 0 auto 22px;
      border-radius: 999px;
      background: linear-gradient(135deg, #0d9488 0%, #0b7a75 100%);
      color: #ffffff;
      text-decoration: none;
      font-family: 'Plus Jakarta Sans', 'Inter', sans-serif;
      font-weight: 700;
      font-size: 15px;
      box-shadow: 0 12px 28px rgba(13,148,136,0.32);
      transition: transform 0.15s ease, box-shadow 0.15s ease;
    }
    .cta:hover { transform: translateY(-1px); box-shadow: 0 16px 32px rgba(13,148,136,0.40); }
    .steps-card {
      text-align: left;
      background: var(--surface);
      border: 1px solid var(--surface-b);
      border-radius: 16px;
      padding: 16px 18px;
      margin-bottom: 18px;
    }
    .steps-title {
      font-size: 11px;
      font-weight: 800;
      color: var(--muted);
      text-transform: uppercase;
      letter-spacing: 0.07em;
      margin-bottom: 12px;
    }
    .step-list {
      display: grid;
      gap: 11px;
    }
    .step-item {
      display: grid;
      grid-template-columns: 24px minmax(0, 1fr);
      gap: 11px;
      align-items: start;
      font-size: 13.5px;
      line-height: 1.48;
      color: var(--body);
    }
    .step-item b {
      color: var(--ink);
      font-weight: 600;
    }
    .step-num {
      width: 24px;
      height: 24px;
      border-radius: 999px;
      background: #0b2d48;
      color: #fff;
      font-size: 11.5px;
      font-weight: 800;
      display: grid;
      place-items: center;
      margin-top: 1px;
    }
    .step-item:last-child .step-num { background: #0d9488; color: #fff; }
    .tiles {
      display: grid;
      grid-template-columns: repeat(3, minmax(0, 1fr));
      gap: 8px;
      margin-bottom: 4px;
    }
    .tile {
      border-radius: 12px;
      padding: 10px 8px;
      text-align: center;
      border: 1px solid;
    }
    .tile b { display: block; font-family: 'Plus Jakarta Sans', sans-serif; font-size: 13.5px; font-weight: 800; }
    .tile span { display: block; font-size: 11px; color: var(--body); margin-top: 2px; }
    .t-blue { background: var(--tile-b-bg); border-color: var(--tile-b-bd); }
    .t-blue b { color: var(--tile-b-ink); }
    .t-teal { background: var(--tile-t-bg); border-color: var(--tile-t-bd); }
    .t-teal b { color: var(--tile-t-ink); }
    .t-purple { background: var(--tile-p-bg); border-color: var(--tile-p-bd); }
    .t-purple b { color: var(--tile-p-ink); }
    .foot {
      padding: 14px 26px;
      background: var(--surface);
      border-top: 1px solid var(--surface-b);
      text-align: center;
      font-size: 11.5px;
      line-height: 1.5;
      color: var(--muted);
    }
    @media (max-width: 480px) {
      .body { padding: 24px 18px 20px; }
      .head { padding: 16px 18px 14px; }
      h1 { font-size: 22px; }
      .tiles { grid-template-columns: 1fr; }
      .tile { display: flex; justify-content: space-between; align-items: center; padding: 9px 12px; text-align: left; }
      .tile span { margin-top: 0; }
    }
  </style>
</head>
<body>
  <div class="grid-bg" aria-hidden="true"></div>
  <main class="card">
    <div class="accent-bar"></div>
    <header class="head">
      <div class="brand">
        <span class="logo" aria-hidden="true">
          <svg viewBox="0 0 48 48" width="24" height="24" fill="none"><path d="M12 31H20V23.5H28V16H36" stroke="#FFFFFF" stroke-width="4.4" stroke-linecap="round" stroke-linejoin="round"/></svg>
        </span>
        <span class="word">Clear<span>Step</span></span>
      </div>
      <span class="badge"><span class="badge-dot"></span>${escHtml(badge)}</span>
    </header>
    <section class="body">
      <div class="hero-icon" aria-hidden="true">
        <svg viewBox="0 0 24 24" width="32" height="32" fill="none">${palette.iconSvg}</svg>
      </div>
      <h1>${escHtml(title)}</h1>
      <p class="lead">${escHtml(message)}</p>
      ${emailChip}
      ${extraHtml}
      <div class="tiles">
        <div class="tile t-blue"><b>22 Rules</b><span>On-device safety</span></div>
        <div class="tile t-teal"><b>6 Languages</b><span>Full RTL Arabic</span></div>
        <div class="tile t-purple"><b>Zero Accounts</b><span>Offline SOS ready</span></div>
      </div>
    </section>
    <footer class="foot">
      Educational hackathon prototype — not a medical diagnosis or prescription.<br>
      ClearStep · tensormind.app · Safe to close this tab anytime
    </footer>
  </main>
</body>
</html>`;
  return new Response(html, {
    status: tone === "err" ? 403 : 200,
    headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" },
  });
}

function mapFirebaseAuthError(code: string): string {
  if (code.includes("INVALID_EMAIL")) return "Please enter a valid email address.";
  if (code.includes("INVALID_OOB_CODE")) return "That verification link is invalid. Please request a fresh one.";
  if (code.includes("EXPIRED_OOB_CODE")) return "That verification link expired. Please request a new one.";
  if (code.includes("TOO_MANY_ATTEMPTS")) return "Too many attempts. Please wait a few minutes before retrying.";
  return "Could not complete email verification. Please try again.";
}

interface ApkReleaseMeta {
  url: string;
  version: string;
  sha256: string;
  sizeBytes: number;
  provider: "direct" | "github_private";
  githubToken: string;
  available: boolean;
}

let apkMetaCache: { meta: ApkReleaseMeta; fetchedAtMs: number } | null = null;
const APK_META_TTL_MS = 15_000;

export async function resolveApkRelease(env: Env, forceFresh = false): Promise<ApkReleaseMeta> {
  const envUrl = (env.APK_DOWNLOAD_URL ?? "").trim();
  const envVer = (env.APK_VERSION ?? "1.0.0").trim().replace(/[^\w.\-]/g, "") || "1.0.0";
  const envSha = (env.APK_SHA256 ?? "").trim();
  const envGhTok = (env.GITHUB_RELEASE_TOKEN ?? "").trim();

  if (envUrl.startsWith("https://")) {
    const isGh = envUrl.startsWith("https://api.github.com/");
    return {
      url: envUrl,
      version: envVer,
      sha256: envSha,
      sizeBytes: 0,
      provider: isGh ? "github_private" : "direct",
      githubToken: envGhTok,
      available: isGh ? envGhTok.length >= 10 : true,
    };
  }

  const now = Date.now();
  if (!forceFresh && apkMetaCache && now - apkMetaCache.fetchedAtMs < APK_META_TTL_MS) {
    return apkMetaCache.meta;
  }

  const sa = parseServiceAccount(env);
  if (!sa) {
    return { url: "", version: envVer, sha256: envSha, sizeBytes: 0, provider: "direct", githubToken: envGhTok, available: false };
  }
  const token = await getAccessToken(sa);
  if (!token) {
    return apkMetaCache?.meta ?? { url: "", version: envVer, sha256: envSha, sizeBytes: 0, provider: "direct", githubToken: envGhTok, available: false };
  }
  const dbUrl = resolveDbUrl(env);
  try {
    const [relRes, tokRes] = await Promise.all([
      fetch(`${dbUrl}/clearstep/apkRelease.json`, {
        headers: { Authorization: `Bearer ${token}` },
        signal: AbortSignal.timeout(4000),
      }).then((r) => (r.ok ? r.json() : null)) as Promise<Record<string, unknown> | null>,
      fetch(`${dbUrl}/clearstep/apkReleaseToken.json`, {
        headers: { Authorization: `Bearer ${token}` },
        signal: AbortSignal.timeout(4000),
      }).then((r) => (r.ok ? r.json() : null)) as Promise<Record<string, unknown> | null>,
    ]);
    const url = typeof relRes?.url === "string" ? relRes.url.trim() : "";
    const provider: "direct" | "github_private" =
      relRes?.provider === "github_private" || url.startsWith("https://api.github.com/") ? "github_private" : "direct";
    const rtdbTok = typeof tokRes?.value === "string" ? tokRes.value.trim() : "";
    const ghToken = envGhTok || rtdbTok;
    const meta: ApkReleaseMeta = {
      url,
      version: (typeof relRes?.version === "string" && relRes.version.trim().replace(/[^\w.\-]/g, "")) || envVer,
      sha256: typeof relRes?.sha256 === "string" ? relRes.sha256.trim() : envSha,
      sizeBytes: Number(relRes?.sizeBytes ?? 0) || 0,
      provider,
      githubToken: ghToken,
      available: url.startsWith("https://") && (provider === "direct" || ghToken.length >= 10),
    };
    apkMetaCache = { meta, fetchedAtMs: now };
    return meta;
  } catch {
    return apkMetaCache?.meta ?? { url: "", version: envVer, sha256: envSha, sizeBytes: 0, provider: "direct", githubToken: envGhTok, available: false };
  }
}

async function fetchApkStream(release: ApkReleaseMeta): Promise<Response> {
  if (release.provider === "github_private") {
    const firstRes = await fetch(release.url, {
      method: "GET",
      redirect: "manual",
      headers: {
        Authorization: `Bearer ${release.githubToken}`,
        Accept: "application/octet-stream",
        "User-Agent": "ClearStep-API/1.0",
        "X-GitHub-Api-Version": "2022-11-28",
      },
      signal: AbortSignal.timeout(15_000),
    });
    if (firstRes.status >= 300 && firstRes.status < 400) {
      const signedLoc = (firstRes.headers.get("Location") ?? "").trim();
      if (!signedLoc.startsWith("https://")) {
        return new Response("Invalid redirect", { status: 502 });
      }
      // Follow signed GitHub asset URL WITHOUT forwarding the Authorization header
      return await fetch(signedLoc, { method: "GET", signal: AbortSignal.timeout(45_000) });
    }
    return firstRes;
  }
  return await fetch(release.url, { method: "GET", redirect: "follow", signal: AbortSignal.timeout(45_000) });
}

function isResendConfigured(env: Env): boolean {
  return (env.RESEND_API_KEY ?? "").trim().length >= 8;
}

export async function handleDownloadRequest(
  request: Request,
  env: Env,
  countryCode: string,
  countryName: string,
  headers: Record<string, string>,
): Promise<Response> {
  const ban = await checkIpBan(request, env, true);
  if (ban.banned) {
    return new Response(
      JSON.stringify({ ok: false, blocked: true, error: "Downloads from this network have been restricted." }),
      { status: 403, headers: { ...headers, "Cache-Control": "no-store" } },
    );
  }

  // Anti-bot checks: require allowed browser Origin + reject obvious scripting User-Agents
  if (!isAllowedOriginHeader(request, env) || isObviousBotUserAgent(request)) {
    return new Response(
      JSON.stringify({ ok: false, blocked: true, error: "Automated or unauthorized requests are blocked." }),
      { status: 403, headers: { ...headers, "Cache-Control": "no-store" } },
    );
  }

  const contentLen = Number(request.headers.get("content-length") ?? "0");
  if (contentLen > 4_096) {
    return new Response(JSON.stringify({ ok: false, error: "Payload too large" }), { status: 413, headers });
  }

  const body = await request.json().catch(() => ({}));
  const parsed = DownloadRequestSchema.safeParse(body);
  if (!parsed.success) {
    return new Response(
      JSON.stringify({ ok: false, error: "Please check the educational disclaimer box and enter a valid email address." }),
      { status: 400, headers },
    );
  }

  // Honeypot trap: silently succeed without sending any email or consuming quota!
  if ((parsed.data.website ?? "").trim().length > 0) {
    return new Response(
      JSON.stringify({ ok: true, provider: "resend_link", email: parsed.data.email, message: "Download link sent! Check your inbox." }),
      { status: 200, headers: { ...headers, "Cache-Control": "no-store" } },
    );
  }

  // Timing trap: reject instant bot submits (< 1.2s after modal open)
  if (typeof parsed.data.formElapsedMs === "number" && parsed.data.formElapsedMs < MIN_HUMAN_SUBMIT_MS) {
    return new Response(
      JSON.stringify({ ok: false, error: "Please wait a moment and try again." }),
      { status: 429, headers: { ...headers, "Cache-Control": "no-store" } },
    );
  }

  // Strict email provider allowlist: ONLY gmail.com, outlook.com, hotmail.com (blocks ALL temp mail!)
  const canon = canonicalizeEmail(parsed.data.email);
  if (!canon.allowed) {
    await logLandingEvent(request, env, {
      eventId: `LP-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
      event: "download_blocked",
      section: "CTA_FOOTER",
      label: `domain:${(canon.domain || "invalid").slice(0, 40)}`,
      countryCode,
      countryName,
    }).catch(() => undefined);
    return new Response(
      JSON.stringify({ ok: false, code: DISALLOWED_EMAIL_ERROR, error: DISALLOWED_EMAIL_ERROR }),
      { status: 400, headers: { ...headers, "Cache-Control": "no-store" } },
    );
  }

  const safeContinue = isAllowedContinueUrl(parsed.data.continueUrl, env);
  if (!safeContinue) {
    return new Response(
      JSON.stringify({ ok: false, error: "This page origin is not authorized for email verification." }),
      { status: 400, headers },
    );
  }

  const emailKey = await emailToDocKey(parsed.data.email);
  const canonEmailKey = await emailToDocKey(canon.canonical);
  const rl = await checkEmailRateLimits(ban.identity.ipKey, canonEmailKey, env);
  if (!rl.allowed) {
    return new Response(
      JSON.stringify({
        ok: false,
        error: rl.reason,
        retryAfterSec: rl.retryAfterSec,
      }),
      { status: rl.status, headers: { ...headers, "Cache-Control": "no-store", "Retry-After": String(rl.retryAfterSec) } },
    );
  }

  const geo = extractApproxGeo(request);
  const sourceLabel = (parsed.data.source ?? "landing").slice(0, 48);
  const apkMeta = await resolveApkRelease(env);
  const version = apkMeta.version;
  const available = apkMeta.available;

  // PRIMARY: Pure 1-click SaaS HTML email via Resend (ClearStep <noreply@tensormind.app>)
  if (isResendConfigured(env)) {
    const emailToken = await signDownloadToken(
      {
        emailKey,
        email: parsed.data.email,
        ipKey: ban.identity.ipKey,
        kind: "email",
        exp: Date.now() + EMAIL_TOKEN_TTL_MS,
        jti: crypto.randomUUID().slice(0, 14),
      },
      env,
    );
    const workerOrigin = new URL(request.url).origin;
    const directDownloadUrl = `${workerOrigin}/api/download-apk?token=${encodeURIComponent(emailToken)}`;
    const fromAddr = (env.EMAIL_FROM ?? "ClearStep <noreply@tensormind.app>").trim();

    const sendRes = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${env.RESEND_API_KEY!.trim()}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        from: fromAddr,
        to: [parsed.data.email],
        subject: available
          ? `Your ClearStep v${version} Android download is ready`
          : "Verify your email for ClearStep Android",
        html: buildDownloadEmailHtml(parsed.data.email, directDownloadUrl, version, available),
        text: buildDownloadEmailText(directDownloadUrl, version, available),
      }),
      signal: AbortSignal.timeout(10_000),
    });

    if (!sendRes.ok) {
      const errTxt = (await sendRes.text().catch(() => "")).slice(0, 220);
      console.log(JSON.stringify({ ts: new Date().toISOString(), resendErr: sendRes.status, detail: errTxt }));
      return new Response(
        JSON.stringify({ ok: false, error: "Could not deliver email right now. Please make sure tensormind.app is verified in Resend and retry." }),
        { status: 502, headers },
      );
    }

    await Promise.allSettled([
      upsertDownloadDoc(
        env,
        emailKey,
        {
          email: { stringValue: parsed.data.email },
          emailKey: { stringValue: emailKey },
          provider: { stringValue: "resend_link" },
          status: { stringValue: "pending" },
          agreedEducational: { booleanValue: true },
          username: { stringValue: ban.identity.username },
          ipKey: { stringValue: ban.identity.ipKey },
          ipAddress: { stringValue: ban.identity.ipAddress },
          deviceType: { stringValue: ban.identity.deviceType },
          countryCode: { stringValue: countryCode },
          approxLocation: { stringValue: geo.approxLocation },
          city: { stringValue: geo.city },
          region: { stringValue: geo.region },
          timezone: { stringValue: geo.timezone },
          source: { stringValue: sourceLabel },
        },
        [
          "email", "emailKey", "provider", "status", "agreedEducational", "username", "ipKey",
          "ipAddress", "deviceType", "countryCode", "approxLocation", "city",
          "region", "timezone", "source",
        ],
        [
          { fieldPath: "requestedAt", setToServerValue: "REQUEST_TIME" },
          { fieldPath: "agreedAt", setToServerValue: "REQUEST_TIME" },
        ],
        {
          email: parsed.data.email,
          provider: "resend_link",
          status: "pending",
          agreedEducational: true,
          username: ban.identity.username,
          ipKey: ban.identity.ipKey,
          ipAddress: ban.identity.ipAddress,
          deviceType: ban.identity.deviceType,
          approxLocation: geo.approxLocation,
          requestedAt: { ".sv": "timestamp" },
        },
      ),
      logLandingEvent(request, env, {
        eventId: `LP-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
        event: "download_verification_sent",
        section: "CTA_FOOTER",
        label: `${sourceLabel}:resend_link`.slice(0, 64),
        countryCode,
        countryName,
      }),
    ]);

    return new Response(
      JSON.stringify({
        ok: true,
        provider: "resend_link",
        email: parsed.data.email,
        available,
        expiresInSec: Math.round(EMAIL_TOKEN_TTL_MS / 1000),
        message: "Download link sent from noreply@tensormind.app! Open your email and tap the button to verify & download.",
      }),
      { status: 200, headers: { ...headers, "Cache-Control": "no-store" } },
    );
  }

  // Fallback: Firebase Auth email link if RESEND_API_KEY is ever removed
  const webApiKey = (env.FIREBASE_WEB_API_KEY ?? "").trim();
  if (!webApiKey) {
    return new Response(JSON.stringify({ ok: false, error: "Email service is not configured yet." }), { status: 503, headers });
  }
  safeContinue.searchParams.set("verify", "1");
  const fbRes = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:sendOobCode?key=${encodeURIComponent(webApiKey)}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        requestType: "EMAIL_SIGNIN",
        email: parsed.data.email,
        continueUrl: safeContinue.toString(),
        canHandleCodeInApp: true,
      }),
      signal: AbortSignal.timeout(8000),
    },
  );
  if (!fbRes.ok) {
    const errJson = (await fbRes.json().catch(() => ({}))) as { error?: { message?: string } };
    return new Response(JSON.stringify({ ok: false, error: mapFirebaseAuthError(errJson.error?.message ?? "UNKNOWN") }), { status: 400, headers });
  }

  return new Response(
    JSON.stringify({
      ok: true,
      provider: "firebase_link",
      email: parsed.data.email,
      message: "Verification link sent! Open your inbox and click the link.",
    }),
    { status: 200, headers: { ...headers, "Cache-Control": "no-store" } },
  );
}

// Kept for Firebase fallback link completion if ever needed
export async function handleDownloadVerify(
  request: Request,
  env: Env,
  countryCode: string,
  countryName: string,
  headers: Record<string, string>,
): Promise<Response> {
  const ban = await checkIpBan(request, env, true);
  if (ban.banned) {
    return new Response(JSON.stringify({ ok: false, blocked: true, error: "Downloads from this network have been restricted." }), { status: 403, headers });
  }
  const body = await request.json().catch(() => ({}));
  const parsed = DownloadVerifySchema.safeParse(body);
  if (!parsed.success) {
    return new Response(JSON.stringify({ ok: false, error: "Invalid verification request." }), { status: 400, headers });
  }
  const webApiKey = (env.FIREBASE_WEB_API_KEY ?? "").trim();
  const oobCode = extractOobCode(parsed.data.oobCodeOrLink);
  if (!webApiKey || oobCode.length < 6) {
    return new Response(JSON.stringify({ ok: false, error: "Invalid verification link." }), { status: 400, headers });
  }

  const signRes = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:signInWithEmailLink?key=${encodeURIComponent(webApiKey)}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: parsed.data.email, oobCode }),
      signal: AbortSignal.timeout(8000),
    },
  );
  if (!signRes.ok) {
    const errJson = (await signRes.json().catch(() => ({}))) as { error?: { message?: string } };
    return new Response(JSON.stringify({ ok: false, error: mapFirebaseAuthError(errJson.error?.message ?? "UNKNOWN") }), { status: 400, headers });
  }

  const emailKey = await emailToDocKey(parsed.data.email);
  const geo = extractApproxGeo(request);
  const apkMeta = await resolveApkRelease(env);
  const version = apkMeta.version;
  const available = apkMeta.available;

  await Promise.allSettled([
    upsertDownloadDoc(
      env,
      emailKey,
      {
        email: { stringValue: parsed.data.email },
        emailKey: { stringValue: emailKey },
        provider: { stringValue: "firebase_link" },
        emailVerified: { booleanValue: true },
        status: { stringValue: "verified" },
        agreedEducational: { booleanValue: true },
        username: { stringValue: ban.identity.username },
        ipKey: { stringValue: ban.identity.ipKey },
        ipAddress: { stringValue: ban.identity.ipAddress },
        deviceType: { stringValue: ban.identity.deviceType },
        countryCode: { stringValue: countryCode },
        approxLocation: { stringValue: geo.approxLocation },
      },
      ["email", "emailKey", "provider", "emailVerified", "status", "agreedEducational", "username", "ipKey", "ipAddress", "deviceType", "countryCode", "approxLocation"],
      [{ fieldPath: "verifiedAt", setToServerValue: "REQUEST_TIME" }],
      { email: parsed.data.email, provider: "firebase_link", emailVerified: true, status: "verified", verifiedAt: { ".sv": "timestamp" } },
    ),
    logLandingEvent(request, env, {
      eventId: `LP-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
      event: "email_verified",
      section: "CTA_FOOTER",
      label: `firebase_link:${available ? "ready" : "coming_soon"}`,
      countryCode,
      countryName,
    }),
  ]);

  const token = await signDownloadToken(
    {
      emailKey,
      email: parsed.data.email,
      ipKey: ban.identity.ipKey,
      kind: "session",
      exp: Date.now() + 10 * 60 * 1000,
      jti: crypto.randomUUID().slice(0, 14),
    },
    env,
  );
  const workerOrigin = new URL(request.url).origin;
  return new Response(
    JSON.stringify({
      ok: true,
      verified: true,
      email: parsed.data.email,
      available,
      version,
      downloadUrl: available ? `${workerOrigin}/api/download-apk?token=${encodeURIComponent(token)}` : null,
      message: available ? "Email verified! Download ready." : "Email verified! APK coming soon.",
    }),
    { status: 200, headers: { ...headers, "Cache-Control": "no-store" } },
  );
}

export async function handleDownloadApk(
  request: Request,
  env: Env,
  countryCode: string,
  countryName: string,
  headers: Record<string, string>,
): Promise<Response> {
  const wantsHtml = (request.headers.get("Accept") ?? "").includes("text/html");
  const ban = await checkIpBan(request, env, true);
  if (ban.banned) {
    if (wantsHtml) {
      return buildHtmlStatusPage("Access Restricted", "Blocked", "Downloads from this network have been restricted.", "err");
    }
    return new Response(JSON.stringify({ ok: false, blocked: true, error: "Downloads from this network have been restricted." }), { status: 403, headers });
  }

  const reqUrl = new URL(request.url);
  const rawToken = (reqUrl.searchParams.get("token") ?? "").trim();
  const isDirectStream = reqUrl.searchParams.get("dl") === "1";
  const payload = await verifyDownloadToken(rawToken, env);
  if (!payload) {
    if (wantsHtml && !isDirectStream) {
      return buildHtmlStatusPage("Link Expired or Invalid", "Expired", "This private link expired after 15 minutes. Request a fresh link from ClearStep whenever you're ready.", "err");
    }
    return new Response(JSON.stringify({ ok: false, error: "Download link expired or invalid." }), { status: 403, headers });
  }

  const isEmailToken = payload.kind === "email";
  // When browser opens the emailed link (HTML view), mark verified & auto-start direct APK download without bouncing to any login page.
  const apkMeta = await resolveApkRelease(env);
  const hasApk = apkMeta.available;

  if (!hasApk) {
    await Promise.allSettled([
      upsertDownloadDoc(
        env,
        payload.emailKey,
        { emailVerified: { booleanValue: true }, status: { stringValue: "verified" } },
        ["emailVerified", "status"],
        [{ fieldPath: "verifiedAt", setToServerValue: "REQUEST_TIME" }],
        { emailVerified: true, status: "verified", verifiedAt: { ".sv": "timestamp" } },
      ),
      logLandingEvent(request, env, {
        eventId: `LP-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
        event: "email_verified",
        section: "CTA_FOOTER",
        label: "email_click:coming_soon",
        countryCode,
        countryName,
      }),
    ]);
    if (wantsHtml && !isDirectStream) {
      const stepsHtml = `<div class="steps-card">
        <div class="steps-title">What happens next</div>
        <div class="step-list">
          <div class="step-item"><span class="step-num">1</span><div>Your address is <b>permanently verified</b> — no need to go back or fill out the form again.</div></div>
          <div class="step-item"><span class="step-num">2</span><div>As soon as the signed APK is published, we'll email a direct <b>1-tap download link</b> straight to your inbox.</div></div>
          <div class="step-item"><span class="step-num">3</span><div>Tap the APK on Android and allow <b>"Install unknown apps"</b> if prompted.</div></div>
        </div>
      </div>`;
      return buildHtmlStatusPage(
        "Email Verified — You're All Set!",
        "APK Coming Soon",
        "Your email has been verified and saved for private ClearStep Android release access.",
        "ok",
        stepsHtml,
        "",
        payload.email,
      );
    }
    return new Response(JSON.stringify({ ok: false, verified: true, available: false, message: "Email verified — APK coming soon." }), { status: 404, headers });
  }

  const version = apkMeta.version;

  // HTML landing-free instant install view: marks verified immediately + auto-triggers &dl=1 binary stream + shows Install guide & Download Again button!
  if (wantsHtml && !isDirectStream) {
    const streamUrl = `${reqUrl.origin}/api/download-apk?token=${encodeURIComponent(rawToken)}&dl=1`;
    await upsertDownloadDoc(
      env,
      payload.emailKey,
      { emailVerified: { booleanValue: true }, status: { stringValue: "verified" } },
      ["emailVerified", "status"],
      [{ fieldPath: "verifiedAt", setToServerValue: "REQUEST_TIME" }],
      { emailVerified: true, status: "verified", verifiedAt: { ".sv": "timestamp" } },
    );
    const installHtml = `
      <a class="cta" href="${escHtml(streamUrl)}">Download ClearStep APK (v${escHtml(version)}) &rarr;</a>
      <div class="steps-card">
        <div class="steps-title">Quick Android Install</div>
        <div class="step-list">
          <div class="step-item"><span class="step-num">1</span><div>Open the downloaded <b>ClearStep-v${escHtml(version)}.apk</b> on your Android phone.</div></div>
          <div class="step-item"><span class="step-num">2</span><div>If prompted, allow <b>"Install unknown apps"</b> for your browser.</div></div>
          <div class="step-item"><span class="step-num">3</span><div>Tap <b>Install</b> &amp; open ClearStep — emergency SOS guides work even offline.</div></div>
        </div>
      </div>`;
    return buildHtmlStatusPage(
      "Downloading ClearStep…",
      `v${version} · Ready`,
      "Your download starts automatically in a second. Tap the button below if it doesn't begin.",
      "ok",
      installHtml,
      streamUrl,
      payload.email,
    );
  }

  if (isEmailToken) {
    const allowed = await checkAndBumpEmailTokenUse(payload.jti, env);
    if (!allowed) {
      if (wantsHtml) {
        return buildHtmlStatusPage("Download Limit Reached", "Limit Reached", `This link reached its ${EMAIL_TOKEN_MAX_USES}-open limit. Request a fresh link when needed.`, "err");
      }
      return new Response(JSON.stringify({ ok: false, error: "Link download limit reached." }), { status: 403, headers });
    }
  } else if (payload.ipKey !== ban.identity.ipKey) {
    return new Response(JSON.stringify({ ok: false, error: "Link must be opened from the same network." }), { status: 403, headers });
  }

  const upstreamRes = await fetchApkStream(apkMeta);
  if (!upstreamRes.ok || !upstreamRes.body) {
    if (wantsHtml) {
      return buildHtmlStatusPage("Temporarily Unavailable", "Retry Soon", "The APK release could not be reached right now. Please try again shortly.", "warn");
    }
    return new Response(JSON.stringify({ ok: false, error: "APK release temporarily unreachable." }), { status: 502, headers });
  }

  await Promise.allSettled([
    upsertDownloadDoc(
      env,
      payload.emailKey,
      { emailVerified: { booleanValue: true }, status: { stringValue: "downloaded" } },
      ["emailVerified", "status"],
      [
        { fieldPath: "verifiedAt", setToServerValue: "REQUEST_TIME" },
        { fieldPath: "lastDownloadedAt", setToServerValue: "REQUEST_TIME" },
        { fieldPath: "downloadCount", increment: { integerValue: "1" } },
      ],
      {
        emailVerified: true,
        status: "downloaded",
        downloadCount: { ".sv": { increment: 1 } },
        lastDownloadedAt: { ".sv": "timestamp" },
      },
    ),
    logLandingEvent(request, env, {
      eventId: `LP-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
      event: "apk_download_started",
      section: "CTA_FOOTER",
      label: `v${version}:email_link`,
      countryCode,
      countryName,
    }),
  ]);

  const resHeaders = new Headers({
    "Content-Type": "application/vnd.android.package-archive",
    "Content-Disposition": `attachment; filename="ClearStep-v${version}.apk"`,
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
    "Access-Control-Allow-Origin": "*",
  });
  const len = upstreamRes.headers.get("content-length");
  if (len) resHeaders.set("Content-Length", len);
  return new Response(upstreamRes.body, { status: 200, headers: resHeaders });
}
