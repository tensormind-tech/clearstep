import { Env, SerpQuotaMeta, SourceRef } from "../types";
import { SerpQuotaContext } from "./serpapiQuota";

const SERP_ENDPOINT = "https://serpapi.com/search.json";
const SERP_TIMEOUT_MS = 6500;

const TRUSTED_WEB_HOSTS = [
  "who.int",
  "cdc.gov",
  "nhs.uk",
  "mayoclinic.org",
  "medlineplus.gov",
  "nih.gov",
  "clevelandclinic.org",
  "hopkinsmedicine.org",
];

const TRUSTED_IMAGE_HOSTS = [
  "wikimedia.org",
  "who.int",
  "cdc.gov",
  "nhs.uk",
  "medlineplus.gov",
  "mayoclinic.org",
  "dermnetnz.org",
  "clevelandclinic.org",
  "hopkinsmedicine.org",
  "nih.gov",
];

const WEB_SITE_QUERY =
  "(site:who.int OR site:cdc.gov OR site:nhs.uk OR site:mayoclinic.org OR site:medlineplus.gov OR site:nih.gov)";

const IMG_SITE_QUERY =
  "(site:wikimedia.org OR site:who.int OR site:cdc.gov OR site:nhs.uk OR site:medlineplus.gov OR site:mayoclinic.org OR site:dermnetnz.org OR site:clevelandclinic.org)";

function hostMatchesAllowlist(rawUrl: string, allowlist: string[]): string | null {
  try {
    const u = new URL(rawUrl);
    if (u.protocol !== "https:") return null;
    const host = u.hostname.toLowerCase();
    for (const domain of allowlist) {
      if (host === domain || host.endsWith(`.${domain}`)) return host;
    }
    return null;
  } catch {
    return null;
  }
}

function orgLabelFromHost(host: string): string {
  if (host.includes("who.int")) return "WHO";
  if (host.includes("cdc.gov")) return "CDC";
  if (host.includes("nhs.uk")) return "NHS";
  if (host.includes("mayoclinic.org")) return "Mayo Clinic";
  if (host.includes("medlineplus.gov")) return "MedlinePlus (NLM)";
  if (host.includes("nih.gov")) return "NIH";
  if (host.includes("clevelandclinic.org")) return "Cleveland Clinic";
  if (host.includes("hopkinsmedicine.org")) return "Johns Hopkins";
  if (host.includes("dermnetnz.org")) return "DermNet";
  if (host.includes("wikimedia.org")) return "Wikimedia Commons";
  return host;
}

interface SerpFetchOutcome {
  data: Record<string, unknown> | null;
  cacheHit: boolean;
  quotaMeta: SerpQuotaMeta;
  failedUpstream: boolean;
}

/**
 * Key-free Cloudflare Edge cached wrapper around SerpApi.
 * - Checks edge cache FIRST (0 credits, 0 user quota burned on cache HIT).
 * - Reserves 1 user quota unit ONLY on cache MISS.
 * - Refunds quota if upstream SerpApi fails with timeout/5xx/network error.
 * - NEVER logs SERPAPI_API_KEY or full upstream URL.
 */
async function serpCachedFetch(
  cacheBucket: string,
  params: Record<string, string>,
  ttlSeconds: number,
  env: Env,
  quotaCtx: SerpQuotaContext,
): Promise<SerpFetchOutcome> {
  const apiKey = (env.SERPAPI_API_KEY ?? "").trim();
  if (!apiKey) {
    const status = await quotaCtx.getStatus();
    return { data: null, cacheHit: false, quotaMeta: status, failedUpstream: false };
  }

  const normalizedParams = new URLSearchParams();
  for (const k of Object.keys(params).sort()) {
    normalizedParams.set(k, params[k]);
  }
  const cacheUrl = `https://serpapi-cache.clearstep.internal/${cacheBucket}?${normalizedParams.toString()}`;
  const cacheKey = new Request(cacheUrl, { method: "GET" });
  const canCache = typeof caches !== "undefined" && "default" in caches;

  if (canCache) {
    const hit = await caches.default.match(cacheKey).catch(() => undefined);
    if (hit) {
      try {
        const text = await hit.text();
        const data = JSON.parse(text) as Record<string, unknown>;
        await quotaCtx.recordCacheHit();
        return {
          data,
          cacheHit: true,
          quotaMeta: (await quotaCtx.getStatus()),
          failedUpstream: false,
        };
      } catch {
        // Fall through to live fetch
      }
    }
  }

  const quota = await quotaCtx.consumeOnce();
  if (!quota.allowed) {
    return { data: null, cacheHit: false, quotaMeta: quota, failedUpstream: false };
  }

  const reqParams = new URLSearchParams(normalizedParams);
  reqParams.set("api_key", apiKey);

  try {
    const res = await fetch(`${SERP_ENDPOINT}?${reqParams.toString()}`, {
      method: "GET",
      signal: AbortSignal.timeout(SERP_TIMEOUT_MS),
      headers: { Accept: "application/json" },
    });
    if (!res.ok) {
      await quotaCtx.refundIfNeeded();
      return { data: null, cacheHit: false, quotaMeta: await quotaCtx.getStatus(), failedUpstream: true };
    }
    const raw = await res.text();
    const parsed = JSON.parse(raw) as Record<string, unknown>;
    if (parsed.error) {
      await quotaCtx.refundIfNeeded();
      return { data: null, cacheHit: false, quotaMeta: await quotaCtx.getStatus(), failedUpstream: true };
    }

    if (canCache && raw.length < 400_000) {
      const cacheRes = new Response(raw, {
        status: 200,
        headers: { "Cache-Control": `public, max-age=${ttlSeconds}` },
      });
      await caches.default.put(cacheKey, cacheRes).catch(() => undefined);
    }

    return {
      data: parsed,
      cacheHit: false,
      quotaMeta: quota,
      failedUpstream: false,
    };
  } catch {
    await quotaCtx.refundIfNeeded();
    return { data: null, cacheHit: false, quotaMeta: await quotaCtx.getStatus(), failedUpstream: true };
  }
}

export async function fetchTrustedMedicalWeb(
  query: string,
  lang: string,
  env: Env,
  quotaCtx: SerpQuotaContext,
): Promise<Array<Omit<SourceRef, "id">>> {
  const cleanQ = query.replace(/[^\p{L}\p{N}\s\-']/gu, " ").replace(/\s+/g, " ").trim().slice(0, 72);
  if (!cleanQ) return [];
  const hl = (lang || "en").slice(0, 2).toLowerCase();
  const outcome = await serpCachedFetch(
    "medical-web",
    {
      engine: "google",
      q: `${cleanQ} ${WEB_SITE_QUERY}`,
      hl: ["en", "es", "fr", "hi", "ar", "sw"].includes(hl) ? hl : "en",
      num: "5",
      safe: "active",
    },
    60 * 60 * 24, // 24h edge cache
    env,
    quotaCtx,
  );

  if (!outcome.data) return [];
  const organic = Array.isArray(outcome.data.organic_results) ? outcome.data.organic_results : [];
  const results: Array<Omit<SourceRef, "id">> = [];
  for (const item of organic) {
    if (!item || typeof item !== "object") continue;
    const rec = item as { title?: unknown; link?: unknown; snippet?: unknown };
    const link = typeof rec.link === "string" ? rec.link : "";
    const host = hostMatchesAllowlist(link, TRUSTED_WEB_HOSTS);
    const title = typeof rec.title === "string" ? rec.title.trim().slice(0, 140) : "";
    const snippet = typeof rec.snippet === "string" ? rec.snippet.trim().slice(0, 380) : "";
    if (!host || !title || !snippet) continue;
    results.push({
      organization: `${orgLabelFromHost(host)} (Web)`,
      title,
      excerpt: snippet,
      url: link,
      status: outcome.cacheHit ? "CACHED" : "200 OK",
      isOffline: false,
    });
    if (results.length >= 2) break;
  }
  return results;
}

const KNOWN_GENERIC_SALTS = [
  "paracetamol", "acetaminophen", "ibuprofen", "aspirin", "diclofenac",
  "aceclofenac", "naproxen", "mefenamic acid", "omeprazole", "pantoprazole",
  "rabeprazole", "esomeprazole", "domperidone", "famotidine", "ranitidine",
  "cetirizine", "levocetirizine", "fexofenadine", "loratadine", "montelukast",
  "chlorpheniramine", "phenylephrine", "dextromethorphan", "amoxicillin",
  "clavulanate", "azithromycin", "cefixime", "ciprofloxacin", "metronidazole",
  "ondansetron", "loperamide", "metformin", "glimepiride", "amlodipine",
  "losartan", "telmisartan", "atorvastatin", "rosuvastatin", "salbutamol",
];

/** Resolves regional/brand medicine names (e.g. "Dolo 650", "Pan-D") to active generic salt(s). */
export async function resolveBrandToGeneric(
  brandName: string,
  env: Env,
  quotaCtx: SerpQuotaContext,
): Promise<string | null> {
  const cleanBrand = brandName.replace(/[^\p{L}\p{N}\s\-+]/gu, " ").replace(/\s+/g, " ").trim().slice(0, 48);
  if (cleanBrand.length < 2) return null;

  const outcome = await serpCachedFetch(
    "brand-generic",
    {
      engine: "google",
      q: `${cleanBrand} active ingredient generic composition`,
      num: "4",
      safe: "active",
    },
    60 * 60 * 24 * 7, // 7-day edge cache — compositions rarely change
    env,
    quotaCtx,
  );
  if (!outcome.data) return null;

  const snippets: string[] = [];
  const ab = outcome.data.answer_box as { snippet?: unknown; answer?: unknown } | undefined;
  if (typeof ab?.answer === "string") snippets.push(ab.answer);
  if (typeof ab?.snippet === "string") snippets.push(ab.snippet);
  const organic = Array.isArray(outcome.data.organic_results) ? outcome.data.organic_results : [];
  for (const item of organic.slice(0, 4)) {
    const rec = item as { title?: unknown; snippet?: unknown };
    if (typeof rec.title === "string") snippets.push(rec.title);
    if (typeof rec.snippet === "string") snippets.push(rec.snippet);
  }
  const haystack = snippets.join(" ").toLowerCase();
  const matched = KNOWN_GENERIC_SALTS.filter((salt) =>
    new RegExp(`\\b${salt.replace(/\s+/g, "\\s+")}\\b`, "i").test(haystack),
  );
  if (matched.length === 0) return null;
  // Normalize paracetamol -> acetaminophen so US RxNorm / openFDA resolves consistently
  const unique = Array.from(new Set(matched.map((m) => (m === "paracetamol" ? "acetaminophen" : m))));
  return unique[0];
}

export interface NearbyPlaceItem {
  name: string;
  type: string;
  address: string;
  rating: number | null;
  reviews: number | null;
  openState: string;
  phone: string;
  directionsUrl: string;
}

export async function fetchNearbyCare(
  query: string,
  areaHint: string,
  env: Env,
  quotaCtx: SerpQuotaContext,
): Promise<{
  places: NearbyPlaceItem[];
  locationLabel: string;
  cacheHit: boolean;
  quotaMeta: SerpQuotaMeta;
  failedUpstream: boolean;
}> {
  const safeQuery = query.replace(/[^\p{L}\p{N}\s\-']/gu, " ").replace(/\s+/g, " ").trim().slice(0, 60) || "clinic pharmacy";
  const safeArea = areaHint.replace(/[^\p{L}\p{N}\s,\-']/gu, " ").replace(/\s+/g, " ").trim().slice(0, 64);
  const fullQ = safeArea ? `${safeQuery} near ${safeArea}` : safeQuery;

  const outcome = await serpCachedFetch(
    "nearby-care",
    {
      engine: "google_maps",
      q: fullQ,
      type: "search",
      hl: "en",
    },
    60 * 60 * 6, // 6h edge cache
    env,
    quotaCtx,
  );

  if (!outcome.data) {
    return {
      places: [],
      locationLabel: safeArea || "Your area",
      cacheHit: outcome.cacheHit,
      quotaMeta: outcome.quotaMeta,
      failedUpstream: outcome.failedUpstream,
    };
  }

  const localResults = Array.isArray(outcome.data.local_results) ? outcome.data.local_results : [];
  const places: NearbyPlaceItem[] = [];
  for (const item of localResults) {
    if (!item || typeof item !== "object") continue;
    const rec = item as {
      title?: unknown;
      type?: unknown;
      address?: unknown;
      rating?: unknown;
      reviews?: unknown;
      open_state?: unknown;
      phone?: unknown;
      gps_coordinates?: { latitude?: number; longitude?: number };
      place_id?: unknown;
    };
    const name = typeof rec.title === "string" ? rec.title.trim().slice(0, 100) : "";
    if (!name) continue;
    const address = typeof rec.address === "string" ? rec.address.trim().slice(0, 160) : "";
    const lat = rec.gps_coordinates?.latitude;
    const lng = rec.gps_coordinates?.longitude;
    const mapsQuery =
      typeof lat === "number" && typeof lng === "number"
        ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${lat},${lng}`)}`
        : `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${name} ${address}`)}`;

    places.push({
      name,
      type: typeof rec.type === "string" ? rec.type.trim().slice(0, 60) : "Health care",
      address,
      rating: typeof rec.rating === "number" ? rec.rating : null,
      reviews: typeof rec.reviews === "number" ? rec.reviews : null,
      openState: typeof rec.open_state === "string" ? rec.open_state.trim().slice(0, 48) : "",
      phone: typeof rec.phone === "string" ? rec.phone.trim().slice(0, 32) : "",
      directionsUrl: mapsQuery,
    });
    if (places.length >= 6) break;
  }

  return {
    places,
    locationLabel: safeArea || "Nearby",
    cacheHit: outcome.cacheHit,
    quotaMeta: outcome.quotaMeta,
    failedUpstream: false,
  };
}

export interface VisualGuideItem {
  title: string;
  thumbnailUrl: string;
  sourceHost: string;
  sourceUrl: string;
}

export async function fetchVisualGuides(
  topic: string,
  env: Env,
  quotaCtx: SerpQuotaContext,
): Promise<{
  images: VisualGuideItem[];
  cacheHit: boolean;
  quotaMeta: SerpQuotaMeta;
  failedUpstream: boolean;
}> {
  const cleanTopic = topic.replace(/[^\p{L}\p{N}\s\-']/gu, " ").replace(/\s+/g, " ").trim().slice(0, 64);
  if (!cleanTopic) {
    return {
      images: [],
      cacheHit: false,
      quotaMeta: await quotaCtx.getStatus(),
      failedUpstream: false,
    };
  }

  const outcome = await serpCachedFetch(
    "visual-guides",
    {
      engine: "google_images",
      q: `${cleanTopic} medical diagram illustration ${IMG_SITE_QUERY}`,
      safe: "active",
      ijn: "0",
    },
    60 * 60 * 24, // 24h edge cache
    env,
    quotaCtx,
  );

  if (!outcome.data) {
    return {
      images: [],
      cacheHit: outcome.cacheHit,
      quotaMeta: outcome.quotaMeta,
      failedUpstream: outcome.failedUpstream,
    };
  }

  const rawImages = Array.isArray(outcome.data.images_results) ? outcome.data.images_results : [];
  const images: VisualGuideItem[] = [];
  const seenThumbs = new Set<string>();
  for (const item of rawImages) {
    if (!item || typeof item !== "object") continue;
    const rec = item as { title?: unknown; link?: unknown; thumbnail?: unknown };
    const sourceUrl = typeof rec.link === "string" ? rec.link : "";
    const thumb = typeof rec.thumbnail === "string" ? rec.thumbnail : "";
    const host = hostMatchesAllowlist(sourceUrl, TRUSTED_IMAGE_HOSTS);
    if (!host || !thumb.startsWith("https://") || seenThumbs.has(thumb)) continue;
    seenThumbs.add(thumb);
    images.push({
      title: typeof rec.title === "string" ? rec.title.trim().slice(0, 96) : cleanTopic,
      thumbnailUrl: thumb,
      sourceHost: orgLabelFromHost(host),
      sourceUrl,
    });
    if (images.length >= 4) break;
  }

  return {
    images,
    cacheHit: outcome.cacheHit,
    quotaMeta: outcome.quotaMeta,
    failedUpstream: false,
  };
}
