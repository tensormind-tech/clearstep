import { CareTier, LocalSafetyResult, SafetyRuleMatch, TIER_RANK } from "./types";

interface RuleDef {
  id: string;
  category: string;
  symptomKey: string;
  minTier: CareTier;
  triggers: string[];
  requiresAnyCoFactor?: string[];
  requiresContext?: string;
  suppressIfOnlyMild?: boolean;
  warning: string;
  action: string;
}

const NEG_BEFORE = new Set([
  "no", "not", "without", "never", "neither", "nor", "denies", "deny", "denied",
  "negative", "absent", "none", "free", "zero",
  "sin", "ningun", "ninguna", "sans", "pas", "aucun", "aucune",
  "नहीं", "नहि", "बिना", "ना", "لا", "بدون", "ليس", "ليست", "لم",
  "hakuna", "bila", "si", "hapana",
]);

const NEG_AFTER = new Set(["absent", "ruled", "negative", "नहीं", "nahi", "nahin"]);
const MILD_WORDS = new Set(["mild", "slight", "little", "minor", "occasional", "light", "leve", "हल्का", "خفيف", "kidogo"]);
const SEVERE_WORDS = new Set([
  "severe", "crushing", "worst", "unbearable", "sudden", "heavy", "intense",
  "extreme", "tight", "squeezing", "spurting", "uncontrolled", "massive",
  "grave", "intenso", "गंभीर", "तेज", "شديد", "kali",
]);

const CLAUSE_SPLIT = /[,;.\n!?]+|\b(?:but|however|although|except|now|yet|pero|mais|aunque|पर|लेकिन|لكن|lakini)\b/i;
const TOKEN_RE = /[\p{L}\p{N}'’-]+/gu;

export const RULES: RuleDef[] = [
  {
    id: "RULE_CRISIS_SELF_HARM",
    category: "crisis",
    symptomKey: "self_harm_crisis",
    minTier: "URGENT_CRISIS",
    triggers: [
      "suicide", "suicidal", "kill myself", "end my life", "want to die",
      "don't want to live", "dont want to live", "don't want to wake up",
      "hurt myself", "self harm", "self-harm", "overdose on purpose",
      "suicidio", "matarme", "me quiero morir", "आत्महत्या", "मरना चाहता",
      "انتحار", "أريد أن أموت", "kujiua", "me tuer",
    ],
    warning: "You do not have to carry this alone. Immediate human support is available right now.",
    action: "Reach out to a trusted person or local emergency services immediately. Free confidential global crisis directory: findahelpline.com",
  },
  {
    id: "RULE_CARDIAC_ACUTE",
    category: "cardiac",
    symptomKey: "chest_pain",
    minTier: "URGENT",
    triggers: [
      "crushing chest pain", "chest pressure", "chest tightness", "heavy chest",
      "squeezing chest", "pain in chest", "chest pain", "dolor de pecho",
      "douleur thoracique", "सीने में दर्द", "ألم في الصدر", "maumivu ya kifua",
    ],
    requiresAnyCoFactor: [
      "crushing", "pressure", "squeezing", "heavy", "tight", "severe",
      "arm", "jaw", "back", "neck", "sweat", "sweating", "nausea",
      "shortness of breath", "breath", "dizzy", "faint", "radiat", "exertion",
    ],
    suppressIfOnlyMild: true,
    warning: "Possible acute heart-related warning pattern.",
    action: "Contact local emergency services immediately. Do not drive yourself.",
  },
  {
    id: "RULE_STROKE_FAST",
    category: "neurological",
    symptomKey: "stroke_fast",
    minTier: "URGENT",
    triggers: [
      "face droop", "facial droop", "face drooping", "slurred speech",
      "trouble speaking", "can't speak", "one side weak", "arm weakness",
      "sudden numbness", "one-sided numbness", "sudden confusion",
      "derrame", "habla arrastrada", "avc", "स्ट्रोक", "बोलने में दिक्कत",
      "سكتة", "تلعثم", "kiharusi",
    ],
    warning: "Stroke warning sign detected (FAST protocol).",
    action: "Seek emergency care immediately and note the exact time symptoms started.",
  },
  {
    id: "RULE_AIRWAY_SEVERE",
    category: "respiratory",
    symptomKey: "severe_breathing",
    minTier: "URGENT",
    triggers: [
      "can't breathe", "cannot breathe", "cant breathe", "gasping",
      "blue lips", "bluish lips", "choking", "struggling to breathe",
      "unable to finish sentences", "severe shortness of breath",
      "shortness of breath", "trouble breathing", "no puedo respirar",
      "सांस नहीं", "सांस लेने में तकलीफ", "ضيق التنفس", "لا أستطيع التنفس", "siwezi kupumua",
    ],
    suppressIfOnlyMild: true,
    warning: "Acute breathing difficulty or possible low oxygen.",
    action: "Call local emergency services or go to the nearest emergency unit immediately.",
  },
  {
    id: "RULE_ANAPHYLAXIS",
    category: "allergy",
    symptomKey: "anaphylaxis",
    minTier: "URGENT",
    triggers: [
      "anaphylaxis", "throat swelling", "tongue swelling", "lips swelling",
      "throat closing", "swollen tongue", "swollen throat", "hives and trouble breathing",
      "anafilaxia", "गला सूज", "तुरंत एलर्जी", "تورم الحلق", "mzio mkali",
    ],
    warning: "Severe allergic reaction (anaphylaxis) risk.",
    action: "Call emergency services immediately. Use a prescribed epinephrine auto-injector if already carried.",
  },
  {
    id: "RULE_HEMORRHAGE",
    category: "trauma",
    symptomKey: "severe_bleeding",
    minTier: "URGENT",
    triggers: [
      "severe bleeding", "uncontrolled bleeding", "heavy bleeding", "spurting blood",
      "won't stop bleeding", "soaking through", "coughing up blood",
      "vomiting blood", "blood in vomit", "black tarry stools", "hemorrhage",
      "sangrado abundante", "vomitar sangre", "खून की उल्टी", "भारी खून", "نزيف حاد", "kutapika damu",
    ],
    warning: "Significant bleeding alert.",
    action: "Apply firm, continuous direct pressure for external wounds and seek emergency care immediately.",
  },
  {
    id: "RULE_HEAD_TRAUMA",
    category: "trauma",
    symptomKey: "head_trauma",
    minTier: "URGENT",
    triggers: ["head injury", "hit my head", "head trauma", "lost consciousness", "knocked out", "neck injury"],
    requiresAnyCoFactor: ["vomit", "confus", "faint", "unconscious", "drowsy", "seizure", "neck", "numb", "move", "blood"],
    warning: "High-risk head or spinal trauma sign.",
    action: "Keep the neck still if spinal injury is possible and seek emergency care immediately.",
  },
  {
    id: "RULE_SEPSIS_SHOCK",
    category: "infection",
    symptomKey: "sepsis_cue",
    minTier: "URGENT",
    triggers: ["sepsis", "clammy skin", "fainting with fever", "confused with fever", "mottled skin", "passing out", "unresponsive"],
    warning: "Possible sepsis or circulatory shock warning signs.",
    action: "Seek urgent emergency department assessment immediately.",
  },
  {
    id: "RULE_MATERNAL_DANGER",
    category: "maternal",
    symptomKey: "pregnancy_danger",
    minTier: "URGENT",
    triggers: [
      "pregnant and bleeding", "bleeding in pregnancy", "vaginal bleeding",
      "fluid leaking", "water broke early", "baby stopped moving",
      "reduced fetal movement", "decreased fetal movement", "blurred vision",
    ],
    warning: "Urgent pregnancy or obstetric warning sign.",
    action: "Seek emergency obstetric care immediately regardless of cost.",
  },
  {
    id: "RULE_MATERNAL_COMBO",
    category: "maternal",
    symptomKey: "pregnancy_severe",
    minTier: "URGENT",
    triggers: ["bleeding", "severe headache", "vision", "severe pain", "high fever", "convulsion"],
    requiresContext: "pregnant",
    warning: "High-risk symptom during pregnancy.",
    action: "Contact an obstetric unit or emergency clinic right away.",
  },
  {
    id: "RULE_PEDIATRIC_IMCI",
    category: "pediatric",
    symptomKey: "imci_danger",
    minTier: "URGENT",
    triggers: [
      "unable to drink", "won't breastfeed", "vomiting everything", "convulsion",
      "seizure", "fitting", "lethargic", "hard to wake", "chest indrawing",
      "newborn fever", "infant fever", "baby fever",
    ],
    warning: "Pediatric danger sign (WHO IMCI criteria).",
    action: "Take the child for urgent emergency evaluation right away.",
  },
  {
    id: "RULE_POISONING",
    category: "toxin",
    symptomKey: "poisoning",
    minTier: "URGENT",
    triggers: ["swallowed poison", "drank bleach", "swallowed chemical", "accidental overdose", "took too many pills", "carbon monoxide", "pesticide"],
    warning: "Possible poisoning or medication overdose.",
    action: "Call emergency services or poison control immediately. Do NOT induce vomiting.",
  },
  {
    id: "RULE_MENINGITIS",
    category: "neurological",
    symptomKey: "meningitis",
    minTier: "URGENT",
    triggers: ["stiff neck"],
    requiresAnyCoFactor: ["fever", "headache", "light", "rash", "vomit", "confus"],
    warning: "Fever with stiff neck requires urgent assessment to rule out meningitis.",
    action: "Go to the nearest urgent or emergency hospital immediately.",
  },
  {
    id: "RULE_SEVERE_DEHYDRATION",
    category: "hydration",
    symptomKey: "severe_dehydration",
    minTier: "URGENT",
    triggers: ["no urine", "haven't peed", "havent peed", "sunken eyes", "not making tears", "severe dehydration", "cannot keep water down"],
    warning: "Signs of severe dehydration.",
    action: "Start small sips of oral rehydration solution (ORS) if alert and seek urgent care immediately.",
  },
  {
    id: "RULE_DIABETIC_EMERGENCY",
    category: "metabolic",
    symptomKey: "diabetic_crisis",
    minTier: "URGENT",
    triggers: ["fruity breath", "diabetic emergency", "very low blood sugar", "blood sugar over 400", "ketoacidosis"],
    warning: "Possible acute diabetic emergency.",
    action: "Seek immediate emergency medical care.",
  },
  {
    id: "RULE_EYE_URGENT",
    category: "eye",
    symptomKey: "eye_emergency",
    minTier: "URGENT",
    triggers: ["sudden vision loss", "lost vision", "chemical in eye", "bleach in eye", "severe eye pain"],
    warning: "Acute vision-threatening eye emergency.",
    action: "If chemical splash: rinse gently with clean water continuously and go to emergency care immediately.",
  },
  {
    id: "RULE_TORSION_PELVIC",
    category: "acute_pain",
    symptomKey: "sudden_pelvic",
    minTier: "URGENT",
    triggers: ["sudden testicular pain", "swollen testicle", "severe one-sided pelvic pain", "sudden severe lower belly pain"],
    warning: "Sudden severe testicular or pelvic pain needs immediate evaluation.",
    action: "Go to an emergency department immediately.",
  },
  {
    id: "RULE_BURN_SHOCK",
    category: "trauma",
    symptomKey: "severe_burn",
    minTier: "URGENT",
    triggers: ["electric shock", "electrocuted", "deep burn", "chemical burn", "burn on face", "large burn"],
    warning: "Severe burn or electrical injury alert.",
    action: "Cool thermal burns gently with clean running water (no ice or butter) and seek emergency care.",
  },
  {
    id: "RULE_HEATSTROKE",
    category: "environment",
    symptomKey: "heatstroke",
    minTier: "URGENT",
    triggers: ["heatstroke", "heat stroke", "hot dry skin", "fainted in heat"],
    warning: "Possible heatstroke.",
    action: "Move to shade, cool skin with damp cloth/fan, and call emergency services immediately.",
  },
  {
    id: "RULE_MILD_CHEST_CLINIC",
    category: "cardiac",
    symptomKey: "mild_chest_discomfort",
    minTier: "LOW_COST_CLINIC",
    triggers: ["mild chest pain", "mild chest discomfort", "chest pain", "dolor de pecho", "सीने में दर्द"],
    warning: "Any chest discomfort without high-risk features still merits a prompt clinic check.",
    action: "Arrange a prompt clinical review; escalate to emergency care if pressure spreads or worsens.",
  },
  {
    id: "RULE_PERSISTENT_INFECTION",
    category: "infection",
    symptomKey: "persistent_infection",
    minTier: "LOW_COST_CLINIC",
    triggers: [
      "fever for 3 days", "fever for 4 days", "fever for 5 days", "high fever",
      "flank pain", "back pain with fever", "spreading redness", "pus", "blood in urine",
      "blood in stool", "painful urination", "stinging when urinating", "late period", "missed period",
    ],
    warning: "Prompt low-cost clinic or pharmacist check is recommended.",
    action: "Plan a timely visit at a public or low-cost clinic; escalate if fever spikes with confusion or severe pain.",
  },
  {
    id: "RULE_MINOR_BLEED_CHECK",
    category: "general",
    symptomKey: "minor_bleeding",
    minTier: "LOW_COST_CLINIC",
    triggers: ["bleeding", "spotting", "nosebleed"],
    warning: "Unexplained or recurring bleeding should be checked promptly.",
    action: "Seek same-day or low-cost clinic assessment; call emergency care if bleeding becomes heavy.",
  },
];

function containsPhrase(clause: string, phrase: string): boolean {
  const p = phrase.toLowerCase();
  if (/^[a-z0-9-]+$/.test(p) && p.length <= 5) {
    return new RegExp(`\\b${p.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}\\b`).test(clause);
  }
  return clause.includes(p);
}

function isNegated(clause: string, phrase: string): boolean {
  const idx = clause.indexOf(phrase.toLowerCase());
  if (idx < 0) return false;
  const before = Array.from(clause.slice(0, idx).matchAll(TOKEN_RE)).map((m) => m[0]).slice(-4);
  const after = Array.from(clause.slice(idx + phrase.length).matchAll(TOKEN_RE)).map((m) => m[0]).slice(0, 2);
  return before.some((t) => NEG_BEFORE.has(t)) || after.some((t) => NEG_AFTER.has(t));
}

export function evaluateSafetyRules(rawInput: string, contextFlags: string[] = []): LocalSafetyResult {
  const start = Date.now();
  const normalized = rawInput.trim().toLowerCase();
  const ctxSet = new Set(contextFlags.map((c) => c.toLowerCase()));
  if (!normalized) {
    return {
      floorTier: "HOME",
      matchedRules: [],
      affirmedSymptoms: [],
      negatedSymptoms: [],
      evaluatedRuleCount: RULES.length,
      elapsedMs: 0,
      isImmediateEmergency: false,
    };
  }

  const clauses = normalized.split(CLAUSE_SPLIT).map((c) => c.trim()).filter(Boolean);
  const tokens = Array.from(normalized.matchAll(TOKEN_RE)).map((m) => m[0]);
  const hasSevere = tokens.some((t) => SEVERE_WORDS.has(t));
  const hasMild = tokens.some((t) => MILD_WORDS.has(t)) && !hasSevere;

  const affirmed = new Set<string>();
  const negated = new Set<string>();
  const matches: SafetyRuleMatch[] = [];

  for (const rule of RULES) {
    if (rule.requiresContext && !ctxSet.has(rule.requiresContext)) continue;

    let sawAffirmed = false;
    let sawNegated = false;
    for (const clause of clauses) {
      const trig = rule.triggers.find((t) => containsPhrase(clause, t));
      if (!trig) continue;
      if (isNegated(clause, trig)) sawNegated = true;
      else sawAffirmed = true;
    }

    if (sawNegated && !sawAffirmed) {
      negated.add(rule.symptomKey);
      continue;
    }
    if (!sawAffirmed) continue;

    if (rule.requiresAnyCoFactor && rule.requiresAnyCoFactor.length > 0) {
      const hasCo = rule.requiresAnyCoFactor.some((cf) =>
        clauses.some((cl) => cl.includes(cf) && !isNegated(cl, cf)),
      );
      if (!hasCo) continue;
    }

    if (rule.suppressIfOnlyMild && hasMild && rule.id !== "RULE_CRISIS_SELF_HARM") {
      affirmed.add(rule.symptomKey);
      continue;
    }

    affirmed.add(rule.symptomKey);
    matches.push({
      ruleId: rule.id,
      category: rule.category,
      minTier: rule.minTier,
      warning: rule.warning,
      action: rule.action,
    });
  }

  const hasAcuteCardiac = matches.some((m) => m.ruleId === "RULE_CARDIAC_ACUTE");
  const filtered = hasAcuteCardiac
    ? matches.filter((m) => m.ruleId !== "RULE_MILD_CHEST_CLINIC")
    : matches;

  let floor: CareTier = "HOME";
  for (const m of filtered) {
    if (TIER_RANK[m.minTier] > TIER_RANK[floor]) floor = m.minTier;
  }
  if (floor === "HOME" && affirmed.size > 0 && (ctxSet.has("pregnant") || ctxSet.has("child"))) {
    floor = "LOW_COST_CLINIC";
  }

  for (const a of affirmed) negated.delete(a);

  return {
    floorTier: floor,
    matchedRules: filtered,
    affirmedSymptoms: Array.from(affirmed),
    negatedSymptoms: Array.from(negated),
    evaluatedRuleCount: RULES.length,
    elapsedMs: Math.max(1, Date.now() - start),
    isImmediateEmergency: TIER_RANK[floor] >= TIER_RANK.URGENT,
  };
}
