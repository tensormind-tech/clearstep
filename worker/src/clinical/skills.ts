// ClearStep — Evidence-Based Clinical Skills & Demographic Safety Shields
// Original TypeScript protocol matcher distilled from public clinical guidelines
// (HEART, SNOOP4/FAST, CRB-65, Centor, Alvarado, qSOFA, Cauda Equina, NIAID, Reye's Syndrome).

import { CanonicalIntake } from "./normalizer";

export interface MatchedProtocol {
  id: string;
  badge: string;
  promptRule: string;
  mandatoryAlert?: string;
}

export interface ProfileHints {
  age?: number;
  gender?: string;
  countryName?: string;
  emergencyNumber?: string;
  accessHint?: string;
}

export function matchClinicalProtocols(
  intake: CanonicalIntake,
  rawQuery: string,
  contextFlags: string[],
  profile?: ProfileHints,
): {
  protocols: MatchedProtocol[];
  mandatoryAlerts: string[];
  promptBlock: string;
} {
  const sym = new Set(intake.symptoms);
  const ctx = new Set(contextFlags.map((c) => c.toLowerCase()));
  const lower = rawQuery.toLowerCase();
  const protocols: MatchedProtocol[] = [];

  if (sym.has("chest_pain")) {
    protocols.push({
      id: "PROTO_ACS_HEART",
      badge: "Cardiac ACS / HEART Rule-Out",
      promptRule:
        "Screen for tearing back pain (aortic dissection) and atypical cardiac equivalents (nausea, cold sweat, shortness of breath, jaw/arm pain). Recommend urgent ECG assessment if any high-risk feature exists; advise not driving self.",
    });
  }

  if (sym.has("headache") || sym.has("stroke_cue") || sym.has("stiff_neck")) {
    protocols.push({
      id: "PROTO_SNOOP4_FAST",
      badge: "SNOOP4 / FAST Stroke Screen",
      promptRule:
        "Check sudden thunderclap onset, fever with stiff neck/photophobia (meningitis), or FAST stroke signs (face droop, arm drift, speech change). Record exact symptom onset time for urgent transfer.",
    });
  }

  if (sym.has("shortness_of_breath") || sym.has("wheezing")) {
    protocols.push({
      id: "PROTO_RESP_CRB65",
      badge: "Acute Breathing / CRB-65",
      promptRule:
        "Screen for trouble finishing sentences, bluish lips, stridor, or confusion. Remind users to sit upright and follow any existing clinician-prescribed asthma action plan.",
    });
  }

  if (sym.has("sore_throat") && !sym.has("shortness_of_breath")) {
    protocols.push({
      id: "PROTO_CENTOR",
      badge: "Centor Antibiotic Stewardship",
      promptRule:
        "Apply Centor stewardship: mild viral sore throats do not need antibiotics (avoid unnecessary cost). Flag drooling, muffled voice, or trouble opening mouth as urgent abscess/epiglottitis signs.",
    });
  }

  if (sym.has("abdominal_pain") || sym.has("gi_bleed")) {
    const isSevereOrBleed = sym.has("gi_bleed") || intake.severity === "severe" || lower.includes("lower right");
    protocols.push({
      id: "PROTO_ACUTE_ABDOMEN",
      badge: "Abdomen & NPO Safety",
      promptRule:
        "Screen for lower-right pain (appendicitis), black/tarry stools, or vomiting blood. Avoid NSAIDs in GI pain/bleeding; if surgical pain is suspected, advise nothing by mouth (NPO) until evaluated.",
      mandatoryAlert: isSevereOrBleed
        ? "Avoid NSAID pain relievers (like ibuprofen/aspirin) until a clinician rules out ulcer or bleeding."
        : undefined,
    });
  }

  if (sym.has("fever") || lower.includes("dengue") || lower.includes("malaria")) {
    const isVector = lower.includes("dengue") || lower.includes("platelets") || lower.includes("malaria");
    protocols.push({
      id: "PROTO_SEPSIS_QSOFA",
      badge: isVector ? "Sepsis qSOFA & Dengue Guard" : "Sepsis qSOFA Check",
      promptRule:
        "Watch for qSOFA sepsis signs (rapid breathing, confusion, faint/low BP). In suspected dengue/mosquito-borne fever, strictly avoid aspirin and NSAIDs due to bleeding risk and monitor warning signs (persistent vomiting, mucosal bleed, belly pain).",
      mandatoryAlert: isVector
        ? "Avoid aspirin and NSAIDs in suspected dengue — ask a clinician about safe fever relief."
        : undefined,
    });
  }

  if (sym.has("diabetes")) {
    protocols.push({
      id: "PROTO_DIABETES_DKA",
      badge: "Glycemic / DKA Safety",
      promptRule:
        "Flag shaky/sweaty confusion as urgent low-sugar check (15g fast sugar only if fully awake). Flag fruity breath, deep rapid breathing, or vomiting as possible DKA emergency. Never advise stopping prescribed insulin during illness.",
    });
  }

  if (sym.has("back_pain") || sym.has("joint_injury")) {
    protocols.push({
      id: "PROTO_MSK_OTTAWA",
      badge: "Cauda Equina & Ottawa Rules",
      promptRule:
        "Screen back pain for groin numbness or sudden bladder/bowel loss (Cauda Equina surgical emergency). For mild ankle/knee sprains without bone tenderness or inability to bear 4 steps, mention supportive care rather than automatic expensive imaging.",
    });
  }

  if (sym.has("urinary") || sym.has("pelvic_testicular")) {
    protocols.push({
      id: "PROTO_GU_TORSION",
      badge: "Renal / Torsion Screen",
      promptRule:
        "Flag sudden severe testicular pain (time-critical torsion), inability to urinate, or kidney-stone pain WITH fever as immediate emergencies.",
    });
  }

  if (sym.has("anaphylaxis")) {
    protocols.push({
      id: "PROTO_ANAPHYLAXIS",
      badge: "Anaphylaxis Airway Guard",
      promptRule:
        "State clearly that antihistamines must never replace or delay prescribed epinephrine for airway/lip/tongue swelling or wheezing. Advise emergency care immediately.",
    });
  }

  // Demographic & contextual safety shields
  const age = typeof profile?.age === "number" && Number.isFinite(profile.age) ? profile.age : undefined;
  const genderLower = (profile?.gender ?? "").trim().toLowerCase();

  if (
    ctx.has("child") ||
    (age !== undefined && age < 18) ||
    /\b(my child|my baby|infant|toddler|newborn|year[- ]old|son|daughter)\b/.test(lower)
  ) {
    protocols.push({
      id: "SHIELD_PEDIATRIC",
      badge: "Pediatric Aspirin Shield",
      promptRule:
        "PEDIATRIC SAFETY: NEVER suggest aspirin or bismuth subsalicylate for anyone under 19 (fatal Reye's Syndrome risk). Any fever >=38°C in an infant under 3 months is an immediate emergency. Watch wet diapers/tears for dehydration.",
      mandatoryAlert:
        "Pediatric safety: Never give aspirin or salicylates (e.g., bismuth subsalicylate) to children or teens due to Reye's Syndrome risk.",
    });
  }

  if (
    (age !== undefined && age >= 65) ||
    (/\b(elderly|senior|grandma|grandpa|mother|father|7[0-9]|8[0-9]|9[0-9])\s*(?:years?|yo|yr)?\b/.test(lower) &&
      /\b(elderly|senior|grandma|grandpa|7[0-9]\s*(?:yo|yr|years)|8[0-9]\s*(?:yo|yr|years))\b/.test(lower))
  ) {
    protocols.push({
      id: "SHIELD_GERIATRIC",
      badge: "Geriatric Atypical Shield",
      promptRule:
        "GERIATRIC SAFETY: Older adults often show atypical symptoms (e.g., silent heart attack as fatigue/confusion/nausea; infection as delirium or falls without high fever). Flag caution with sedating antihistamines and high-dose NSAIDs.",
    });
  }

  if (ctx.has("pregnant")) {
    protocols.push({
      id: "SHIELD_PREGNANCY",
      badge: "Pregnancy Safety Shield",
      promptRule:
        "PREGNANCY SAFETY: Screen pelvic/one-sided pain or bleeding for ectopic pregnancy urgency. After 20 weeks, flag severe headache, vision spots, sudden swelling, or reduced fetal movement as urgent preeclampsia/obstetric checks. Avoid NSAIDs in pregnancy.",
      mandatoryAlert:
        "Pregnancy safety: Confirm any medicine or pain reliever with your obstetric clinician or pharmacist before taking it.",
    });
  } else if (
    genderLower === "female" &&
    (age === undefined || (age >= 12 && age <= 55)) &&
    (sym.has("abdominal_pain") || sym.has("pelvic_testicular") || sym.has("headache") || sym.has("urinary") || lower.includes("nausea") || lower.includes("dizzy") || lower.includes("missed period"))
  ) {
    protocols.push({
      id: "SHIELD_REPRO_CONTEXT",
      badge: "Age & Sex Safety Check",
      promptRule:
        "FEMALE REPRODUCTIVE CONTEXT: Consider whether pregnancy or gynecologic causes could matter for these symptoms and remind the user to confirm medicine safety with a clinician/pharmacist if pregnancy is possible.",
    });
  }

  if (profile?.accessHint) {
    protocols.push({
      id: "SHIELD_REGION_ACCESS",
      badge: `${profile.countryName || "Regional"} Access Context`,
      promptRule: `LOCAL CARE NAVIGATION: ${profile.accessHint}`,
    });
  }

  if (sym.has("blood_thinner")) {
    protocols.push({
      id: "SHIELD_ANTICOAG",
      badge: "Blood-Thinner Interaction Guard",
      promptRule:
        "ANTICOAGULANT SAFETY: Flag elevated bleeding risk and warn strictly against OTC NSAIDs (ibuprofen/naproxen/aspirin) without prescriber approval.",
      mandatoryAlert:
        "Blood-thinner safety: Avoid over-the-counter NSAIDs (ibuprofen, naproxen) unless approved by your prescriber.",
    });
  }

  if (ctx.has("tight_budget") || ctx.has("low_data")) {
    protocols.push({
      id: "SHIELD_EQUITY",
      badge: "Cost-Aware Access",
      promptRule:
        "Prioritize safe low-cost steps (ORS, rest, generic equivalents, public clinic programs) and concise pharmacist questions that prevent unnecessary spend without ever discouraging urgent care.",
    });
  }

  const mandatoryAlerts = Array.from(
    new Set(protocols.map((p) => p.mandatoryAlert).filter((a): a is string => Boolean(a))),
  );

  const promptBlock =
    protocols.length === 0
      ? "Apply standard calm triage: rule out urgent signs first, cite only verified sources, avoid definitive diagnosis or exact dosing."
      : [
          "ACTIVE CLINICAL DECISION PROTOCOLS & SAFETY SHIELDS (follow strictly):",
          ...protocols.map((p, i) => `${i + 1}. [${p.badge}] ${p.promptRule}`),
        ].join("\n");

  return { protocols, mandatoryAlerts, promptBlock };
}
