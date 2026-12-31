import {
  DuplicateIngredientWarning,
  Env,
  GenericRxItem,
  SourceRef,
} from "../types";
import { CorpusFilterOptions, searchLocalCorpus } from "./bm25";
import {
  extractLabelBullets,
  extractPurposeChips,
  findPlainDrugProfile,
  normalizeInternationalDrugName,
  stripFdaSectionHeader,
} from "./plainDrugMap";
import { fetchMedicineGoogleOverview, MedicineGoogleOverview, resolveBrandToGeneric } from "./serpapi";
import { SerpQuotaContext } from "./serpapiQuota";

const FETCH_TIMEOUT_MS = 5000;

const GENERIC_QUERY_WORDS = new Set([
  "the", "and", "for", "with", "that", "this", "from", "have", "your", "just",
  "are", "was", "not", "but", "you", "can", "when", "what", "about", "after",
  "mild", "moderate", "severe", "pain", "ache", "feel", "feeling", "days", "day",
  "hours", "hour", "week", "weeks", "since", "very", "little", "some", "help",
  "need", "please", "good", "bad", "symptom", "symptoms", "medical", "health",
  "tell", "know", "like", "also", "then", "than", "more", "less", "high", "low",
  "primary", "care", "guideline", "clinical", "treatment", "causes", "doctor",
  "acid", "burning", "sour", "sharp", "dull", "warm", "cold", "spicy", "meal",
  "meals", "food", "foods", "body", "area", "side", "time", "night", "morning",
  "getting", "worse", "better", "still", "started", "normal", "issue", "problem",
  "viral", "acute", "chronic", "infection", "disease", "condition", "syndrome",
  "upper", "lower", "right", "left", "persistent", "general", "common", "possible",
]);

function extractCoreKeywords(query: string): string[] {
  return Array.from(
    new Set(
      query
        .toLowerCase()
        .replace(/[^a-z0-9\s-]/g, " ")
        .split(/\s+/)
        .filter((w) => w.length >= 4 && !GENERIC_QUERY_WORDS.has(w)),
    ),
  );
}

function matchesTerm(text: string, kw: string): boolean {
  const stem = kw.length > 6 ? kw.slice(0, 6) : kw;
  return new RegExp(`\\b${stem.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}`, "i").test(text);
}

function titleMatchesAny(title: string, keywords: string[]): boolean {
  const tLow = title.toLowerCase();
  return keywords.some((kw) => matchesTerm(tLow, kw));
}

/** Reject live results whose TITLE/EXCERPT doesn't strongly match the query (title match OR ≥2 keyword matches). */
function isRelevantSource(title: string, excerpt: string, keywords: string[]): boolean {
  if (keywords.length === 0) return false;
  if (titleMatchesAny(title, keywords)) return true;
  const hLow = `${title} ${excerpt}`.toLowerCase();
  if (keywords.length === 1) return matchesTerm(hLow, keywords[0]);
  return keywords.filter((kw) => matchesTerm(hLow, kw)).length >= 2;
}

function decodeXml(s: string): string {
  return s
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&apos;/g, "'")
    .replace(/&#x([0-9a-fA-F]+);/g, (_, hex) => {
      const code = parseInt(hex, 16);
      return code === 0xa0 ? " " : String.fromCodePoint(code);
    })
    .replace(/&#(\d+);/g, (_, dec) => {
      const code = parseInt(dec, 10);
      return code === 160 ? " " : String.fromCodePoint(code);
    })
    .replace(/&amp;/g, "&")
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

async function cachedTextFetch(url: string, ttlSeconds: number): Promise<string> {
  const canCache = typeof caches !== "undefined" && "default" in caches;
  const cacheKey = new Request(url, { method: "GET" });
  if (canCache) {
    const hit = await caches.default.match(cacheKey);
    if (hit) return await hit.text();
  }

  const res = await fetch(url, {
    signal: AbortSignal.timeout(FETCH_TIMEOUT_MS),
    headers: { "User-Agent": "ClearStep-HackTheCure/1.0 (non-commercial health-access app)" },
  });
  if (!res.ok) throw new Error(`HTTP_${res.status}`);
  const text = await res.text();

  if (canCache && text.length < 400_000) {
    const cacheRes = new Response(text, {
      status: 200,
      headers: { "Cache-Control": `public, max-age=${ttlSeconds}` },
    });
    await caches.default.put(cacheKey, cacheRes).catch(() => undefined);
  }
  return text;
}

export async function fetchMedlinePlus(
  query: string,
  lang: string,
  env: Env,
  keywords: string[] = extractCoreKeywords(query),
): Promise<Array<Omit<SourceRef, "id">>> {
  const db = lang.toLowerCase().startsWith("es") ? "healthTopicsSpanish" : "healthTopics";
  const tool = encodeURIComponent(env.NCBI_TOOL ?? "clearstep");
  const email = encodeURIComponent(env.NCBI_EMAIL ?? "contact@clearstep.example");

  // MedlinePlus AND-matches terms; try concise 2-word query first, then single primary noun if needed.
  const queryAttempts = Array.from(
    new Set(
      [
        keywords.slice(0, 2).join(" "),
        keywords[0] ?? "",
        query.trim().slice(0, 60),
      ]
        .map((q) => q.trim())
        .filter(Boolean),
    ),
  );

  for (const attempt of queryAttempts) {
    const url = `https://wsearch.nlm.nih.gov/ws/query?db=${db}&term=${encodeURIComponent(attempt)}&retmax=5&tool=${tool}&email=${email}`;
    const xml = await cachedTextFetch(url, 60 * 60 * 12);
    const docs = xml.match(/<document\b[\s\S]*?<\/document>/g) ?? [];
    const titleHits: Array<Omit<SourceRef, "id">> = [];
    const excerptHits: Array<Omit<SourceRef, "id">> = [];

    for (const doc of docs) {
      const urlMatch = doc.match(/\burl="([^"]+)"/);
      const titleMatch = doc.match(/<content name="title">([\s\S]*?)<\/content>/);
      const summaryMatch = doc.match(/<content name="FullSummary">([\s\S]*?)<\/content>/)
        ?? doc.match(/<content name="snippet">([\s\S]*?)<\/content>/);

      const docUrl = urlMatch?.[1] ? decodeXml(urlMatch[1]) : "";
      const title = titleMatch?.[1] ? decodeXml(titleMatch[1]) : "";
      const excerpt = summaryMatch?.[1] ? decodeXml(summaryMatch[1]).slice(0, 420) : "";

      if (!title || !excerpt || !docUrl.startsWith("https://")) continue;
      if (titleMatchesAny(title, keywords)) {
        titleHits.push({
          organization: "MedlinePlus (NLM)",
          title,
          excerpt,
          url: docUrl,
          status: "200 OK",
          isOffline: false,
        });
      } else if (isRelevantSource(title, excerpt, keywords) && !/\b(hiv|aids|cancer)\b/i.test(title)) {
        excerptHits.push({
          organization: "MedlinePlus (NLM)",
          title,
          excerpt,
          url: docUrl,
          status: "200 OK",
          isOffline: false,
        });
      }
    }

    // Require title match on MedlinePlus so tangential symptom lists (e.g. Lyme/Cat Scratch/HIV) never pollute results.
    if (titleHits.length > 0) return titleHits.slice(0, 3);
  }
  return [];
}

export async function fetchPubMed(
  query: string,
  env: Env,
  keywords: string[] = extractCoreKeywords(query),
): Promise<Array<Omit<SourceRef, "id">>> {
  const tool = encodeURIComponent(env.NCBI_TOOL ?? "clearstep");
  const email = encodeURIComponent(env.NCBI_EMAIL ?? "contact@clearstep.example");
  const exprAttempts = Array.from(
    new Set(
      [
        keywords.length >= 2
          ? keywords.slice(0, 2).map((k) => `${k}[Title/Abstract]`).join(" AND ")
          : "",
        keywords[0] ? `${keywords[0]}[Title]` : "",
        query.trim().slice(0, 60) ? `${query.trim().slice(0, 60)}[Title/Abstract]` : "",
      ].filter(Boolean),
    ),
  );

  for (const expr of exprAttempts) {
    const searchUrl = `https://eutils.ncbi.nlm.nih.gov/entrez/eutils/esearch.fcgi?db=pubmed&term=${encodeURIComponent(expr)}&sort=relevance&retmode=json&retmax=4&tool=${tool}&email=${email}`;
    const searchRaw = await cachedTextFetch(searchUrl, 60 * 60 * 24);
    const searchJson = JSON.parse(searchRaw) as { esearchresult?: { idlist?: string[] } };
    const ids = searchJson.esearchresult?.idlist?.slice(0, 4) ?? [];
    if (ids.length === 0) continue;

    const fetchUrl = `https://eutils.ncbi.nlm.nih.gov/entrez/eutils/efetch.fcgi?db=pubmed&id=${ids.join(",")}&retmode=xml&tool=${tool}&email=${email}`;
    const xml = await cachedTextFetch(fetchUrl, 60 * 60 * 24);
    const articles = xml.match(/<PubmedArticle>[\s\S]*?<\/PubmedArticle>/g) ?? [];
    const results: Array<Omit<SourceRef, "id">> = [];

    for (const art of articles) {
      const pmid = art.match(/<PMID[^>]*>(\d+)<\/PMID>/)?.[1];
      const title = decodeXml(art.match(/<ArticleTitle>([\s\S]*?)<\/ArticleTitle>/)?.[1] ?? "");
      const absParts = Array.from(art.matchAll(/<AbstractText[^>]*>([\s\S]*?)<\/AbstractText>/g)).map((m) =>
        decodeXml(m[1]),
      );
      const abstractText = absParts.join(" ").slice(0, 420);
      if (pmid && title && abstractText && isRelevantSource(title, abstractText, keywords)) {
        results.push({
          organization: "PubMed (NIH)",
          title: title.slice(0, 120),
          excerpt: abstractText,
          url: `https://pubmed.ncbi.nlm.nih.gov/${pmid}/`,
          status: "200 OK",
          isOffline: false,
        });
      }
      if (results.length >= 2) break;
    }
    if (results.length > 0) return results;
  }
  return [];
}

export async function fetchEuropePmc(
  query: string,
  keywords: string[] = extractCoreKeywords(query),
): Promise<Array<Omit<SourceRef, "id">>> {
  const attempts = Array.from(
    new Set(
      [
        keywords.slice(0, 2).join(" AND "),
        keywords[0] ?? "",
        query.trim().slice(0, 60),
      ]
        .map((s) => s.trim())
        .filter(Boolean),
    ),
  );

  for (const focus of attempts) {
    const url = `https://www.ebi.ac.uk/europepmc/webservices/rest/search?query=${encodeURIComponent(focus)}&format=json&pageSize=4&resultType=core&sort=RELEVANCE`;
    const raw = await cachedTextFetch(url, 60 * 60 * 24);
    const json = JSON.parse(raw) as {
      resultList?: {
        result?: Array<{
          id?: string;
          pmid?: string;
          title?: string;
          abstractText?: string;
        }>;
      };
    };
    const items = json.resultList?.result ?? [];
    const results: Array<Omit<SourceRef, "id">> = [];
    for (const it of items) {
      const title = (it.title ?? "").replace(/\s+/g, " ").trim().slice(0, 120);
      const abs = decodeXml(it.abstractText ?? "").slice(0, 400);
      const link = it.pmid
        ? `https://pubmed.ncbi.nlm.nih.gov/${it.pmid}/`
        : (it.id ? `https://europepmc.org/article/MED/${it.id}` : "");
      if (title && abs && link.startsWith("https://") && isRelevantSource(title, abs, keywords)) {
        results.push({
          organization: "EuropePMC (EMBL-EBI)",
          title,
          excerpt: abs,
          url: link,
          status: "200 OK",
          isOffline: false,
        });
      }
      if (results.length >= 2) break;
    }
    if (results.length > 0) return results;
  }
  return [];
}

export async function fetchDailyMed(
  drugName: string,
): Promise<Array<Omit<SourceRef, "id">>> {
  const clean = drugName.trim().slice(0, 45);
  if (!clean) return [];
  const url = `https://dailymed.nlm.nih.gov/dailymed/services/v2/spls.json?drug_name=${encodeURIComponent(clean)}&pagesize=1`;
  const raw = await cachedTextFetch(url, 60 * 60 * 24);
  const json = JSON.parse(raw) as {
    data?: Array<{ title?: string; setid?: string; published_date?: string }>;
  };
  const first = json.data?.[0];
  if (!first?.setid || !first.title) return [];
  return [
    {
      organization: "DailyMed SPL (NLM)",
      title: first.title.slice(0, 120),
      excerpt: `Official NLM Structured Product Label (${first.published_date ?? "latest"}). Confirm exact product strength and safety warnings with a pharmacist.`,
      url: `https://dailymed.nlm.nih.gov/dailymed/drugInfo.cfm?setid=${encodeURIComponent(first.setid)}`,
      status: "200 OK",
      isOffline: false,
    },
  ];
}

const EVENT_NOISE = new Set([
  "DRUG INEFFECTIVE", "OFF LABEL USE", "PRODUCT USE IN UNAPPROVED INDICATION",
  "NO ADVERSE EVENT", "PRODUCT DOSE OMISSION ISSUE", "WRONG TECHNIQUE IN PRODUCT USAGE PROCESS",
  "DRUG INTERACTION", "DRUG LEVEL INCREASED", "DRUG LEVEL DECREASED", "DRUG LEVEL ABOVE THERAPEUTIC",
  "CONDITION AGGRAVATED", "THERAPEUTIC RESPONSE UNEXPECTED", "THERAPEUTIC RESPONSE DECREASED",
  "THERAPEUTIC PRODUCT EFFECT DECREASED", "MEDICATION ERROR", "INAPPROPRIATE SCHEDULE OF PRODUCT ADMINISTRATION",
  "WRONG DRUG ADMINISTERED", "OVERDOSE", "ACCIDENTAL OVERDOSE", "INTENTIONAL OVERDOSE",
  "INTENTIONAL PRODUCT MISUSE", "PRODUCT QUALITY ISSUE", "PRODUCT AVAILABILITY ISSUE",
  "CONTRAINDICATION", "EXPOSURE DURING PREGNANCY", "MATERNAL EXPOSURE DURING PREGNANCY",
  "PREGNANCY", "HOSPITALISATION", "DEATH", "COMPLETED SUICIDE", "PRODUCT USE ISSUE",
  "INCORRECT DOSE ADMINISTERED", "UNDERDOSE", "EXTRA DOSE ADMINISTERED",
  "INTERCHANGE OF VACCINE PRODUCTS", "UNEVOLVABLE", "TOXICITY TO VARIOUS AGENTS",
  "GENERAL PHYSICAL HEALTH DETERIORATION", "FALL", "DEVICE ISSUE", "LABELLED DRUG-DRUG INTERACTION MEDICATION ERROR",
]);

export async function fetchOpenFdaEvents(
  drugName: string,
): Promise<Array<Omit<SourceRef, "id">>> {
  const clean = drugName.trim().replace(/[^a-zA-Z0-9 -]/g, "").slice(0, 40);
  if (!clean) return [];
  const url = `https://api.fda.gov/drug/event.json?search=patient.drug.medicinalproduct:${encodeURIComponent(clean)}&count=patient.reaction.reactionmeddrapt.exact&limit=8`;
  const raw = await cachedTextFetch(url, 60 * 60 * 24);
  const json = JSON.parse(raw) as {
    results?: Array<{ term?: string; count?: number }>;
  };
  const topTerms = (json.results ?? [])
    .filter((r) => r.term && !EVENT_NOISE.has(r.term.toUpperCase()))
    .slice(0, 4)
    .map((r) => `${r.term!.toLowerCase()} (${r.count ?? 0})`);
  if (topTerms.length === 0) return [];
  return [
    {
      organization: "openFDA Events",
      title: `${drugName} — Most Reported Signals`,
      excerpt: `Aggregate FDA adverse-event reports include: ${topTerms.join(", ")}. Reports show association only — not proof of causation.`,
      url: "https://open.fda.gov/apis/drug/event/",
      status: "200 OK",
      isOffline: false,
    },
  ];
}

export async function fetchHealthfinderTopics(
  keywords: string[],
  lang: string,
): Promise<Array<Omit<SourceRef, "id">>> {
  const keyword = keywords[0];
  if (!keyword) return [];
  const langCode = lang.toLowerCase().startsWith("es") ? "es" : "en";
  const url = `https://odphp.health.gov/myhealthfinder/api/v4/topicsearch.json?keyword=${encodeURIComponent(keyword)}&lang=${langCode}`;
  const raw = await cachedTextFetch(url, 60 * 60 * 24);
  const json = JSON.parse(raw) as {
    Result?: {
      Resources?: {
        Resource?: Array<{ Title?: string; AccessibleVersion?: string }>;
      };
    };
  };
  const res = json.Result?.Resources?.Resource ?? [];
  return res
    .filter((r) => {
      if (!r.Title || !r.AccessibleVersion?.startsWith("https://")) return false;
      const tLower = r.Title.toLowerCase();
      return keywords.some((kw) => kw.length >= 5 && new RegExp(`\\b${kw.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}\\b`, "i").test(tLower));
    })
    .slice(0, 1)
    .map((r) => ({
      organization: "MyHealthfinder (HHS)",
      title: r.Title!.slice(0, 110),
      excerpt: `Preventive health guidance matched from U.S. ODPHP MyHealthfinder for "${keyword}".`,
      url: r.AccessibleVersion!,
      status: "200 OK",
      isOffline: false,
    }));
}

interface RxNormDrugJson {
  drugGroup?: {
    conceptGroup?: Array<{
      tty?: string;
      conceptProperties?: Array<{ rxcui?: string; name?: string }>;
    }>;
  };
}

const KNOWN_ACTIVE_INGREDIENTS = [
  "acetaminophen", "paracetamol", "ibuprofen", "naproxen", "aspirin",
  "diphenhydramine", "doxylamine", "chlorpheniramine", "dextromethorphan",
  "guaifenesin", "phenylephrine", "pseudoephedrine", "loratadine",
  "cetirizine", "fexofenadine", "omeprazole", "famotidine", "esomeprazole",
  "loperamide", "bismuth subsalicylate", "calcium carbonate",
];

function extractIngredientsFromText(text: string): string[] {
  const lower = text.toLowerCase();
  return KNOWN_ACTIVE_INGREDIENTS.filter((ing) => new RegExp(`\\b${ing}\\b`).test(lower));
}

export async function fetchOpenFdaEventBars(
  drugName: string,
): Promise<Array<{ term: string; count: number; pct: number }>> {
  const clean = drugName.trim().replace(/[^a-zA-Z0-9 -]/g, "").slice(0, 40);
  if (!clean) return [];
  try {
    const url = `https://api.fda.gov/drug/event.json?search=patient.drug.medicinalproduct:${encodeURIComponent(clean)}&count=patient.reaction.reactionmeddrapt.exact&limit=10`;
    const raw = await cachedTextFetch(url, 60 * 60 * 24);
    const json = JSON.parse(raw) as {
      results?: Array<{ term?: string; count?: number }>;
    };
    const filtered = (json.results ?? [])
      .filter((r) => r.term && Number(r.count ?? 0) > 0 && !EVENT_NOISE.has(r.term.toUpperCase()))
      .slice(0, 4);
    if (filtered.length === 0) return [];
    const maxCount = Math.max(...filtered.map((r) => Number(r.count ?? 1)), 1);
    return filtered.map((r) => {
      const count = Number(r.count ?? 0);
      const pretty = r.term!
        .toLowerCase()
        .replace(/^\w/, (c) => c.toUpperCase());
      return {
        term: pretty.slice(0, 32),
        count,
        pct: Math.max(12, Math.round((count / maxCount) * 100)),
      };
    });
  } catch {
    return [];
  }
}

export async function lookupSingleDrug(
  rawName: string,
  env?: Env,
  serpCtx?: SerpQuotaContext,
  includeGoogleOverview = false,
): Promise<{
  item: GenericRxItem;
  ingredients: Array<{ name: string; rxcui: string }>;
  fdaSource?: Omit<SourceRef, "id">;
  rxSource?: Omit<SourceRef, "id">;
  overviewRefs?: Array<Omit<SourceRef, "id">>;
}> {
  const cleanName = rawName.trim().slice(0, 60);
  const normalizedLookup = normalizeInternationalDrugName(cleanName);
  const encoded = encodeURIComponent(normalizedLookup);

  // Kick off cached SerpApi Google Overview in parallel for single-medicine scans
  const overviewPromise: Promise<MedicineGoogleOverview | null> =
    includeGoogleOverview && env && serpCtx
      ? fetchMedicineGoogleOverview(cleanName, env, serpCtx)
          .then((res) => res.overview)
          .catch(() => null)
      : Promise.resolve(null);

  let rxcui: string | null = null;
  let genericName = cleanName;
  const ingredients: Array<{ name: string; rxcui: string }> = [];
  let rxSource: Omit<SourceRef, "id"> | undefined;

  const collectIngredientsFromRxcui = async (id: string) => {
    const relUrl = `https://rxnav.nlm.nih.gov/REST/rxcui/${encodeURIComponent(id)}/allrelated.json`;
    const relData = JSON.parse(await cachedTextFetch(relUrl, 60 * 60 * 24)) as {
      allRelatedGroup?: {
        conceptGroup?: Array<{
          tty?: string;
          conceptProperties?: Array<{ rxcui?: string; name?: string }>;
        }>;
      };
    };
    const groups = relData.allRelatedGroup?.conceptGroup ?? [];
    for (const g of groups) {
      if (g.tty !== "IN") continue;
      for (const p of g.conceptProperties ?? []) {
        if (p.rxcui && p.name && !ingredients.some((x) => x.rxcui === p.rxcui)) {
          ingredients.push({ name: p.name, rxcui: p.rxcui });
        }
      }
    }
  };

  try {
    const idUrl = `https://rxnav.nlm.nih.gov/REST/rxcui.json?name=${encoded}&search=2`;
    const idData = JSON.parse(await cachedTextFetch(idUrl, 60 * 60 * 24)) as {
      idGroup?: { rxnormId?: string[] };
    };
    rxcui = idData.idGroup?.rxnormId?.[0] ?? null;

    if (!rxcui) {
      const approxUrl = `https://rxnav.nlm.nih.gov/REST/approximateTerm.json?term=${encoded}&maxEntries=3`;
      const approxData = JSON.parse(await cachedTextFetch(approxUrl, 60 * 60 * 24)) as {
        approximateGroup?: { candidate?: Array<{ rxcui?: string; score?: string; name?: string }> };
      };
      const best = approxData.approximateGroup?.candidate?.[0];
      const bestScore = Number(best?.score ?? 0);
      const qLow = normalizedLookup.toLowerCase().replace(/[^a-z]/g, "");
      const nLow = (best?.name ?? "").toLowerCase().replace(/[^a-z]/g, "");
      // Safety gate: NEVER silently map garbage/ambiguous OCR text to an unrelated drug (e.g. Cyclopentolate)!
      const prefixOk = qLow.length >= 4 && (!nLow || nLow.includes(qLow.slice(0, 4)) || qLow.includes(nLow.slice(0, 4)));
      if (best?.rxcui && bestScore >= 45 && prefixOk) {
        rxcui = best.rxcui;
      }
    }

    if (rxcui) {
      await collectIngredientsFromRxcui(rxcui);
      if (ingredients.length > 0) {
        genericName = Array.from(new Set(ingredients.map((i) => i.name))).slice(0, 3).join(" / ");
      }
    } else {
      const drugsUrl = `https://rxnav.nlm.nih.gov/REST/drugs.json?name=${encoded}`;
      const dData = JSON.parse(await cachedTextFetch(drugsUrl, 60 * 60 * 24)) as RxNormDrugJson;
      for (const g of dData.drugGroup?.conceptGroup ?? []) {
        const first = g.conceptProperties?.[0];
        if (first?.rxcui && first?.name && (g.tty === "IN" || g.tty === "SCD")) {
          rxcui = first.rxcui;
          genericName = first.name;
          ingredients.push({ name: first.name, rxcui: first.rxcui });
          break;
        }
      }
    }

    if (!rxcui && env && serpCtx) {
      const ovForSalt = includeGoogleOverview ? await overviewPromise : null;
      const resolvedGeneric =
        ovForSalt?.resolvedGeneric ??
        (!includeGoogleOverview
          ? await resolveBrandToGeneric(cleanName, env, serpCtx).catch(() => null)
          : null);
      if (resolvedGeneric) {
        genericName = resolvedGeneric;
        const gEnc = encodeURIComponent(resolvedGeneric);
        const gData = JSON.parse(await cachedTextFetch(`https://rxnav.nlm.nih.gov/REST/rxcui.json?name=${gEnc}&search=2`, 60 * 60 * 24)) as {
          idGroup?: { rxnormId?: string[] };
        };
        rxcui = gData.idGroup?.rxnormId?.[0] ?? null;
        if (rxcui) await collectIngredientsFromRxcui(rxcui).catch(() => undefined);
      }
    }

    if (rxcui) {
      rxSource = {
        organization: "RxNorm REST (NLM)",
        title: `${cleanName} → ${genericName}`,
        excerpt: `Standardized active ingredient concept from NLM RxNorm (RxCUI ${rxcui}). Verify exact generic equivalence with a licensed pharmacist.`,
        url: "https://www.nlm.nih.gov/research/umls/rxnorm/index.html",
        status: "200 OK",
        isOffline: false,
      };
    }
  } catch {
    // Keep honest unavailable status
  }

  let drugClass = "";
  let warnings: string[] = [];
  let doNotUseRaw: string[] = [];
  let stopUseRaw: string[] = [];
  let purposeRaw: string[] = [];
  let usageText = "";
  let boxedWarning: string | null = null;
  let labelVerified = false;
  let fdaSource: Omit<SourceRef, "id"> | undefined;

  const tryOpenFda = async (field: string, value: string) => {
    const q = encodeURIComponent(`${field}:"${value.replace(/"/g, "")}"`);
    const url = `https://api.fda.gov/drug/label.json?search=${q}&limit=1`;
    const raw = await cachedTextFetch(url, 60 * 60 * 24);
    return JSON.parse(raw) as {
      results?: Array<{
        openfda?: { pharm_class_epc?: string[]; generic_name?: string[]; substance_name?: string[] };
        warnings?: string[];
        warnings_and_cautions?: string[];
        general_precautions?: string[];
        precautions?: string[];
        boxed_warning?: string[];
        do_not_use?: string[];
        stop_use?: string[];
        purpose?: string[];
        active_ingredient?: string[];
        indications_and_usage?: string[];
      }>;
    };
  };

  try {
    let fdaJson = await tryOpenFda("openfda.generic_name", normalizedLookup).catch(() => null);
    if (!fdaJson?.results?.length) {
      fdaJson = await tryOpenFda("openfda.brand_name", cleanName).catch(() => null);
    }
    if (!fdaJson?.results?.length) {
      fdaJson = await tryOpenFda("openfda.generic_name", genericName.split(" / ")[0]).catch(() => null);
    }
    const label = fdaJson?.results?.[0];
    if (label) {
      labelVerified = true;
      drugClass = label.openfda?.pharm_class_epc?.[0] ?? "";
      boxedWarning = label.boxed_warning?.[0]?.slice(0, 260) ?? null;
      doNotUseRaw = label.do_not_use ?? [];
      stopUseRaw = label.stop_use ?? [];
      purposeRaw = label.purpose ?? [];
      usageText = stripFdaSectionHeader(label.indications_and_usage?.[0] ?? "").slice(0, 300);
      warnings = [
        ...doNotUseRaw.slice(0, 1),
        ...(label.warnings ?? []).slice(0, 1),
        ...(label.warnings_and_cautions ?? []).slice(0, 1),
        ...(label.precautions ?? label.general_precautions ?? []).slice(0, 1),
      ]
        .map((w) => w.replace(/\s+/g, " ").trim().slice(0, 260))
        .filter(Boolean);

      if (ingredients.length === 0) {
        if (label.openfda?.substance_name?.length) {
          for (const sub of label.openfda.substance_name.slice(0, 4)) {
            ingredients.push({ name: sub, rxcui: rxcui ?? "FDA-SUB" });
          }
          genericName = label.openfda.substance_name.slice(0, 3).join(" / ");
        } else if (label.active_ingredient?.length) {
          const parsedIngs = extractIngredientsFromText(label.active_ingredient.join(" "));
          for (const ing of parsedIngs.slice(0, 4)) {
            ingredients.push({ name: ing, rxcui: ing === "acetaminophen" ? "161" : (rxcui ?? "FDA-LABEL") });
          }
          if (parsedIngs.length > 0) {
            genericName = parsedIngs.slice(0, 3).join(" / ");
          }
        }
      }

      fdaSource = {
        organization: "openFDA Drug Label",
        title: `${cleanName} — Official FDA Label Excerpt`,
        excerpt: (boxedWarning ?? warnings[0] ?? usageText ?? "Official public-domain SPL labeling retrieved.").slice(0, 420),
        url: "https://open.fda.gov/apis/drug/label/",
        status: "200 OK",
        isOffline: false,
      };
    }
  } catch {
    // openFDA unavailable — do not guess label warnings
  }

  // Await Google Search Overview JSON (already running in parallel; cached 24h edge-side)
  const googleOverview = await overviewPromise;

  // Real top-reported adverse-event counts from free openFDA Events API (zero LLM!)
  const eventLookupKey =
    genericName.split(" / ")[0] ||
    googleOverview?.resolvedGeneric ||
    normalizedLookup;
  // Strip regulatory / duplicate-sounding terms after fetching so bars stay clean and user-friendly
  const sideEffectBarsRaw = await fetchOpenFdaEventBars(eventLookupKey);
  const sideEffectBars = sideEffectBarsRaw.filter(
    (b) => !/\b(?:interaction|drug level|therapeutic|medication error|overdose|product|issue|schedule|misuse|off label|ineffective|hospitalisation|death|pregnancy)\b/i.test(b.term),
  );

  // Deterministic plain-English OTC dictionary fallback when Google Overview or FDA is missing a section
  const plain = findPlainDrugProfile([
    genericName,
    googleOverview?.resolvedGeneric ?? "",
    normalizedLookup,
    cleanName,
  ]);
  const fdaKeyWarnings = extractLabelBullets([...doNotUseRaw, ...warnings], 3);
  const fdaStopWarnings = extractLabelBullets([...(boxedWarning ? [boxedWarning] : []), ...stopUseRaw], 2);
  const fdaPurposeChips = extractPurposeChips(purposeRaw);
  const purposeText = purposeRaw.join(", ").replace(/\s+/g, " ").trim().slice(0, 120);

  const overviewUsable = Boolean(
    googleOverview &&
      (googleOverview.howItWorks ||
        googleOverview.whatForChips.length > 0 ||
        googleOverview.commonSideEffects.length > 0 ||
        googleOverview.keyWarnings.length > 0 ||
        googleOverview.stopWarnings.length > 0),
  );

  const mergedWhatFor =
    googleOverview && googleOverview.whatForChips.length > 0
      ? googleOverview.whatForChips
      : plain?.whatForChips ?? (fdaPurposeChips.length > 0 ? fdaPurposeChips : []);

  const ovHowLooksLikeOnset = Boolean(
    googleOverview?.howItWorks &&
      /^(?:typically|usually)?\s*(?:starts?|begins?|works?)\s+(?:to\s+work\s+|working\s+)?within/i.test(googleOverview.howItWorks) &&
      !/\b(?:blocks?|inhibits?|reduces?|signals?|enzyme|chemical|prostaglandin|receptor|acid|brain|nerve)\b/i.test(googleOverview.howItWorks),
  );
  const mergedHowItWorks =
    (googleOverview?.howItWorks && !ovHowLooksLikeOnset ? googleOverview.howItWorks : "") ||
    plain?.howItWorks ||
    googleOverview?.howItWorks ||
    (usageText
      ? usageText.slice(0, 145)
      : drugClass
        ? `Drug class: ${drugClass}. Check the box for exact use.`
        : rxcui || labelVerified
          ? ""
          : `We couldn't confidently match "${cleanName}". Tap Back and enter the generic active ingredient printed on the box.`);

  const mergedEffectStarts = googleOverview?.effectStarts ?? plain?.effectStarts ?? null;

  const mergedKeyWarnings =
    googleOverview && googleOverview.keyWarnings.length >= 2
      ? googleOverview.keyWarnings
      : plain?.keyWarnings?.length
        ? plain.keyWarnings
        : googleOverview?.keyWarnings.length
          ? googleOverview.keyWarnings
          : fdaKeyWarnings;

  const mergedStopWarnings =
    googleOverview && googleOverview.stopWarnings.length > 0
      ? googleOverview.stopWarnings
      : plain?.stopWarnings ?? fdaStopWarnings;

  const overviewRefs: Array<Omit<SourceRef, "id">> = (googleOverview?.overviewSources ?? []).map((src) => ({
    organization: src.host,
    title: src.title,
    excerpt: "Cited medical reference retrieved for this medicine overview.",
    url: src.url,
    status: "200 OK",
    isOffline: false,
  }));

  const resolvedDisplayGeneric =
    genericName === cleanName && normalizedLookup !== cleanName
      ? normalizedLookup
      : genericName === cleanName && googleOverview?.resolvedGeneric
        ? googleOverview.resolvedGeneric
        : genericName;

  return {
    item: {
      queryName: cleanName,
      genericName: resolvedDisplayGeneric,
      rxcui,
      drugClass:
        plain?.plainClass ||
        googleOverview?.overviewClass ||
        drugClass ||
        (labelVerified ? "Verified drug label" : overviewUsable ? "Verified medicine reference" : "RxNorm lookup pending"),
      warnings,
      boxedWarning,
      labelVerified,
      sourceUrl: googleOverview?.overviewSources?.[0]?.url ?? "https://www.nlm.nih.gov/research/umls/rxnorm/index.html",
      status: rxcui || labelVerified || overviewUsable ? "found" : "unavailable",
      plainClass:
        plain?.plainClass ||
        googleOverview?.overviewClass ||
        drugClass ||
        (labelVerified ? "Official Drug Label" : overviewUsable ? "Medicine Reference" : "Not Found in RxNorm"),
      whatForChips: mergedWhatFor,
      howItWorks: mergedHowItWorks,
      effectStarts: mergedEffectStarts,
      sideEffectBars,
      commonSideEffects: googleOverview?.commonSideEffects ?? [],
      keyWarnings: mergedKeyWarnings,
      stopWarnings: mergedStopWarnings,
      isPlainCurated: Boolean(plain),
      purposeText,
      overviewSource: overviewUsable ? "structured_overview" : "fda_rxnorm_template",
      overviewSummary: googleOverview?.overviewSummary ?? "",
      overviewSources: googleOverview?.overviewSources ?? [],
    },
    ingredients,
    rxSource,
    fdaSource,
    overviewRefs,
  };
}

export async function runMedicineCheck(
  names: string[],
  env?: Env,
  serpCtx?: SerpQuotaContext,
  includeGoogleOverview = false,
): Promise<{
  items: GenericRxItem[];
  duplicates: DuplicateIngredientWarning[];
  pharmacistQuestions: string[];
  sources: SourceRef[];
  unavailableSources: string[];
}> {
  const cleaned = Array.from(new Set(names.map((n) => n.trim()).filter(Boolean))).slice(0, 5);
  const settled = await Promise.allSettled(
    cleaned.map((n) => lookupSingleDrug(n, env, serpCtx, includeGoogleOverview && cleaned.length === 1)),
  );

  const items: GenericRxItem[] = [];
  const rawSources: Array<Omit<SourceRef, "id">> = [];
  const unavailableSources: string[] = [];
  const ingredientMap = new Map<string, { display: string; rxcui: string; drugs: Set<string> }>();

  for (let i = 0; i < settled.length; i++) {
    const s = settled[i];
    if (s.status !== "fulfilled") {
      unavailableSources.push(cleaned[i]);
      continue;
    }
    const { item, ingredients, rxSource, fdaSource, overviewRefs } = s.value;
    items.push(item);
    if (item.status === "unavailable") unavailableSources.push(item.queryName);
    if (rxSource) rawSources.push(rxSource);
    if (fdaSource) rawSources.push(fdaSource);
    if (overviewRefs?.length) rawSources.push(...overviewRefs);

    const seenInThisDrug = new Set<string>();
    for (const ing of ingredients) {
      const key = ing.name.trim().toLowerCase();
      if (!key || seenInThisDrug.has(key)) continue;
      seenInThisDrug.add(key);
      const existing = ingredientMap.get(key) ?? {
        display: ing.name,
        rxcui: ing.rxcui,
        drugs: new Set<string>(),
      };
      existing.drugs.add(item.queryName);
      ingredientMap.set(key, existing);
    }
  }

  const duplicates: DuplicateIngredientWarning[] = [];
  for (const [, entry] of ingredientMap) {
    if (entry.drugs.size >= 2) {
      const matched = Array.from(entry.drugs);
      duplicates.push({
        ingredient: entry.display,
        rxcui: entry.rxcui,
        matchedQueries: matched,
        message: `${matched.join(" and ")} both contain ${entry.display} (RxCUI ${entry.rxcui}). Taking them together risks accidental overdose — confirm with a pharmacist or clinician before combining.`,
      });
    }
  }

  const sources: SourceRef[] = rawSources.slice(0, 8).map((rs, idx) => ({ ...rs, id: `S${idx + 1}` }));

  return {
    items,
    duplicates,
    pharmacistQuestions: [
      "Is a lower-cost generic equivalent with the exact same active ingredient in stock?",
      "Do any of my medicines overlap in active ingredient or safe daily limit?",
      "What warning signs mean I should stop and contact a clinic right away?",
    ],
    sources,
    unavailableSources,
  };
}

export async function retrieveEvidenceBundle(
  searchQuery: string,
  medNames: string[],
  lang: string,
  env: Env,
  symptomTerms: string[] = [],
  corpusFilter: CorpusFilterOptions = {},
  serpCtx?: SerpQuotaContext,
): Promise<{
  sources: SourceRef[];
  genericRx: GenericRxItem[];
  unavailableSources: string[];
  sourcesChecked: number;
  latencyMs: number;
}> {
  const start = Date.now();
  const unavailableSources: string[] = [];
  const rawSources: Array<Omit<SourceRef, "id">> = [];
  const genericRx: GenericRxItem[] = [];

  // Derive strict clinical keywords so every returned article genuinely matches the user's symptoms
  const coreKeywords = extractCoreKeywords(`${searchQuery} ${symptomTerms.join(" ")}`);
  const focusedQuery = (coreKeywords.slice(0, 3).join(" ") || searchQuery).slice(0, 60);

  const tasks: Array<{ name: string; promise: Promise<void> }> = [
    {
      name: "MedlinePlus",
      promise: fetchMedlinePlus(focusedQuery, lang, env, coreKeywords)
        .then((res) => { rawSources.push(...res); })
        .catch(() => { unavailableSources.push("MedlinePlus"); }),
    },
    {
      name: "PubMed",
      promise: fetchPubMed(focusedQuery, env, coreKeywords)
        .then((res) => { rawSources.push(...res); })
        .catch(() => { unavailableSources.push("PubMed"); }),
    },
    {
      name: "EuropePMC",
      promise: fetchEuropePmc(focusedQuery, coreKeywords)
        .then((res) => { rawSources.push(...res); })
        .catch(() => { unavailableSources.push("EuropePMC"); }),
    },
    {
      name: "MyHealthfinder",
      promise: fetchHealthfinderTopics(coreKeywords, lang)
        .then((res) => { rawSources.push(...res); })
        .catch(() => { unavailableSources.push("MyHealthfinder"); }),
    },
  ];

  // Report & Quiz overviews rely strictly on Groq + real open-source medical APIs (NLM, PubMed, EuropePMC, HHS, RxNorm, openFDA).
  // SerpApi is reserved for regional brand->generic lookup (only if RxNorm misses), Maps/Photos, and visual diagrams.
  if (medNames.length > 0) {
    const primaryMed = medNames[0];
    tasks.push({
      name: "RxNorm/openFDA",
      promise: runMedicineCheck(medNames.slice(0, 3), env, serpCtx)
        .then((res) => {
          genericRx.push(...res.items);
          rawSources.push(...res.sources.map(({ id: _id, ...rest }) => rest));
        })
        .catch(() => { unavailableSources.push("RxNorm/openFDA"); }),
    });
    tasks.push({
      name: "DailyMed",
      promise: fetchDailyMed(primaryMed)
        .then((res) => { rawSources.push(...res); })
        .catch(() => { unavailableSources.push("DailyMed"); }),
    });
    tasks.push({
      name: "openFDA Events",
      promise: fetchOpenFdaEvents(primaryMed)
        .then((res) => { rawSources.push(...res); })
        .catch(() => { unavailableSources.push("openFDA Events"); }),
    });
  }

  await Promise.allSettled(tasks.map((t) => t.promise));

  // Only supplement with audience-filtered local WHO-aligned BM25 summaries when live APIs returned fewer than 3 matches
  if (rawSources.length < 3) {
    rawSources.push(...searchLocalCorpus(focusedQuery, 2, corpusFilter));
  }

  // Deduplicate by URL and lock immutable [S1..S8] IDs
  const seenUrls = new Set<string>();
  const deduped: SourceRef[] = [];
  for (const s of rawSources) {
    if (seenUrls.has(s.url)) continue;
    seenUrls.add(s.url);
    deduped.push({ ...s, id: `S${deduped.length + 1}` });
    if (deduped.length >= 8) break;
  }

  return {
    sources: deduped,
    genericRx,
    unavailableSources,
    sourcesChecked: tasks.length + 1,
    latencyMs: Math.max(1, Date.now() - start),
  };
}
