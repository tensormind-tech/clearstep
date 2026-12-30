import { Env, SerpQuotaMeta, SourceRef } from "../types";
import { SerpQuotaContext } from "./serpapiQuota";

const SERP_ENDPOINT = "https://serpapi.com/search.json";
const SERP_TIMEOUT_MS = 7500;

const TRUSTED_IMAGE_HOSTS = [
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
 * - Reserves 1 user quota unit ONLY on cache MISS (max 1 per request via quotaCtx.consumeOnce()).
 * - Refunds quota if upstream SerpApi fails with timeout/5xx/network error.
 * - NEVER logs SERPAPI_API_KEY or full upstream URL.
 */
async function serpCachedFetch(
  cacheBucket: string,
  params: Record<string, string>,
  ttlSeconds: number,
  env: Env,
  quotaCtx: SerpQuotaContext,
  skipQuotaCheck = false,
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
  const canCache = ttlSeconds > 0 && typeof caches !== "undefined" && "default" in caches;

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
          quotaMeta: await quotaCtx.getStatus(),
          failedUpstream: false,
        };
      } catch {
        // Fall through to live fetch
      }
    }
  }

  let quotaMeta: SerpQuotaMeta;
  if (skipQuotaCheck) {
    quotaMeta = await quotaCtx.getStatus();
  } else {
    quotaMeta = await quotaCtx.consumeOnce();
    if (!quotaMeta.allowed) {
      return { data: null, cacheHit: false, quotaMeta, failedUpstream: false };
    }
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
      if (!skipQuotaCheck) await quotaCtx.refundIfNeeded();
      return { data: null, cacheHit: false, quotaMeta: await quotaCtx.getStatus(), failedUpstream: true };
    }
    const raw = await res.text();
    const parsed = JSON.parse(raw) as Record<string, unknown>;
    if (parsed.error) {
      if (!skipQuotaCheck) await quotaCtx.refundIfNeeded();
      return { data: null, cacheHit: false, quotaMeta: await quotaCtx.getStatus(), failedUpstream: true };
    }

    if (canCache && raw.length < 450_000) {
      const cacheRes = new Response(raw, {
        status: 200,
        headers: { "Cache-Control": `public, max-age=${ttlSeconds}` },
      });
      await caches.default.put(cacheKey, cacheRes).catch(() => undefined);
    }

    return {
      data: parsed,
      cacheHit: false,
      quotaMeta,
      failedUpstream: false,
    };
  } catch {
    if (!skipQuotaCheck) await quotaCtx.refundIfNeeded();
    return { data: null, cacheHit: false, quotaMeta: await quotaCtx.getStatus(), failedUpstream: true };
  }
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
    60 * 60 * 24 * 7,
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
  website: string;
  latitude: number | null;
  longitude: number | null;
  directionsUrl: string;
  thumbnailUrl: string;
  photos: string[];
}

async function fetchPlacePhotos(
  dataId: string,
  env: Env,
  quotaCtx: SerpQuotaContext,
): Promise<string[]> {
  if (!dataId) return [];
  const outcome = await serpCachedFetch(
    "maps-photos",
    {
      engine: "google_maps_photos",
      data_id: dataId,
    },
    60 * 60 * 24 * 7, // 7-day cache for clinic photos
    env,
    quotaCtx,
    true, // Included under the single user city-search quota credit
  );
  if (!outcome.data) return [];
  const rawPhotos = Array.isArray(outcome.data.photos) ? outcome.data.photos : [];
  const urls: string[] = [];
  for (const p of rawPhotos) {
    if (!p || typeof p !== "object") continue;
    const rec = p as { thumbnail?: unknown; image?: unknown };
    const candidate =
      (typeof rec.image === "string" && rec.image.startsWith("https://") ? rec.image : "") ||
      (typeof rec.thumbnail === "string" && rec.thumbnail.startsWith("https://") ? rec.thumbnail : "");
    if (candidate && !urls.includes(candidate)) {
      urls.push(candidate);
    }
    if (urls.length >= 3) break;
  }
  return urls;
}

/**
 * Searches Google Maps API (`engine=google_maps`) for the user's entered city ONLY,
 * ranks strictly by best top-rated clinics/hospitals (rating + review confidence),
 * and enriches the top 3 with real photos from Google Maps Photos API (`engine=google_maps_photos`).
 */
export async function fetchNearbyTopClinics(
  query: string,
  cityArea: string,
  env: Env,
  quotaCtx: SerpQuotaContext,
): Promise<{
  places: NearbyPlaceItem[];
  locationLabel: string;
  cacheHit: boolean;
  quotaMeta: SerpQuotaMeta;
  failedUpstream: boolean;
}> {
  const safeQuery = query.replace(/[^\p{L}\p{N}\s\-']/gu, " ").replace(/\s+/g, " ").trim().slice(0, 60) || "top rated clinic hospital";
  const safeArea = cityArea.replace(/[^\p{L}\p{N}\s,\-']/gu, " ").replace(/\s+/g, " ").trim().slice(0, 64);

  if (safeArea.length < 2) {
    return {
      places: [],
      locationLabel: "",
      cacheHit: false,
      quotaMeta: await quotaCtx.getStatus(),
      failedUpstream: false,
    };
  }

  const outcome = await serpCachedFetch(
    "nearby-top-clinics",
    {
      engine: "google_maps",
      q: `best ${safeQuery} in ${safeArea}`,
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
      locationLabel: safeArea,
      cacheHit: outcome.cacheHit,
      quotaMeta: outcome.quotaMeta,
      failedUpstream: outcome.failedUpstream,
    };
  }

  const localResults = Array.isArray(outcome.data.local_results) ? outcome.data.local_results : [];
  type Candidate = NearbyPlaceItem & { dataId: string; score: number };
  const candidates: Candidate[] = [];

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
      website?: unknown;
      thumbnail?: unknown;
      data_id?: unknown;
      gps_coordinates?: { latitude?: number; longitude?: number };
    };
    const name = typeof rec.title === "string" ? rec.title.trim().slice(0, 100) : "";
    if (!name) continue;
    const address = typeof rec.address === "string" ? rec.address.trim().slice(0, 160) : "";
    const lat = typeof rec.gps_coordinates?.latitude === "number" ? rec.gps_coordinates.latitude : null;
    const lng = typeof rec.gps_coordinates?.longitude === "number" ? rec.gps_coordinates.longitude : null;
    const rating = typeof rec.rating === "number" ? rec.rating : null;
    const reviews = typeof rec.reviews === "number" ? rec.reviews : null;
    const website = typeof rec.website === "string" && rec.website.startsWith("https://") ? rec.website : "";
    const thumb = typeof rec.thumbnail === "string" && rec.thumbnail.startsWith("https://") ? rec.thumbnail : "";
    const dataId = typeof rec.data_id === "string" ? rec.data_id.trim() : "";

    const mapsQuery =
      lat !== null && lng !== null
        ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${lat},${lng}`)}`
        : `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${name} ${address}`)}`;

    // Favor high rating with real review volume (prevents 5.0★ with 1 review beating 4.8★ with 800 reviews)
    const r = rating ?? 0;
    const rev = reviews ?? 0;
    const score = r * 10 + Math.min(400, rev) / 80;

    candidates.push({
      name,
      type: typeof rec.type === "string" ? rec.type.trim().slice(0, 60) : "Clinic",
      address,
      rating,
      reviews,
      openState: typeof rec.open_state === "string" ? rec.open_state.trim().slice(0, 48) : "",
      phone: typeof rec.phone === "string" ? rec.phone.trim().slice(0, 32) : "",
      website,
      latitude: lat,
      longitude: lng,
      directionsUrl: mapsQuery,
      thumbnailUrl: thumb,
      photos: thumb ? [thumb] : [],
      dataId,
      score,
    });
  }

  // Strictly keep BEST top-rated clinics only (prefer >= 4.0★, top 3 max)
  const highRated = candidates.filter((c) => (c.rating ?? 0) >= 4.0);
  const ranked = (highRated.length > 0 ? highRated : candidates)
    .sort((a, b) => b.score - a.score)
    .slice(0, 3);

  // Enrich top 3 clinics with real photos from Google Maps Photos API in parallel
  const enriched = await Promise.all(
    ranked.map(async (c) => {
      const apiPhotos = c.dataId
        ? await fetchPlacePhotos(c.dataId, env, quotaCtx).catch(() => [])
        : [];
      const mergedPhotos = Array.from(
        new Set([...apiPhotos, ...(c.thumbnailUrl ? [c.thumbnailUrl] : [])]),
      ).slice(0, 3);
      return {
        name: c.name,
        type: c.type,
        address: c.address,
        rating: c.rating,
        reviews: c.reviews,
        openState: c.openState,
        phone: c.phone,
        website: c.website,
        latitude: c.latitude,
        longitude: c.longitude,
        directionsUrl: c.directionsUrl,
        thumbnailUrl: mergedPhotos[0] ?? "",
        photos: mergedPhotos,
      };
    }),
  );

  return {
    places: enriched,
    locationLabel: safeArea,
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

  const siteFilter = "(site:who.int OR site:cdc.gov OR site:nhs.uk OR site:medlineplus.gov OR site:mayoclinic.org OR site:dermnetnz.org OR site:clevelandclinic.org)";
  const outcome = await serpCachedFetch(
    "visual-guides",
    {
      engine: "google_images",
      q: `${cleanTopic} medical diagram illustration ${siteFilter}`,
      safe: "active",
      ijn: "0",
    },
    60 * 60 * 24,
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
