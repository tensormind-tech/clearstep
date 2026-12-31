import { Env, OverviewSource, SerpQuotaMeta, SourceRef } from "../types";
import { getApiControlConfig, resolveSerpApiKey } from "../telemetry/apiConfig";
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
  const apiCfg = await getApiControlConfig(env);
  const apiKey = resolveSerpApiKey(env, apiCfg);
  if (!apiKey) {
    const status = await quotaCtx.getStatus();
    return { data: null, cacheHit: false, quotaMeta: { ...status, configured: false, allowed: false }, failedUpstream: false };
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

// =====================================================================
// MEDICINE GOOGLE SEARCH OVERVIEW (SerpApi JSON -> Clean Structured Fields)
// =====================================================================

const CREDIBLE_MED_HOSTS = [
  "medlineplus.gov",
  "mayoclinic.org",
  "nhs.uk",
  "nih.gov",
  "fda.gov",
  "cdc.gov",
  "who.int",
  "clevelandclinic.org",
  "hopkinsmedicine.org",
  "bnf.nice.org.uk",
  "drugs.com",
  "webmd.com",
  "healthline.com",
  "rxlist.com",
  "medscape.com",
  "goodrx.com",
];

function medOrgLabelFromHost(host: string): string {
  if (host.includes("drugs.com")) return "Drugs.com";
  if (host.includes("webmd.com")) return "WebMD";
  if (host.includes("healthline.com")) return "Healthline";
  if (host.includes("rxlist.com")) return "RxList";
  if (host.includes("medscape.com")) return "Medscape";
  if (host.includes("goodrx.com")) return "GoodRx";
  if (host.includes("fda.gov")) return "FDA";
  if (host.includes("bnf.nice.org.uk")) return "NICE BNF";
  return orgLabelFromHost(host);
}

export interface MedicineGoogleOverview {
  overviewSummary: string;
  overviewClass: string;
  whatForChips: string[];
  howItWorks: string;
  effectStarts: string | null;
  commonSideEffects: string[];
  keyWarnings: string[];
  stopWarnings: string[];
  overviewSources: OverviewSource[];
  resolvedGeneric: string | null;
}

type OverviewSection = "intro" | "uses" | "how" | "onset" | "side_effects" | "stop" | "warnings" | "other";

const META_NOISE_RE =
  /\b(?:informational purposes only|for medical advice,?\s*consult|not a substitute for professional|ai responses may include mistakes|learn more|show more|read more|see full|view sources)\b/i;

const MEDICINE_SIGNAL_RE =
  /\b(?:medication|medicine|drug|tablet|capsule|syrup|pain reliever|nsaid|analgesic|antibiotic|antihistamine|antacid|anti-inflammatory|fever|side effects?|active ingredient|dosage|prescription|over-the-counter|otc|treats?|used to treat|blocks?)\b/i;

function cleanOverviewText(raw: string): string {
  return raw
    .replace(/<[^>]+>/g, " ")
    .replace(/\*\*([^*]+)\*\*/g, "$1")
    .replace(/\*([^*]+)\*/g, "$1")
    .replace(/`+/g, "")
    .replace(/\[\d+(?:\s*,\s*\d+)*\]/g, "")
    .replace(/^[•\-–—*]+\s*/, "")
    .replace(/\s+/g, " ")
    .trim();
}

function classifyHeading(text: string): OverviewSection | null {
  const t = text.toLowerCase().trim();
  if (!t || t.length > 90) return null;
  if (/\b(?:when to stop|seek immediate|emergency|serious side effects?|severe side effects?|call a doctor|stop taking|stop use|red flags?)\b/.test(t)) return "stop";
  if (/\b(?:common side effects?|side effects?|adverse effects?)\b/.test(t)) return "side_effects";
  if (/\b(?:warning|precaution|who should avoid|do not use|interactions?|safety|contraindication|avoid)\b/.test(t)) return "warnings";
  if (/\b(?:how fast|how long|onset|when it works|starts? working|duration)\b/.test(t)) return "onset";
  if (/\b(?:how it works|mechanism|action|what it does)\b/.test(t)) return "how";
  if (/\b(?:uses?|used for|what it is for|indications?|treats?|benefits?|common uses?)\b/.test(t)) return "uses";
  if (/\b(?:overview|about|what is)\b/.test(t)) return "intro";
  return null;
}

function trimSentence(text: string, maxLen: number): string {
  const clean = cleanOverviewText(text).replace(/^[:;,\s]+/, "");
  if (clean.length <= maxLen) return clean;
  const slice = clean.slice(0, maxLen);
  // Always prefer ending cleanly on a complete sentence period so text never breaks mid-phrase
  const period = slice.lastIndexOf(". ");
  if (period >= maxLen * 0.42) return slice.slice(0, period + 1).trim();
  const semi = slice.lastIndexOf("; ");
  if (semi >= maxLen * 0.52) return slice.slice(0, semi).trim() + ".";
  const space = slice.lastIndexOf(" ");
  return (space > 24 ? slice.slice(0, space) : slice).replace(/[,;:\s]+$/, "") + "…";
}

function simplifyWarningLine(raw: string, maxLen = 190): string {
  // Drop dense clinical parenthetical terms like "(enteroliths)" or "(anaphylaxis)" while keeping plain wording
  const plain = cleanOverviewText(raw).replace(/\s*\([a-zA-Z\-]{8,24}\)/g, "");
  return trimSentence(plain, maxLen);
}

function shortenChip(raw: string): string {
  const head = cleanOverviewText(raw)
    .split(/[:–—()]/)[0]
    .replace(/\b(?:such as|including|e\.g\.|and more|etc\.?)\b.*$/i, "")
    .replace(/^(?:reliev(?:es?|ing)|reduc(?:es?|ing)|treat(?:s|ing)|helps?\s+(?:with|treat|relieve))\s+/i, "")
    .replace(/[.;,()]+$/, "")
    .trim();
  if (head.length < 3 || head.length > 42) return "";
  return head.charAt(0).toUpperCase() + head.slice(1);
}

/** Reject instructional sentences, warnings, or category labels masquerading as side-effect chips. */
function isCleanSideEffectChip(chip: string): boolean {
  if (chip.length < 3 || chip.length > 34) return false;
  if (META_NOISE_RE.test(chip)) return false;
  if (/\b(?:taking|take\s+with|food|water|milk|alcohol|smoking|pregnancy|pregnant|breastfeeding|liver\s+disease|kidney|doctor|pharmacist|usually|mild|common|serious|rare|severe|may\s+include|include|side\s+effect|if\s+you|seek|call|avoid|stop|more\s+likely|less\s+likely|these|this|some|most|your|organ|medical|conditions?|duplicate|dosing|overdose|interactions?|questions?|age|status|allergy|allergies|medications?|drugs?|warfarin|seizure|blood\s+thinners?|other\s+meds?|acetylcholine|histamine|serotonin|norepinephrine|dopamine|anticholinergic|receptors?|enzymes?|prostaglandin|pathway|mechanism)\b/i.test(chip)) {
    return false;
  }
  return chip.split(/\s+/).length <= 4;
}

const ORPHAN_CHIP_WORDS = new Set([
  "chronic", "acute", "mild", "moderate", "severe", "other", "general",
  "short", "long", "various", "certain", "common", "relief", "issues",
]);

function isDuplicateChip(existing: string[], candidate: string): boolean {
  const cLow = candidate.toLowerCase();
  const cTokens = cLow.split(/\s+/).filter((w) => w.length >= 4);
  return existing.some((e) => {
    const eLow = e.toLowerCase();
    if (eLow === cLow) return true;
    if (cLow.length >= 6 && (eLow.includes(cLow) || cLow.includes(eLow))) return true;
    const eTokens = eLow.split(/\s+/).filter((w) => w.length >= 4);
    return cTokens.some((ct) => {
      const stem = ct.slice(0, 6);
      return stem.length >= 5 && eTokens.some((et) => et.startsWith(stem));
    });
  });
}

function pushUniqueChip(target: string[], candidate: string, limit: number) {
  if (!candidate || target.length >= limit) return;
  if (ORPHAN_CHIP_WORDS.has(candidate.toLowerCase())) return;
  if (isDuplicateChip(target, candidate)) return;
  target.push(candidate);
}

/** Reject pure section headings like "Serious side effects (seek immediate medical care)". */
function isPureHeadingLine(text: string): boolean {
  const t = cleanOverviewText(text);
  if (t.length < 18) return true;
  if (t.length <= 68 && /\b(?:serious side effects?|severe side effects?|common side effects?|when to stop|seek immediate medical|warnings?|precautions?|how it works|what it is used for)\b/i.test(t) && !/[.]/.test(t)) {
    return true;
  }
  return false;
}

function pushUnique(target: string[], candidate: string, limit: number) {
  if (!candidate || target.length >= limit) return;
  const norm = candidate.toLowerCase();
  if (target.some((t) => t.toLowerCase() === norm || (norm.length > 10 && t.toLowerCase().includes(norm)))) return;
  target.push(candidate);
}

function extractChipsFromSentence(raw: string): string[] {
  const clean = cleanOverviewText(raw);
  const m = clean.match(/\b(?:used\s+(?:to\s+treat|for)|treats?|relieves?|reduces?|helps?\s+(?:with|relieve))\s+([^.]+)/i);
  const body = m ? m[1] : clean;
  return body
    .split(/,|;|\bor\b|\band\b/gi)
    .map((part) => shortenChip(part))
    .filter((c) => c.length >= 3 && c.length <= 30 && !META_NOISE_RE.test(c));
}

function extractOnset(raw: string): string | null {
  const clean = cleanOverviewText(raw);
  const m = clean.match(
    /\b(?:starts?\s+(?:to\s+work|working)|begins?\s+(?:to\s+work|working)|takes?\s+effect|works?\s+within|onset[^.]*?)\b[^.]{0,58}/i,
  );
  if (m) {
    let val = m[0].trim().replace(/[.;,]+$/, "");
    if (val.length >= 10 && val.length <= 72 && /\d|min|hour|hr|day|week/i.test(val)) {
      if (/^work\s+within\b/i.test(val)) {
        val = val.replace(/^work\s+within\b/i, "Starts working within");
      }
      return val.charAt(0).toUpperCase() + val.slice(1);
    }
  }
  const timeMatch = clean.match(
    /\b(?:within\s+|about\s+|usually\s+)?\d+\s*(?:to|–|-)?\s*\d*\s*(?:min(?:ute)?s?|hrs?|hours?|days?)\b(?:[^.]{0,28}(?:lasts?|duration|relief)[^.]{0,24})?/i,
  );
  if (timeMatch && /\b(?:work|effect|onset|relief|last|start|begin)\b/i.test(clean)) {
    const val = timeMatch[0].trim().replace(/[.;,]+$/, "");
    return val.charAt(0).toUpperCase() + val.slice(1);
  }
  return null;
}

function extractGenericSaltFromText(text: string): string | null {
  const low = text.toLowerCase();
  const matched = KNOWN_GENERIC_SALTS.filter((salt) =>
    new RegExp(`\\b${salt.replace(/\s+/g, "\\s+")}\\b`, "i").test(low),
  );
  if (matched.length === 0) return null;
  const first = matched[0];
  return first === "paracetamol" ? "acetaminophen" : first;
}

function extractDrugClassFromText(text: string): string {
  const clean = cleanOverviewText(text);
  const m = clean.match(
    /\b(?:is\s+(?:an?|the)\s+)([^.,;()]{4,52}?\b(?:nsaid|analgesic|pain reliever|antihistamine|antibiotic|antacid|proton pump inhibitor|ppi|beta blocker|ace inhibitor|statin|steroid|corticosteroid|bronchodilator|decongestant|antipyretic|anti-inflammatory|antidiarrheal|antiemetic|laxative|antidepressant|antidiabetic|medicine|medication)(?:\s*\([^)]{2,18}\))?)/i,
  );
  if (!m?.[1]) return "";
  const val = m[1].trim();
  if (val.length < 4 || val.length > 56) return "";
  return val.charAt(0).toUpperCase() + val.slice(1);
}

interface RawAiBlock {
  type?: unknown;
  snippet?: unknown;
  title?: unknown;
  list?: unknown;
  text_blocks?: unknown;
}

interface RawAiRef {
  title?: unknown;
  link?: unknown;
  url?: unknown;
  source?: unknown;
}

function parseOverviewSources(refs: unknown[], fallbackOrganic: unknown[]): OverviewSource[] {
  const out: OverviewSource[] = [];
  const seen = new Set<string>();

  const tryAdd = (raw: RawAiRef) => {
    if (out.length >= 3) return;
    const url = (typeof raw.link === "string" ? raw.link : typeof raw.url === "string" ? raw.url : "").trim();
    const host = hostMatchesAllowlist(url, CREDIBLE_MED_HOSTS);
    if (!host || seen.has(host)) return;
    seen.add(host);
    const title = typeof raw.title === "string" && raw.title.trim()
      ? cleanOverviewText(raw.title).slice(0, 80)
      : medOrgLabelFromHost(host);
    out.push({ title, url, host: medOrgLabelFromHost(host) });
  };

  for (const r of refs) {
    if (r && typeof r === "object") tryAdd(r as RawAiRef);
  }
  if (out.length < 3) {
    for (const r of fallbackOrganic) {
      if (r && typeof r === "object") tryAdd(r as RawAiRef);
    }
  }
  return out;
}

/**
 * Fetches Google Search AI Overview JSON via SerpApi (`engine=google`, plus single
 * `engine=google_ai_overview` follow-up when `page_token` is returned) and extracts
 * ONLY clean structured medicine fields — NEVER raw AI blobs or raw JSON.
 * Edge-cached for 24h so repeat lookups burn 0 SerpApi credits.
 */
export async function fetchMedicineGoogleOverview(
  drugName: string,
  env: Env,
  quotaCtx: SerpQuotaContext,
): Promise<{
  overview: MedicineGoogleOverview | null;
  cacheHit: boolean;
  quotaMeta: SerpQuotaMeta;
  failedUpstream: boolean;
}> {
  const cleanName = drugName
    .replace(/[^\p{L}\p{N}\s\-+/]/gu, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, 48);

  if (cleanName.length < 3 || !/[a-zA-Z]{3,}/.test(cleanName)) {
    return {
      overview: null,
      cacheHit: false,
      quotaMeta: await quotaCtx.getStatus(),
      failedUpstream: false,
    };
  }

  const outcome = await serpCachedFetch(
    "med-overview",
    {
      engine: "google",
      q: `${cleanName} medicine uses how it works side effects warnings`,
      hl: "en",
      safe: "active",
    },
    60 * 60 * 24, // 24h edge cache
    env,
    quotaCtx,
  );

  if (!outcome.data) {
    return {
      overview: null,
      cacheHit: outcome.cacheHit,
      quotaMeta: outcome.quotaMeta,
      failedUpstream: outcome.failedUpstream,
    };
  }

  let aiObj = (outcome.data.ai_overview && typeof outcome.data.ai_overview === "object"
    ? outcome.data.ai_overview
    : null) as {
      text_blocks?: unknown;
      page_token?: unknown;
      references?: unknown;
    } | null;

  let textBlocks = Array.isArray(aiObj?.text_blocks) ? (aiObj!.text_blocks as RawAiBlock[]) : [];
  let references = Array.isArray(aiObj?.references) ? aiObj!.references : [];

  // Follow page_token once without double-charging user quota (still 1 user credit per lookup).
  if (textBlocks.length === 0 && typeof aiObj?.page_token === "string" && aiObj.page_token.trim()) {
    const tokenRes = await serpCachedFetch(
      "med-overview-token",
      {
        engine: "google_ai_overview",
        page_token: aiObj.page_token.trim(),
      },
      60 * 60 * 24,
      env,
      quotaCtx,
      true,
    );
    if (tokenRes.data) {
      const nested = tokenRes.data.ai_overview as { text_blocks?: unknown; references?: unknown } | undefined;
      if (Array.isArray(tokenRes.data.text_blocks)) {
        textBlocks = tokenRes.data.text_blocks as RawAiBlock[];
      } else if (Array.isArray(nested?.text_blocks)) {
        textBlocks = nested!.text_blocks as RawAiBlock[];
      }
      if (Array.isArray(tokenRes.data.references)) {
        references = tokenRes.data.references;
      } else if (Array.isArray(nested?.references)) {
        references = nested!.references;
      }
    }
  }

  const organic = Array.isArray(outcome.data.organic_results) ? outcome.data.organic_results : [];
  const answerBox = outcome.data.answer_box as { snippet?: unknown; answer?: unknown; list?: unknown } | undefined;
  const knowledgeGraph = outcome.data.knowledge_graph as { description?: unknown; type?: unknown } | undefined;

  const allTextPieces: string[] = [];
  let overviewSummary = "";
  let overviewClass = "";
  let howItWorks = "";
  let gotDedicatedHow = false;
  let effectStarts: string | null = null;
  const whatForChips: string[] = [];
  const commonSideEffects: string[] = [];
  const keyWarnings: string[] = [];
  const stopWarnings: string[] = [];

  let section: OverviewSection = "intro";

  const handleSentence = (sec: OverviewSection, rawTitle: string, rawSnippet: string) => {
    const title = cleanOverviewText(rawTitle).replace(/:$/, "");
    const snippet = cleanOverviewText(rawSnippet);
    const combined = title && snippet ? `${title}: ${snippet}` : (snippet || title);
    if (!combined || META_NOISE_RE.test(combined)) return;
    allTextPieces.push(combined);

    // Inline bold heading switch (e.g. "Common side effects: nausea, ...")
    const inlineSec = title ? classifyHeading(title) : null;
    const effSec: OverviewSection =
      inlineSec && inlineSec !== "intro"
        ? inlineSec
        : sec === "intro"
          ? classifyHeading(combined.split(":")[0] ?? "") ?? "intro"
          : sec;

    if (!effectStarts) {
      const candidateOnset = extractOnset(combined);
      if (candidateOnset) effectStarts = candidateOnset;
    }
    if (!overviewClass && (effSec === "intro" || effSec === "how")) {
      overviewClass = extractDrugClassFromText(combined);
    }

    if (effSec === "intro") {
      if (!overviewSummary && combined.length >= 25) {
        overviewSummary = trimSentence(combined, 200);
      }
      // Only grab real mechanism language from intro — let dedicated "How it works" heading overwrite it!
      if (!howItWorks && /\b(?:works?\s+by|blocks?\b|inhibits?\b|prevents?\s+the\s+body)\b/i.test(combined)) {
        howItWorks = trimSentence(combined, 240);
      }
      if (whatForChips.length === 0 && /\b(?:used\s+(?:to\s+treat|for)|treats?)\b/i.test(combined)) {
        for (const chip of extractChipsFromSentence(combined)) pushUniqueChip(whatForChips, chip, 4);
      }
      return;
    }

    if (effSec === "uses") {
      if (title && title.length <= 36 && !classifyHeading(title)) {
        pushUniqueChip(whatForChips, shortenChip(title), 4);
      } else {
        for (const chip of extractChipsFromSentence(snippet || combined)) {
          pushUniqueChip(whatForChips, chip, 4);
        }
      }
      return;
    }

    if (effSec === "how") {
      const rawHow = (snippet || combined).trim();
      const candidate = trimSentence(rawHow, 260);
      const isOnlyOnset =
        /^(?:typically|usually)?\s*(?:starts?|begins?|works?)\s+(?:to\s+work\s+|working\s+)?within/i.test(candidate) &&
        !/\b(?:blocks?|inhibits?|reduces?|boosts?|increases?|signals?|chemicals?|enzyme|prostaglandin|receptor|acid|brain|nerve)\b/i.test(candidate);
      if (isOnlyOnset) {
        if (!effectStarts) effectStarts = trimSentence(candidate, 72);
        return;
      }
      // Keep the PRIMARY (first) mechanism explanation — NEVER let bullet #2 ("Other Receptor Effects. It also...") overwrite it!
      const isSecondaryAlso = /^(?:other\s+receptor|broad\s+receptor|it\s+also|also\s+blocks|in\s+addition)/i.test(candidate);
      if (candidate.length >= 18) {
        if (!gotDedicatedHow && !isSecondaryAlso) {
          howItWorks = candidate;
          gotDedicatedHow = true;
        } else if (!gotDedicatedHow && !howItWorks) {
          // Strip noisy "Other Receptor Effects." bold prefix if this ends up the only line
          howItWorks = candidate.replace(/^[A-Z][A-Za-z\s]{2,28}[.:]\s+(?=It\b|This\b|The\b|Blocks\b|Reduces\b)/, "");
        }
      }
      return;
    }

    if (effSec === "onset") {
      if (!effectStarts && combined.length >= 8) {
        effectStarts = trimSentence(snippet || combined, 68);
      }
      return;
    }

    if (effSec === "side_effects") {
      if (isPureHeadingLine(combined)) return;
      // Never parse drug-interaction items (e.g. "Phenytoin", "Warfarin") as side effects
      if (/\b(?:phenytoin|carbamazepine|phenobarbital|warfarin|blood thinners?|other medicines?|nsaid|monoamine)\b/i.test(combined)) {
        return;
      }
      // Route non-side-effect cautions out of side effects list
      if (/\b(?:serious|severe|allergic|trouble breathing|anaphylaxis|seek immediate|black stool|yellow skin|chest pain|swelling of face)\b/i.test(combined)) {
        pushUnique(stopWarnings, simplifyWarningLine(combined), 3);
        return;
      }
      if (/\b(?:avoid alcohol|liver injury|duplicate dosing|organ\s*&\s*medical|use caution|metabolized by the liver|pregnancy|breastfeeding|drug interactions?)\b/i.test(combined)) {
        if (!/^who is taking/i.test(combined) && !/\b(?:phenytoin|carbamazepine|warfarin)\b/i.test(combined)) {
          pushUnique(keyWarnings, simplifyWarningLine(combined, 130), 4);
        }
        return;
      }
      // Always split sub-items cleanly on `.`, `,`, `;`, `or`, `and` when snippet contains multiple symptoms!
      const rawTitleChip = title && !classifyHeading(title) ? shortenChip(title) : "";
      const listPart = snippet
        .replace(/^[^.]*?\b(?:include|such as|are|may cause)\b[:\s]*/i, "")
        .replace(/\b(?:taking|take)\s+[^.]*\bfood\b[^.]*\.?/gi, "");
      if (rawTitleChip && isCleanSideEffectChip(rawTitleChip) && !/\b(?:issues?|symptoms?|effects?|problems?)\b/i.test(rawTitleChip)) {
        pushUnique(commonSideEffects, rawTitleChip, 6);
      }
      const parts = listPart.split(/\.|,|;|\bor\b|\band\b/gi);
      for (const p of parts) {
        const item = shortenChip(p);
        if (item && isCleanSideEffectChip(item)) {
          pushUnique(commonSideEffects, item, 6);
        }
      }
      return;
    }

    if (effSec === "stop") {
      if (isPureHeadingLine(combined)) return;
      pushUnique(stopWarnings, simplifyWarningLine(combined), 3);
      return;
    }

    if (effSec === "warnings") {
      if (isPureHeadingLine(combined)) return;
      if (/\b(?:emergency|immediately|trouble breathing|anaphylaxis|severe stomach pain|black stools?|vomiting blood|yellow skin|chest pain)\b/i.test(combined)) {
        pushUnique(stopWarnings, simplifyWarningLine(combined), 3);
      } else {
        pushUnique(keyWarnings, simplifyWarningLine(combined, 130), 4);
      }
    }
  };

  const walkBlocks = (blocks: RawAiBlock[]) => {
    for (const block of blocks) {
      if (!block || typeof block !== "object") continue;
      const bType = typeof block.type === "string" ? block.type.toLowerCase() : "";
      const bSnippet = typeof block.snippet === "string" ? block.snippet : "";
      const bTitle = typeof block.title === "string" ? block.title : "";

      if (bType === "heading") {
        const nextSec = classifyHeading(bSnippet || bTitle);
        if (nextSec) section = nextSec;
        continue;
      }

      if (bType === "list" && Array.isArray(block.list)) {
        for (const li of block.list) {
          if (!li || typeof li !== "object") continue;
          const item = li as { title?: unknown; snippet?: unknown; list?: unknown };
          const lTitle = typeof item.title === "string" ? item.title : "";
          const lSnippet = typeof item.snippet === "string" ? item.snippet : "";
          // A bold list title like "Serious side effects" can flip section for nested sub-lists
          const subHeading = lTitle ? classifyHeading(lTitle) : null;
          if (Array.isArray(item.list) && subHeading) {
            const prevSec = section;
            section = subHeading;
            for (const sub of item.list) {
              if (!sub || typeof sub !== "object") continue;
              const sr = sub as { title?: unknown; snippet?: unknown };
              handleSentence(
                section,
                typeof sr.title === "string" ? sr.title : "",
                typeof sr.snippet === "string" ? sr.snippet : "",
              );
            }
            section = prevSec;
          } else {
            handleSentence(section, lTitle, lSnippet);
          }
        }
        continue;
      }

      if (Array.isArray(block.text_blocks)) {
        const subSec = bTitle ? classifyHeading(bTitle) : null;
        const prevSec = section;
        if (subSec) section = subSec;
        walkBlocks(block.text_blocks as RawAiBlock[]);
        section = prevSec;
        continue;
      }

      if (bSnippet || bTitle) {
        const leadSec = classifyHeading(bSnippet.split(":")[0] ?? "");
        if (leadSec && bSnippet.includes(":") && bSnippet.split(":")[0].length < 48) {
          const rest = bSnippet.split(":").slice(1).join(":");
          handleSentence(leadSec, "", rest);
        } else {
          handleSentence(section, bTitle, bSnippet);
        }
      }
    }
  };

  if (textBlocks.length > 0) {
    walkBlocks(textBlocks);
  } else {
    // Graceful fallback to Google Answer Box / Knowledge Graph snippets (still structured, never raw dump)
    if (typeof answerBox?.answer === "string") handleSentence("intro", "", answerBox.answer);
    if (typeof answerBox?.snippet === "string") handleSentence("intro", "", answerBox.snippet);
    if (Array.isArray(answerBox?.list)) {
      for (const li of answerBox!.list.slice(0, 5)) {
        if (typeof li === "string") handleSentence("uses", "", li);
      }
    }
    if (typeof knowledgeGraph?.description === "string") {
      handleSentence("intro", "", knowledgeGraph.description);
    }
    if (!overviewClass && typeof knowledgeGraph?.type === "string" && knowledgeGraph.type.length <= 48) {
      overviewClass = cleanOverviewText(knowledgeGraph.type);
    }
  }

  // Fallback extraction from organic snippets only for generic salt / summary when AI Overview was absent
  for (const item of organic.slice(0, 3)) {
    if (!item || typeof item !== "object") continue;
    const rec = item as { snippet?: unknown; title?: unknown };
    if (typeof rec.snippet === "string") {
      allTextPieces.push(rec.snippet);
      if (!overviewSummary && textBlocks.length === 0 && MEDICINE_SIGNAL_RE.test(rec.snippet)) {
        overviewSummary = trimSentence(rec.snippet, 160);
      }
    }
  }

  const combinedText = allTextPieces.join(" ");
  const hasMedicalSignal = MEDICINE_SIGNAL_RE.test(combinedText);
  const hasUsefulField = Boolean(
    howItWorks ||
      whatForChips.length > 0 ||
      commonSideEffects.length > 0 ||
      keyWarnings.length > 0 ||
      stopWarnings.length > 0 ||
      overviewSummary,
  );

  if (!hasMedicalSignal || !hasUsefulField) {
    return {
      overview: null,
      cacheHit: outcome.cacheHit,
      quotaMeta: outcome.quotaMeta,
      failedUpstream: false,
    };
  }

  return {
    overview: {
      overviewSummary,
      overviewClass,
      whatForChips,
      howItWorks: howItWorks || overviewSummary,
      effectStarts,
      commonSideEffects,
      keyWarnings,
      stopWarnings,
      overviewSources: parseOverviewSources(references, organic),
      resolvedGeneric: extractGenericSaltFromText(combinedText),
    },
    cacheHit: outcome.cacheHit,
    quotaMeta: outcome.quotaMeta,
    failedUpstream: false,
  };
}
