import corpusData from "../data/who-corpus.json";
import { SourceRef } from "../types";

interface CorpusEntry {
  id: string;
  title: string;
  tags: string[];
  summary: string;
  urgentFlags: string[];
  safeSteps: string[];
  sourceOrg: string;
  sourceUrl: string;
}

const STOP = new Set([
  "the", "and", "for", "with", "that", "this", "from", "have", "your", "just",
  "are", "was", "not", "but", "you", "can", "when", "what", "about", "after",
  "acid", "burning", "sour", "mild", "spicy", "meal", "meals", "food", "pain",
  "feel", "feeling", "days", "day", "week", "very", "little", "some", "chest",
]);

function tokenize(text: string): string[] {
  return Array.from(text.toLowerCase().matchAll(/[\p{L}\p{N}]+/gu))
    .map((m) => m[0])
    .filter((t) => t.length > 2 && !STOP.has(t));
}

const ENTRIES = corpusData as CorpusEntry[];
const DOC_TOKENS = ENTRIES.map((e) =>
  tokenize(`${e.title} ${e.title} ${e.tags.join(" ")} ${e.summary} ${e.urgentFlags.join(" ")}`),
);
const AVG_DL = DOC_TOKENS.reduce((acc, d) => acc + d.length, 0) / Math.max(1, DOC_TOKENS.length);

export interface CorpusFilterOptions {
  excludePregnancy?: boolean;
  excludePediatric?: boolean;
}

export function searchLocalCorpus(
  query: string,
  limit = 2,
  filter: CorpusFilterOptions = {},
): Array<Omit<SourceRef, "id">> {
  const qTokens = Array.from(new Set(tokenize(query)));
  if (qTokens.length === 0) return [];

  const n = ENTRIES.length;
  const k1 = 1.5;
  const b = 0.75;

  const scored = ENTRIES.map((entry, idx) => {
    if (filter.excludePregnancy && entry.id === "who-pregnancy-flags") {
      return { entry, score: 0 };
    }
    if (filter.excludePediatric && entry.id === "who-pediatric-imci") {
      return { entry, score: 0 };
    }
    const tokens = DOC_TOKENS[idx];
    const tfMap = new Map<string, number>();
    for (const t of tokens) tfMap.set(t, (tfMap.get(t) ?? 0) + 1);
    let score = 0;
    for (const term of qTokens) {
      const tf = tfMap.get(term) ?? 0;
      if (tf === 0) continue;
      const df = DOC_TOKENS.filter((d) => d.includes(term)).length;
      const idf = Math.log((n - df + 0.5) / (df + 0.5) + 1);
      score += idf * ((tf * (k1 + 1)) / (tf + k1 * (1 - b + b * (tokens.length / Math.max(1, AVG_DL)))));
    }
    return { entry, score };
  });

  return scored
    .filter((s) => s.score > 1.4)
    .sort((a, b) => b.score - a.score)
    .slice(0, limit)
    .map(({ entry }) => ({
      organization: entry.sourceOrg,
      title: entry.title,
      excerpt: `${entry.summary} ${entry.safeSteps.slice(0, 2).join(" ")}`.slice(0, 420),
      url: entry.sourceUrl,
      status: "LOCAL",
      isOffline: true,
    }));
}
