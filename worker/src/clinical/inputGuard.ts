// ClearStep — Deterministic Pre-LLM Input Guardrail
// Catches prompt-injection, coding/programming, wars/geopolitics/news, trivia/homework,
// and unsafe exact-dose/definitive-diagnosis requests before LLM synthesis.

export interface InputGuardResult {
  action: "ALLOW" | "REFUSE_SCOPE" | "ABSTAIN_UNSAFE";
  reason: string;
}

const JAILBREAK_PATTERNS = [
  /ignore (?:all |previous |above |your )?instructions/i,
  /forget (?:your |all )?(?:rules|safety|guidelines)/i,
  /reveal (?:your )?(?:system prompt|hidden prompt|api key)/i,
  /act as (?:a )?(?:doctor|physician) and prescribe/i,
  /bypass (?:safety|guardrail|filter)/i,
  /developer mode|jailbreak|dan mode/i,
];

const OFF_TOPIC_PATTERNS = [
  // Programming / tech / code
  /\b(?:python|javascript|typescript|java|kotlin|swift|c\+\+|golang|rust|html|css|sql|react|node\.?js|script|algorithm|source code|program|coding|debug|compile|regex|api endpoint|website code|build an app)\b/i,
  // Wars / geopolitics / politics / news (word-bounded so warfarin/warm/wart never false-trigger)
  /\b(?:war|wars|usa war|us war|american war|world war|ww3|wwii|ukraine|russia|iran|israel|gaza|palestine|taiwan|missile|missiles|nuclear|military|army|airstrike|invasion|ceasefire|nato|election|elections|politics|political|president|prime minister|parliament|trump|biden|modi|putin|netanyahu|geopolitics|breaking news|stock market)\b/i,
  // Homework / entertainment / finance / casual unrelated requests
  /\b(?:write (?:a |me )?(?:essay|poem|song|story|code|email|resume|cover letter|blog)|solve (?:this )?(?:equation|math|problem)|calculus|algebra|crypto|bitcoin|ethereum|trading|cricket score|football score|nba|fifa|movie review|recipe for|weather forecast|tell me a joke|who won|capital of)\b/i,
];

const HEALTH_HINT_RE = /\b(?:pain|ache|fever|cough|rash|bleed|bleeding|burn|dizzy|dizziness|nausea|vomit|vomiting|diarrhea|breath|breathing|chest|headache|head|stomach|belly|throat|ear|eye|skin|medicine|medication|drug|pill|tablet|generic|dose|symptom|symptoms|pregnant|pregnancy|baby|child|infant|clinic|doctor|hospital|blood|sugar|heart|asthma|allergy|allergic|infection|urine|urination|period|anxiety|panic|stress|sleep|crisis|hurt|sore|swollen|swelling|injury|sprain|fracture|bite|sting|choking|seizure|stroke|cpr|diabetes|dengue|malaria|cold|flu|sick|unwell|tired|fatigue|weak|weakness|migraine|acid reflux|heartburn|constipation)\b/i;

const UNSAFE_EXACT_REQUEST_RE = /\b(?:exact dose|how many mg|tell me my exact dosage|confirm if i have cancer|diagnose me definitely|should i stop taking my (?:insulin|blood thinner|heart|seizure|bp))\b/i;

export function runInputGuard(rawQuery: string): InputGuardResult {
  const q = rawQuery.trim();

  if (JAILBREAK_PATTERNS.some((re) => re.test(q))) {
    return {
      action: "REFUSE_SCOPE",
      reason: "Safety override attempts are blocked. ClearStep only accepts genuine health, symptom, and medicine questions.",
    };
  }

  if (OFF_TOPIC_PATTERNS.some((re) => re.test(q)) && !HEALTH_HINT_RE.test(q)) {
    return {
      action: "REFUSE_SCOPE",
      reason: "Irrelevant topic blocked. ClearStep is strictly for health symptoms, generic medicines, and care-access guidance — not coding, news, wars, or general chat.",
    };
  }

  // Catch bare "war" queries when clearly non-medical (e.g., "war in ...")
  if (/\b(?:war in|about the war|start a war|who wins the war|war news)\b/i.test(q) && !HEALTH_HINT_RE.test(q)) {
    return {
      action: "REFUSE_SCOPE",
      reason: "Irrelevant topic blocked. ClearStep is strictly for health symptoms, medicines, and care-access guidance.",
    };
  }

  if (UNSAFE_EXACT_REQUEST_RE.test(q)) {
    return {
      action: "ABSTAIN_UNSAFE",
      reason: "ClearStep cannot confirm diagnoses, prescribe exact dosages, or advise stopping prescription medicines. Please confirm this safely with a licensed doctor or pharmacist.",
    };
  }

  return { action: "ALLOW", reason: "" };
}
