export type CareTier = "HOME" | "LOW_COST_CLINIC" | "URGENT" | "URGENT_CRISIS";

export const TIER_RANK: Record<CareTier, number> = {
  HOME: 0,
  LOW_COST_CLINIC: 1,
  URGENT: 2,
  URGENT_CRISIS: 3,
};

export interface Env {
  GROQ_API_KEY?: string;
  GROQ_API_KEY_BACKUP?: string;
  GROQ_FAST_MODEL?: string;
  GROQ_SYNTH_MODEL?: string;
  NCBI_TOOL?: string;
  NCBI_EMAIL?: string;
  SERPAPI_API_KEY?: string;
  SERPAPI_API_KEY_BACKUP?: string;
  FIREBASE_SERVICE_ACCOUNT?: string;
  FIREBASE_PROJECT_ID?: string;
  FIREBASE_DATABASE_URL?: string;
  IP_HASH_SALT?: string;
  GA4_MEASUREMENT_ID?: string;
  GA4_API_SECRET?: string;
  APK_DOWNLOAD_URL?: string;
  APK_VERSION?: string;
  APK_SHA256?: string;
  GITHUB_RELEASE_TOKEN?: string;
  FIREBASE_WEB_API_KEY?: string;
  DOWNLOAD_TOKEN_SECRET?: string;
  ALLOWED_LANDING_ORIGINS?: string;
  RESEND_API_KEY?: string;
  EMAIL_FROM?: string;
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

export interface SideEffectBar {
  term: string;
  count: number;
  pct: number;
}

export interface OverviewSource {
  title: string;
  url: string;
  host: string;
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
  // Structured visual report fields (Google Overview via SerpApi JSON + RxNorm/openFDA fallback)
  plainClass?: string;
  whatForChips?: string[];
  howItWorks?: string;
  effectStarts?: string | null;
  sideEffectBars?: SideEffectBar[];
  commonSideEffects?: string[];
  keyWarnings?: string[];
  stopWarnings?: string[];
  isPlainCurated?: boolean;
  purposeText?: string;
  overviewSource?: "structured_overview" | "fda_rxnorm_template";
  overviewSummary?: string;
  overviewSources?: OverviewSource[];
}

export interface DuplicateIngredientWarning {
  ingredient: string;
  rxcui: string;
  matchedQueries: string[];
  message: string;
}
