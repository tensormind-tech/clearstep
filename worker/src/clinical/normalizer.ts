// ClearStep — Negation-aware canonical symptom normalizer (zero-PII hash only)

const SYMPTOM_LEXICON: Array<{ id: string; terms: string[] }> = [
  { id: "chest_pain", terms: ["chest pain", "chest tightness", "chest pressure", "heavy chest", "squeezing chest", "angina"] },
  { id: "shortness_of_breath", terms: ["shortness of breath", "breathless", "difficulty breathing", "hard to breathe", "dyspnea", "can't breathe", "gasping"] },
  { id: "wheezing", terms: ["wheezing", "wheeze", "stridor"] },
  { id: "headache", terms: ["headache", "head pain", "migraine", "thunderclap", "worst headache"] },
  { id: "stiff_neck", terms: ["stiff neck", "neck stiffness", "nuchal rigidity"] },
  { id: "stroke_cue", terms: ["face droop", "facial droop", "slurred speech", "trouble speaking", "arm weakness", "one side weak"] },
  { id: "confusion", terms: ["confusion", "confused", "disoriented", "delirium", "hard to wake"] },
  { id: "fever", terms: ["fever", "high temperature", "chills", "rigors", "dengue", "malaria"] },
  { id: "cough", terms: ["cough", "coughing", "coughing blood", "hemoptysis"] },
  { id: "sore_throat", terms: ["sore throat", "throat pain", "tonsils", "tonsil", "painful swallowing", "pharyngitis", "drooling"] },
  { id: "reflux", terms: ["heartburn", "acid reflux", "gerd", "sour burning", "indigestion"] },
  { id: "abdominal_pain", terms: ["abdominal pain", "stomach pain", "belly pain", "stomach cramps", "lower right"] },
  { id: "nausea_vomiting", terms: ["nausea", "vomiting", "vomit", "throwing up", "vomiting blood"] },
  { id: "diarrhea", terms: ["diarrhea", "loose motion", "watery stool"] },
  { id: "gi_bleed", terms: ["black stool", "tarry stool", "melena", "vomiting blood", "coffee ground", "blood in stool"] },
  { id: "bleeding", terms: ["bleeding", "blood loss", "hemorrhage", "blood in urine", "hematuria"] },
  { id: "anaphylaxis", terms: ["anaphylaxis", "swollen lips", "swollen tongue", "throat closing", "throat swelling", "hives"] },
  { id: "rash", terms: ["rash", "skin spots", "purple spots", "blisters", "skin burn", "scald", "thermal burn"] },
  { id: "diabetes", terms: ["diabetes", "diabetic", "blood sugar", "glucose", "insulin", "metformin", "fruity breath"] },
  { id: "back_pain", terms: ["back pain", "lower back", "spine", "saddle numbness", "incontinence"] },
  { id: "joint_injury", terms: ["sprain", "twisted ankle", "fracture", "broken bone", "swollen joint", "knee pain"] },
  { id: "urinary", terms: ["burning urination", "painful urination", "dysuria", "flank pain", "kidney pain", "kidney stone", "cannot urinate"] },
  { id: "pelvic_testicular", terms: ["pelvic pain", "testicular pain", "testicle pain", "groin bulge", "ovarian", "vaginal bleeding"] },
  { id: "eye_urgent", terms: ["vision loss", "blurred vision", "chemical in eye", "severe eye pain"] },
  { id: "heat_cold", terms: ["heatstroke", "heat stroke", "sunstroke", "hypothermia", "frostbite"] },
  { id: "blood_thinner", terms: ["warfarin", "apixaban", "rivaroxaban", "eliquis", "xarelto", "clopidogrel", "blood thinner"] },
];

const NEG_TOKENS = new Set([
  "no", "not", "without", "never", "denies", "denied", "negative", "absent", "none",
  "sin", "sans", "pas", "नहीं", "बिना", "لا", "بدون", "hakuna", "bila",
]);

const CLAUSE_RE = /[,;.\n!?]+|\b(?:but|however|although|except|pero|mais|पर|लेकिन|لكن|lakini)\b/i;

export interface CanonicalIntake {
  symptoms: string[];
  severity: "mild" | "moderate" | "severe";
  duration: "acute" | "subacute" | "chronic" | "unknown";
  canonicalHash: string;
}

function fnv1a64(input: string): string {
  let h1 = 0x811c9dc5;
  let h2 = 0x01000193;
  for (let i = 0; i < input.length; i++) {
    const c = input.charCodeAt(i);
    h1 = Math.imul(h1 ^ c, 16777619);
    h2 = Math.imul(h2 ^ c, 16777619);
  }
  return `sym_${(h1 >>> 0).toString(16).padStart(8, "0")}${(h2 >>> 0).toString(16).padStart(8, "0")}`;
}

export function normalizeSymptoms(rawText: string, negatedFromRules: string[] = []): CanonicalIntake {
  const lower = rawText.trim().toLowerCase();
  const clauses = lower.split(CLAUSE_RE).map((c) => c.trim()).filter(Boolean);
  const matched = new Set<string>();
  const negSet = new Set(negatedFromRules.map((s) => s.toLowerCase()));

  for (const entry of SYMPTOM_LEXICON) {
    if (negSet.has(entry.id)) continue;
    let foundAffirmed = false;
    for (const clause of clauses) {
      const hit = entry.terms.find((t) => clause.includes(t));
      if (!hit) continue;
      const idx = clause.indexOf(hit);
      const beforeTokens = clause.slice(0, idx).split(/\s+/).filter(Boolean).slice(-3);
      if (beforeTokens.some((tok) => NEG_TOKENS.has(tok))) continue;
      foundAffirmed = true;
      break;
    }
    if (foundAffirmed) matched.add(entry.id);
  }

  let severity: "mild" | "moderate" | "severe" = "moderate";
  if (/\b(severe|crushing|worst|excruciating|unbearable|intense|extreme|sudden)\b/.test(lower)) {
    severity = "severe";
  } else if (/\b(mild|slight|minor|light|little|occasional)\b/.test(lower)) {
    severity = "mild";
  }

  let duration: "acute" | "subacute" | "chronic" | "unknown" = "unknown";
  if (/\b(today|sudden|hours?|just started|tonight|this morning)\b/.test(lower)) {
    duration = "acute";
  } else if (/\b(days?|week)\b/.test(lower)) {
    duration = "subacute";
  } else if (/\b(months?|years?|chronic|recurring|always)\b/.test(lower)) {
    duration = "chronic";
  }

  const symptoms = Array.from(matched).sort();
  const payload = JSON.stringify({ symptoms, severity, duration });
  return {
    symptoms,
    severity,
    duration,
    canonicalHash: fnv1a64(payload),
  };
}
