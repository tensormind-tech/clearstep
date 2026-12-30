export type CareTier = "HOME" | "LOW_COST_CLINIC" | "URGENT" | "URGENT_CRISIS";

export const TIER_RANK: Record<CareTier, number> = {
  HOME: 0,
  LOW_COST_CLINIC: 1,
  URGENT: 2,
  URGENT_CRISIS: 3,
};

export interface Env {
  GROQ_API_KEY?: string;
  GROQ_FAST_MODEL?: string;
  GROQ_SYNTH_MODEL?: string;
  NCBI_TOOL?: string;
  NCBI_EMAIL?: string;
  SERPAPI_API_KEY?: string;
  FIREBASE_SERVICE_ACCOUNT?: string;
  FIREBASE_PROJECT_ID?: string;
  FIREBASE_DATABASE_URL?: string;
  IP_HASH_SALT?: string;
  GA4_MEASUREMENT_ID?: string;
  GA4_API_SECRET?: string;
  APK_DOWNLOAD_URL?: string;
  APK_VERSION?: string;
  APK_SHA256?: string;
}

export interface SerpQuotaMeta {
  configured: boolean;
  allowed: boolean;
  reason: "ok" | "cooldown" | "monthly_limit" | "not_configured" | "cache_hit" | "loop_guard";
  usedLive: boolean;
  cacheHit: boolean;
  exempt?: boolean;
  monthKey: string;
  monthUsed: number;
  monthLimit: number;
  burstUsed: number;
  burstLimit: number;
  cooldownUntilMs: number | null;
  retryAfterSec: number;
}

export interface SafetyRuleMatch {
  ruleId: string;
  category: string;
  minTier: CareTier;
  warning: string;
  action: string;
}

export interface LocalSafetyResult {
  floorTier: CareTier;
  matchedRules: SafetyRuleMatch[];
  affirmedSymptoms: string[];
  negatedSymptoms: string[];
  evaluatedRuleCount: number;
  elapsedMs: number;
  isImmediateEmergency: boolean;
}

export interface SourceRef {
  id: string;
  organization: string;
  title: string;
  excerpt: string;
  url: string;
  status: string;
  isOffline: boolean;
}

export interface StageTrace {
  stage: string;
  label: string;
  status: string;
  detail: string;
  latencyMs: number;
}

export interface GenericRxItem {
  queryName: string;
  genericName: string;
  rxcui: string | null;
  drugClass: string;
  warnings: string[];
  boxedWarning: string | null;
  labelVerified: boolean;
  sourceUrl: string;
  status: string;
}

export interface DuplicateIngredientWarning {
  ingredient: string;
  rxcui: string;
  matchedQueries: string[];
  message: string;
}
