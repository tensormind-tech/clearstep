import { detectRegionFromRequest } from "./clinical/region";
import { runInputGuard } from "./clinical/inputGuard";
import { evaluateSafetyRules } from "./rules";
import { runMedicineCheck } from "./retrieval/connectors";
import { fetchNearbyTopClinics, fetchVisualGuides } from "./retrieval/serpapi";
import { createSerpQuotaContext, getSerpQuotaStatus } from "./retrieval/serpapiQuota";
import { FollowupChatSchema, handleFollowupChat } from "./pipeline/followup";
import { runTriagePipeline, TriageRequestSchema } from "./pipeline/orchestrate";
import { QuizAnalyzeRequestSchema, runQuizAnalysis } from "./pipeline/quizAnalyze";
import { handleUrgentExplain, UrgentExplainSchema } from "./pipeline/urgentExplain";
import { checkIpBan } from "./telemetry/bans";
import { getApiControlConfig } from "./telemetry/apiConfig";
import { handleDataRemovalRequest } from "./telemetry/dataRequests";
import { handleDownloadApk, handleDownloadRequest, handleDownloadVerify, resolveApkRelease } from "./telemetry/downloads";
import { ALLOWED_LANDING_EVENTS, ALLOWED_SECTIONS, logApiEvent, logLandingEvent, logSectionDwell } from "./telemetry/firebase";
import { fetchClearStepAppStatus, fetchClearStepSiteStatus } from "./telemetry/remoteConfig";
import { Env } from "./types";
import { z } from "zod";

const TelemetryPingSchema = z.object({
  section: z.string().trim().min(2).max(24),
  durationMs: z.number().finite().min(1000).max(3_600_000),
});

const LandingTelemetrySchema = z.object({
  event: z.string().trim().min(2).max(24),
  section: z.string().trim().max(24).optional(),
  label: z.string().trim().max(64).optional(),
  durationMs: z.number().finite().min(0).max(3_600_000).optional(),
  referrerHost: z.string().trim().max(80).optional(),
});

const NearbyCareSchema = z.object({
  query: z.string().trim().min(2).max(60).optional(),
  area: z.string().trim().min(2).max(64),
});

const VisualGuidesSchema = z.object({
  topic: z.string().trim().min(2).max(64),
});

function formatCooldownMessage(
  reason: string,
  retryAfterSec: number,
  monthLimit = 30,
  burstLimit = 5,
): string {
  if (reason === "loop_guard") {
    return "Too many live searches in a short period. Please wait a bit before trying again.";
  }
  if (reason === "monthly_limit") {
    return `Monthly live search limit (${monthLimit}/${monthLimit}) reached. Offline guides and standard medical databases still work.`;
  }
  if (reason === "cooldown") {
    const h = Math.floor(retryAfterSec / 3600);
    const m = Math.max(1, Math.ceil((retryAfterSec % 3600) / 60));
    const wait = h > 0 ? `${h}h ${m}m` : `${m}m`;
    return `${burstLimit} searches used — cooling down for ${wait}. Standard medical sources still work.`;
  }
  return "Live search temporarily unavailable.";
}

const SECURITY_HEADERS: Record<string, string> = {
  "Content-Type": "application/json; charset=utf-8",
  "X-Content-Type-Options": "nosniff",
  "Referrer-Policy": "no-referrer",
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type",
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: SECURITY_HEADERS });
}

function logEvent(fields: Record<string, unknown>) {
  // Zero-PII invariant: NEVER log symptom queries, medication names, or response text.
  console.log(JSON.stringify({ ts: new Date().toISOString(), ...fields }));
}

// Lightweight per-isolate 30s cooldown on fresh /api/triage calls (never persisted, zero PII).
const TRIAGE_COOLDOWN_MS = 30_000;
const lastTriageByIp = new Map<string, number>();

// Sliding-window anti-spam guard on /api/medicine (never logs drug names; respects Dashboard apiConfig).
const medHitsByIp = new Map<string, { timestamps: number[]; lastQueryAtMs: number; lastQueryKey: string }>();

function checkMedicineRateLimit(
  request: Request,
  queryKey: string,
  maxPerMin: number,
  gapSec: number,
): number {
  const ip = request.headers.get("CF-Connecting-IP") ?? "unknown";
  if (ip === "unknown") return 0;
  const now = Date.now();
  if (medHitsByIp.size > 500) medHitsByIp.clear();
  const entry = medHitsByIp.get(ip) ?? { timestamps: [], lastQueryAtMs: 0, lastQueryKey: "" };
  // Allow instant repeat of exact same cached medicine query without triggering cooldown
  const isRepeat = entry.lastQueryKey === queryKey && now - entry.lastQueryAtMs < 60_000;
  entry.timestamps = entry.timestamps.filter((ts) => now - ts < 60_000);
  if (!isRepeat && gapSec > 0 && entry.lastQueryAtMs > 0) {
    const waitGap = gapSec * 1000 - (now - entry.lastQueryAtMs);
    if (waitGap > 0) return Math.ceil(waitGap / 1000);
  }
  if (!isRepeat && entry.timestamps.length >= maxPerMin) {
    const oldest = entry.timestamps[0] ?? now;
    return Math.max(1, Math.ceil((60_000 - (now - oldest)) / 1000));
  }
  entry.timestamps.push(now);
  entry.lastQueryAtMs = now;
  entry.lastQueryKey = queryKey;
  medHitsByIp.set(ip, entry);
  return 0;
}

function checkTriageCooldown(request: Request): number {
  const ip = request.headers.get("CF-Connecting-IP") ?? "unknown";
  if (ip === "unknown") return 0;
  const now = Date.now();
  const prev = lastTriageByIp.get(ip) ?? 0;
  const remaining = TRIAGE_COOLDOWN_MS - (now - prev);
  if (remaining > 0) return Math.ceil(remaining / 1000);
  // Keep map bounded
  if (lastTriageByIp.size > 500) lastTriageByIp.clear();
  return 0;
}

function markTriageCompleted(request: Request) {
  const ip = request.headers.get("CF-Connecting-IP") ?? "unknown";
  if (ip !== "unknown") lastTriageByIp.set(ip, Date.now());
}

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: SECURITY_HEADERS });
    }

    const url = new URL(request.url);
    const requestId = `CS-${crypto.randomUUID().slice(0, 8).toUpperCase()}`;
    const start = Date.now();
    const edgeMeta = detectRegionFromRequest(request);
    let activeSerpCtx: ReturnType<typeof createSerpQuotaContext> | null = null;

    const recordOnce = (status: number, meta?: Record<string, string | number | boolean | null | undefined>, countryCode = edgeMeta.countryCode, countryName = edgeMeta.countryName) => {
      const latencyMs = Date.now() - start;
      ctx.waitUntil(
        logApiEvent(request, env, {
          requestId,
          route: url.pathname,
          method: request.method,
          status,
          latencyMs,
          countryCode,
          countryName,
          meta,
        }),
      );
    };

    try {
      if (url.pathname === "/api/health" && request.method === "GET") {
        return jsonResponse({
          ok: true,
          service: "clearstep-api",
          groqConfigured: Boolean(env.GROQ_API_KEY),
          serpapiConfigured: Boolean(env.SERPAPI_API_KEY),
          firebaseConfigured: Boolean(env.FIREBASE_SERVICE_ACCOUNT),
          ga4Configured: Boolean(env.GA4_MEASUREMENT_ID && env.GA4_API_SECRET),
          requestId,
        });
      }

      if (url.pathname === "/api/serpapi-status" && request.method === "GET") {
        const serpapiMeta = await getSerpQuotaStatus(request, env);
        return jsonResponse({ ok: true, serpapiMeta });
      }

      if (url.pathname === "/api/app-status" && request.method === "GET") {
        const forceFresh = url.searchParams.get("refresh") === "1";
        const statusPayload = await fetchClearStepAppStatus(env, forceFresh);
        return new Response(JSON.stringify(statusPayload), {
          status: 200,
          headers: { ...SECURITY_HEADERS, "Cache-Control": "no-store" },
        });
      }

      if (url.pathname === "/api/site-status" && request.method === "GET") {
        const forceFresh = url.searchParams.get("refresh") === "1";
        const sitePayload = await fetchClearStepSiteStatus(env, forceFresh);
        return new Response(JSON.stringify(sitePayload), {
          status: 200,
          headers: { ...SECURITY_HEADERS, "Cache-Control": "no-store" },
        });
      }

      if (url.pathname === "/api/download-request" && request.method === "POST") {
        return await handleDownloadRequest(request, env, edgeMeta.countryCode, edgeMeta.countryName, SECURITY_HEADERS);
      }

      if (url.pathname === "/api/download-verify" && request.method === "POST") {
        return await handleDownloadVerify(request, env, edgeMeta.countryCode, edgeMeta.countryName, SECURITY_HEADERS);
      }

      if (url.pathname === "/api/download-apk" && request.method === "GET") {
        return await handleDownloadApk(request, env, edgeMeta.countryCode, edgeMeta.countryName, SECURITY_HEADERS);
      }

      if (url.pathname === "/api/data-removal-request" && request.method === "POST") {
        return await handleDataRemovalRequest(request, env, edgeMeta.countryCode, edgeMeta.countryName, SECURITY_HEADERS, ctx);
      }

      // Global IP ban check for app API endpoints (scope: "all")
      if (
        url.pathname === "/api/triage" ||
        url.pathname === "/api/quiz-analyze" ||
        url.pathname === "/api/medicine" ||
        url.pathname === "/api/nearby-care" ||
        url.pathname === "/api/visual-guides" ||
        url.pathname === "/api/followup" ||
        url.pathname === "/api/urgent-explain"
      ) {
        const ban = await checkIpBan(request, env);
        if (ban.banned && ban.scope === "all") {
          recordOnce(403, { reason: "ip_banned", scope: ban.scope });
          return jsonResponse(
            {
              ok: false,
              blocked: true,
              error: "Access from this network has been temporarily restricted.",
              requestId,
            },
            403,
          );
        }
      }

      if (url.pathname === "/api/nearby-care" && request.method === "POST") {
        const contentLen = Number(request.headers.get("content-length") ?? "0");
        if (contentLen > 2_048) {
          recordOnce(413, { reason: "payload_too_large" });
          return jsonResponse({ error: "Payload too large" }, 413);
        }
        const body = await request.json().catch(() => ({}));
        const parsed = NearbyCareSchema.safeParse(body);
        if (!parsed.success) {
          recordOnce(400, { reason: "missing_city" });
          return jsonResponse(
            {
              ok: false,
              error: "Please enter your city or area first to see the top-rated clinics and Google Maps photos.",
            },
            400,
          );
        }
        const areaHint = parsed.data.area.trim();
        const serpCtx = createSerpQuotaContext(request, env);
        activeSerpCtx = serpCtx;
        const result = await fetchNearbyTopClinics(parsed.data.query || "clinic hospital", areaHint, env, serpCtx);
        if (!result.quotaMeta.allowed && !result.cacheHit) {
          recordOnce(429, { reason: result.quotaMeta.reason, monthUsed: result.quotaMeta.monthUsed, burstUsed: result.quotaMeta.burstUsed });
          return jsonResponse(
            {
              error: formatCooldownMessage(
                result.quotaMeta.reason,
                result.quotaMeta.retryAfterSec,
                result.quotaMeta.monthLimit,
                result.quotaMeta.burstLimit,
              ),
              reason: result.quotaMeta.reason,
              retryAfterSec: result.quotaMeta.retryAfterSec,
              serpapiMeta: result.quotaMeta,
            },
            429,
          );
        }
        recordOnce(200, { places: result.places.length, cacheHit: result.cacheHit, monthUsed: result.quotaMeta.monthUsed, burstUsed: result.quotaMeta.burstUsed });
        return jsonResponse({
          ok: true,
          places: result.places,
          locationLabel: result.locationLabel,
          cacheHit: result.cacheHit,
          serpapiMeta: result.quotaMeta,
        });
      }

      if (url.pathname === "/api/visual-guides" && request.method === "POST") {
        const contentLen = Number(request.headers.get("content-length") ?? "0");
        if (contentLen > 2_048) {
          recordOnce(413, { reason: "payload_too_large" });
          return jsonResponse({ error: "Payload too large" }, 413);
        }
        const body = await request.json().catch(() => ({}));
        const parsed = VisualGuidesSchema.safeParse(body);
        if (!parsed.success) {
          recordOnce(400, { reason: "invalid_payload" });
          return jsonResponse({ error: "Invalid visual guide request" }, 400);
        }
        const serpCtx = createSerpQuotaContext(request, env);
        activeSerpCtx = serpCtx;
        const result = await fetchVisualGuides(parsed.data.topic, env, serpCtx);
        if (!result.quotaMeta.allowed && !result.cacheHit) {
          recordOnce(429, { reason: result.quotaMeta.reason, monthUsed: result.quotaMeta.monthUsed, burstUsed: result.quotaMeta.burstUsed });
          return jsonResponse(
            {
              error: formatCooldownMessage(
                result.quotaMeta.reason,
                result.quotaMeta.retryAfterSec,
                result.quotaMeta.monthLimit,
                result.quotaMeta.burstLimit,
              ),
              reason: result.quotaMeta.reason,
              retryAfterSec: result.quotaMeta.retryAfterSec,
              serpapiMeta: result.quotaMeta,
            },
            429,
          );
        }
        recordOnce(200, { images: result.images.length, cacheHit: result.cacheHit, monthUsed: result.quotaMeta.monthUsed, burstUsed: result.quotaMeta.burstUsed });
        return jsonResponse({
          ok: true,
          images: result.images,
          cacheHit: result.cacheHit,
          serpapiMeta: result.quotaMeta,
          attribution: "Educational reference diagrams from public health/wiki sources — NOT a diagnosis.",
        });
      }

      if (url.pathname === "/api/telemetry" && request.method === "POST") {
        const contentLen = Number(request.headers.get("content-length") ?? "0");
        if (contentLen > 2_048) {
          return jsonResponse({ error: "Payload too large" }, 413);
        }
        const body = await request.json();
        const parsed = TelemetryPingSchema.safeParse(body);
        if (!parsed.success || !ALLOWED_SECTIONS.has(parsed.data.section.toUpperCase())) {
          return jsonResponse({ ok: false }, 400);
        }
        ctx.waitUntil(
          logSectionDwell(
            request,
            env,
            parsed.data.section,
            parsed.data.durationMs,
            edgeMeta.countryCode,
            edgeMeta.countryName,
          ),
        );
        return jsonResponse({ ok: true });
      }

      if (url.pathname === "/api/apk-check" && request.method === "GET") {
        const sourceLabel = (url.searchParams.get("source") ?? "landing").slice(0, 48);
        const apkMeta = await resolveApkRelease(env, url.searchParams.get("refresh") === "1");
        const available = apkMeta.available;
        const version = apkMeta.version;
        const sha256 = apkMeta.sha256;

        ctx.waitUntil(
          logLandingEvent(request, env, {
            eventId: `LP-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
            event: "apk_check",
            section: "CTA_FOOTER",
            label: `${sourceLabel}:${available ? "ready" : "coming_soon"}`.slice(0, 64),
            countryCode: edgeMeta.countryCode,
            countryName: edgeMeta.countryName,
          }),
        );

        // NEVER expose the APK download URL here — requires disclaimer agreement + Firebase email verification.
        return new Response(
          JSON.stringify({
            ok: true,
            available,
            requiresVerification: true,
            status: available ? "ready" : "coming_soon",
            securityCheck: "passed",
            version,
            minAndroid: "Android 7.0+ (API 24)",
            sha256: sha256 || null,
            downloadUrl: null,
            message: available
              ? "Release ready. Agree to the educational notice and verify your email to unlock download."
              : "Release check passed — agree to the educational notice and verify your email to be ready when the signed APK goes live.",
            checkedAt: new Date().toISOString(),
            requestId,
          }),
          {
            status: 200,
            headers: {
              ...SECURITY_HEADERS,
              "Cache-Control": "no-store",
            },
          },
        );
      }

      if (url.pathname === "/api/landing-telemetry" && request.method === "POST") {
        const contentLen = Number(request.headers.get("content-length") ?? "0");
        if (contentLen > 2_048) {
          return jsonResponse({ error: "Payload too large" }, 413);
        }
        const body = await request.json();
        const parsed = LandingTelemetrySchema.safeParse(body);
        if (!parsed.success || !ALLOWED_LANDING_EVENTS.has(parsed.data.event.toLowerCase())) {
          return jsonResponse({ ok: false }, 400);
        }
        const eventId = `LP-${crypto.randomUUID().slice(0, 8).toUpperCase()}`;
        ctx.waitUntil(
          logLandingEvent(request, env, {
            eventId,
            event: parsed.data.event,
            section: parsed.data.section,
            label: parsed.data.label,
            durationMs: parsed.data.durationMs,
            referrerHost: parsed.data.referrerHost,
            countryCode: edgeMeta.countryCode,
            countryName: edgeMeta.countryName,
          }),
        );
        return jsonResponse({ ok: true });
      }

      if (url.pathname === "/api/region" && request.method === "GET") {
        const region = edgeMeta;
        logEvent({
          requestId,
          route: "/api/region",
          countryCode: region.countryCode,
          latencyMs: Date.now() - start,
        });
        recordOnce(200, { autoDetected: true }, region.countryCode, region.countryName);
        return jsonResponse({
          ok: true,
          countryCode: region.countryCode,
          countryName: region.countryName,
          emergencyNumber: region.emergencyNumber,
          emergencyLabel: region.emergencyLabel,
          altEmergencyNumber: region.altEmergencyNumber,
          altEmergencyLabel: region.altEmergencyLabel,
          crisisNumber: region.crisisNumber,
          crisisLabel: region.crisisLabel,
        });
      }

      if (url.pathname === "/api/medicine" && request.method === "GET") {
        const rawQ = (url.searchParams.get("q") ?? "").trim();
        if (!rawQ) {
          recordOnce(400, { reason: "missing_q" });
          return jsonResponse({ error: "Missing query parameter q" }, 400);
        }
        const apiCfg = await getApiControlConfig(env);
        const names = rawQ.split(",").map((s) => s.trim()).filter(Boolean).slice(0, 5);
        const waitSec = checkMedicineRateLimit(
          request,
          names.join(",").toLowerCase(),
          apiCfg.medRateLimitPerMin,
          apiCfg.medCooldownSec,
        );
        if (waitSec > 0) {
          recordOnce(429, { reason: "med_rate_limit", retryAfterSec: waitSec });
          return jsonResponse(
            {
              error: `Too many medicine lookups. Please wait ${waitSec}s and try again.`,
              retryAfterSec: waitSec,
              requestId,
            },
            429,
          );
        }
        const serpCtx = createSerpQuotaContext(request, env);
        activeSerpCtx = serpCtx;
        const useStructuredOverview = names.length === 1 && apiCfg.medOverviewEnabled && apiCfg.serpapiEnabled;
        const result = await runMedicineCheck(names, env, serpCtx, useStructuredOverview);
        const usedOverview = result.items.some((i) => i.overviewSource === "structured_overview");
        logEvent({
          requestId,
          route: "/api/medicine",
          count: names.length,
          duplicatesFound: result.duplicates.length,
          overviewSource: usedOverview ? "structured_overview" : "fda_rxnorm_template",
          latencyMs: Date.now() - start,
        });
        recordOnce(200, {
          count: names.length,
          duplicatesFound: result.duplicates.length,
          sourcesAvailable: result.sources.length,
          overviewSource: usedOverview ? "structured_overview" : "fda_rxnorm_template",
          cacheHit: serpCtx.peekMeta()?.cacheHit ?? false,
          serpapiUsedLive: serpCtx.peekMeta()?.usedLive ?? false,
        });
        return jsonResponse({
          ...result,
          serpapiMeta: serpCtx.peekMeta(),
          attribution: usedOverview
            ? "Source: RxNorm (NLM), openFDA public domain drug labels & cited medical references."
            : "Source: RxNorm (NLM) & openFDA public domain drug labels.",
        });
      }

      if (url.pathname === "/api/triage" && request.method === "POST") {
        const contentLen = Number(request.headers.get("content-length") ?? "0");
        if (contentLen > 16_384) {
          recordOnce(413, { reason: "payload_too_large" });
          return jsonResponse({ error: "Payload too large" }, 413);
        }
        const body = await request.json();
        const parsed = TriageRequestSchema.safeParse(body);
        if (!parsed.success) {
          recordOnce(400, { reason: "invalid_payload" });
          return jsonResponse({ error: "Invalid request payload" }, 400);
        }

        const isFollowupSubmission = parsed.data.skipFollowups && Object.keys(parsed.data.followupAnswers).length > 0;
        const retrySecs = isFollowupSubmission ? 0 : checkTriageCooldown(request);
        if (retrySecs > 0) {
          const preGuard = runInputGuard(parsed.data.query);
          const preSafety = evaluateSafetyRules(parsed.data.query, parsed.data.contextFlags);
          if (preGuard.action === "ALLOW" && !preSafety.isImmediateEmergency) {
            recordOnce(429, { reason: "cooldown", retrySecs });
            return jsonResponse(
              {
                error: `Please wait ${retrySecs}s before starting another check.`,
                retryAfterSeconds: retrySecs,
                requestId,
              },
              429,
            );
          }
        }
        const edgeRegion = edgeMeta;
        const serpCtx = createSerpQuotaContext(request, env);
        activeSerpCtx = serpCtx;
        const report = await runTriagePipeline(
          {
            ...parsed.data,
            countryCode: parsed.data.countryCode || edgeRegion.countryCode,
            countryName: parsed.data.countryName || edgeRegion.countryName,
          },
          env,
          requestId,
          serpCtx,
        );
        if (report.mode === "report" && report.tier !== "URGENT" && report.tier !== "URGENT_CRISIS") {
          markTriageCompleted(request);
        }
        logEvent({
          requestId,
          route: "/api/triage",
          mode: report.mode,
          tier: report.tier,
          protocolsCount: Array.isArray((report as { activeProtocols?: unknown[] }).activeProtocols)
            ? (report as { activeProtocols: unknown[] }).activeProtocols.length
            : 0,
          criticStatus: report.audit.criticStatus,
          strippedCitations: report.audit.strippedCitations,
          strippedUrls: report.audit.strippedUrls,
          latencyMs: Date.now() - start,
        });
        recordOnce(
          200,
          {
            mode: report.mode,
            tier: report.tier,
            language: parsed.data.language,
            criticStatus: report.audit.criticStatus,
            sourcesAvailable: report.audit.sourcesAvailable,
            strippedCitations: report.audit.strippedCitations,
            strippedUrls: report.audit.strippedUrls,
          },
          parsed.data.countryCode || edgeRegion.countryCode,
          parsed.data.countryName || edgeRegion.countryName,
        );
        return jsonResponse(report);
      }

      if (url.pathname === "/api/urgent-explain" && request.method === "POST") {
        const contentLen = Number(request.headers.get("content-length") ?? "0");
        if (contentLen > 8_192) {
          recordOnce(413, { reason: "payload_too_large" });
          return jsonResponse({ error: "Payload too large" }, 413);
        }
        const body = await request.json();
        const parsed = UrgentExplainSchema.safeParse(body);
        if (!parsed.success) {
          recordOnce(400, { reason: "invalid_payload" });
          return jsonResponse({ error: "Invalid urgent explain payload" }, 400);
        }
        const edgeRegion = edgeMeta;
        const explanation = await handleUrgentExplain(
          {
            ...parsed.data,
            countryCode: parsed.data.countryCode || edgeRegion.countryCode,
          },
          env,
        );
        logEvent({
          requestId,
          route: "/api/urgent-explain",
          isCrisis: parsed.data.isCrisis,
          category: parsed.data.category,
          latencyMs: Date.now() - start,
        });
        recordOnce(
          200,
          { isCrisis: parsed.data.isCrisis, category: parsed.data.category, language: parsed.data.language },
          parsed.data.countryCode || edgeRegion.countryCode,
        );
        return jsonResponse(explanation);
      }

      if (url.pathname === "/api/quiz-analyze" && request.method === "POST") {
        const contentLen = Number(request.headers.get("content-length") ?? "0");
        if (contentLen > 16_384) {
          recordOnce(413, { reason: "payload_too_large" });
          return jsonResponse({ error: "Payload too large" }, 413);
        }
        const body = await request.json();
        const parsed = QuizAnalyzeRequestSchema.safeParse(body);
        if (!parsed.success) {
          recordOnce(400, { reason: "invalid_payload" });
          return jsonResponse({ error: "Invalid quiz analysis payload" }, 400);
        }
        const edgeRegion = edgeMeta;
        const serpCtx = createSerpQuotaContext(request, env);
        activeSerpCtx = serpCtx;
        const result = await runQuizAnalysis(
          {
            ...parsed.data,
            countryCode: parsed.data.countryCode || edgeRegion.countryCode,
            countryName: parsed.data.countryName || edgeRegion.countryName,
          },
          env,
          requestId,
          serpCtx,
        );
        logEvent({
          requestId,
          route: "/api/quiz-analyze",
          categoryId: parsed.data.categoryId,
          maxSeverity: parsed.data.maxSeverity,
          recommendedTier: result.recommendedTier,
          sourcesAvailable: result.audit.sourcesAvailable,
          strippedCitations: result.audit.strippedCitations,
          criticStatus: result.audit.criticStatus,
          latencyMs: Date.now() - start,
        });
        recordOnce(
          200,
          {
            categoryId: parsed.data.categoryId,
            maxSeverity: parsed.data.maxSeverity,
            tier: result.recommendedTier,
            language: parsed.data.language,
            modelUsed: result.modelUsed,
            sourcesAvailable: result.audit.sourcesAvailable,
            strippedCitations: result.audit.strippedCitations,
            criticStatus: result.audit.criticStatus,
          },
          parsed.data.countryCode || edgeRegion.countryCode,
          parsed.data.countryName || edgeRegion.countryName,
        );
        return jsonResponse(result);
      }

      if (url.pathname === "/api/followup" && request.method === "POST") {
        const contentLen = Number(request.headers.get("content-length") ?? "0");
        if (contentLen > 8_192) {
          recordOnce(413, { reason: "payload_too_large" });
          return jsonResponse({ error: "Payload too large" }, 413);
        }
        const body = await request.json();
        const parsed = FollowupChatSchema.safeParse(body);
        if (!parsed.success) {
          recordOnce(400, { reason: "invalid_payload" });
          return jsonResponse({ error: "Invalid follow-up payload" }, 400);
        }
        const reply = await handleFollowupChat(parsed.data, env);
        logEvent({
          requestId,
          route: "/api/followup",
          refused: reply.refused,
          latencyMs: Date.now() - start,
        });
        recordOnce(200, { refused: reply.refused, language: parsed.data.language });
        return jsonResponse(reply);
      }

      return jsonResponse({ error: "Not found" }, 404);
    } catch (err) {
      await activeSerpCtx?.refundIfNeeded().catch(() => undefined);
      const code = err instanceof Error ? err.message.slice(0, 48) : "UNKNOWN";
      logEvent({ requestId, route: url.pathname, errorCode: code, latencyMs: Date.now() - start });
      recordOnce(502, { errorCode: code });
      return jsonResponse({ error: "Service temporarily unavailable", requestId }, 502);
    }
  },
};
