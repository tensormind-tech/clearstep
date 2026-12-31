export interface PlainDrugProfile {
  plainClass: string;
  whatForChips: string[];
  howItWorks: string;
  effectStarts: string;
  keyWarnings: string[];
  stopWarnings: string[];
}

// International (INN / regional brand) -> standardized USAN/RxNorm generic name
const INTERNATIONAL_ALIASES: Array<[RegExp, string]> = [
  [/\b(?:paracetamol|dolo[\s-]*\d*|crocin|calpol|panadol|metacin|tylenol|saridon)\b/i, "acetaminophen"],
  [/\b(?:brufen|combiflam|advil|motrin|nurofen)\b/i, "ibuprofen"],
  [/\b(?:pantocid|pantop|pan[\s-]*\d*|pan[\s-]*d)\b/i, "pantoprazole"],
  [/\b(?:levocet|xyzal)\b/i, "levocetirizine"],
  [/\b(?:augmentin|moxikind[\s-]*cv|clavam)\b/i, "amoxicillin"],
  [/\b(?:zerodol|hifenac)\b/i, "aceclofenac"],
  [/\b(?:meftal[\s-]*spas|meftal)\b/i, "mefenamic acid"],
  [/\b(?:shelcal)\b/i, "calcium carbonate"],
  [/\b(?:electral)\b/i, "oral rehydration salts"],
  [/\b(?:salbutamol|ventolin|asthalin)\b/i, "albuterol"],
  [/\b(?:adrenaline|epipen)\b/i, "epinephrine"],
  [/\b(?:lignocaine)\b/i, "lidocaine"],
  [/\b(?:frusemide|lasix)\b/i, "furosemide"],
  [/\b(?:disprin|ecosprin|bayer)\b/i, "aspirin"],
  [/\b(?:aleve)\b/i, "naproxen"],
  [/\b(?:zyrtec|cetzine|okacet)\b/i, "cetirizine"],
  [/\b(?:claritin|lorfast)\b/i, "loratadine"],
  [/\b(?:allegra)\b/i, "fexofenadine"],
  [/\b(?:benadryl)\b/i, "diphenhydramine"],
  [/\b(?:prilosec|omez)\b/i, "omeprazole"],
  [/\b(?:pepcid)\b/i, "famotidine"],
  [/\b(?:imodium)\b/i, "loperamide"],
  [/\b(?:mucinex)\b/i, "guaifenesin"],
  [/\b(?:robitussin)\b/i, "dextromethorphan"],
  [/\b(?:sudafed)\b/i, "pseudoephedrine"],
  [/\b(?:tums)\b/i, "calcium carbonate"],
  [/\b(?:pepto[\s-]*bismol)\b/i, "bismuth subsalicylate"],
  [/\b(?:glycomet|glucophage)\b/i, "metformin"],
  [/\b(?:mox|amoxil)\b/i, "amoxicillin"],
  [/\b(?:azithral|zithromax)\b/i, "azithromycin"],
];

export function normalizeInternationalDrugName(raw: string): string {
  const clean = raw.trim().replace(/\s+/g, " ");
  // Strip dosage numbers like "500 mg", "200mg", "650", "10 ml" for cleaner RxNorm/openFDA matching
  const withoutDose = clean
    .replace(/\b\d+(?:\.\d+)?\s*(?:mg|mcg|g|ml|iu|%)\b/gi, "")
    .replace(/\b(?:tablets?|capsules?|syrup|tabs?|caps?|oral|extended[\s-]*release|ip|bp|usp)\b/gi, "")
    .replace(/\s+/g, " ")
    .trim();
  const base = withoutDose || clean;
  for (const [pattern, replacement] of INTERNATIONAL_ALIASES) {
    if (pattern.test(base)) return replacement;
  }
  return base;
}

export const PLAIN_DRUG_PROFILES: Record<string, PlainDrugProfile> = {
  acetaminophen: {
    plainClass: "Pain & Fever Reliever (Analgesic)",
    whatForChips: ["Fever", "Headache", "Mild Pain"],
    howItWorks: "Lowers fever and eases pain signals in the brain — gentle on the stomach.",
    effectStarts: "Usually 30–60 min · Lasts ~4–6 hrs",
    keyWarnings: [
      "Check other cold/flu boxes for hidden acetaminophen",
      "Avoid alcohol — increases serious liver injury risk",
      "Never exceed the daily limit printed on the box",
    ],
    stopWarnings: [
      "Yellow skin/eyes, dark urine, or severe stomach pain",
      "Pain worsens or fever lasts more than 3 days",
    ],
  },
  ibuprofen: {
    plainClass: "Pain, Fever & Swelling Reliever (NSAID)",
    whatForChips: ["Headache", "Body Pain", "Fever"],
    howItWorks: "Blocks body signals that cause pain, swelling, and fever.",
    effectStarts: "Usually 30–60 min · Lasts ~6 hrs",
    keyWarnings: [
      "Take with food or water to protect your stomach",
      "Avoid alcohol and check before combining with blood thinners",
      "Do not double up with Advil, Motrin, or naproxen",
    ],
    stopWarnings: [
      "Severe stomach pain, black stools, or vomiting blood",
      "Swelling, rash, wheezing, or trouble breathing",
    ],
  },
  aspirin: {
    plainClass: "Pain Reliever & Blood-Thinning NSAID",
    whatForChips: ["Pain", "Fever", "Inflammation"],
    howItWorks: "Reduces pain and swelling signals and thins blood platelets.",
    effectStarts: "Usually 30–60 min · Lasts ~4–6 hrs",
    keyWarnings: [
      "Do not give to children or teens with viral flu/fever (Reye risk)",
      "Avoid combining with ibuprofen, naproxen, or alcohol",
      "Increases stomach irritation and bleeding risk",
    ],
    stopWarnings: [
      "Ringing in ears, black stools, or unusual bruising",
      "Severe stomach pain or allergic swelling",
    ],
  },
  naproxen: {
    plainClass: "Long-Acting Anti-Inflammatory (NSAID)",
    whatForChips: ["Joint Pain", "Cramps", "Swelling"],
    howItWorks: "Slows swelling and pain chemicals for longer-lasting relief.",
    effectStarts: "Usually 30–60 min · Lasts ~8–12 hrs",
    keyWarnings: [
      "Take with food or milk to lower stomach upset",
      "Do not mix with ibuprofen, aspirin, or heavy alcohol",
      "Ask a doctor if you have kidney, heart, or ulcer issues",
    ],
    stopWarnings: [
      "Severe stomach pain, bloody stools, or chest pain",
      "Facial swelling, rash, or shortness of breath",
    ],
  },
  cetirizine: {
    plainClass: "Allergy Reliever (Antihistamine)",
    whatForChips: ["Sneezing", "Itchy Eyes", "Hives"],
    howItWorks: "Blocks histamine — the chemical behind sneezing, itching, and runny nose.",
    effectStarts: "Usually 30–60 min · Lasts ~24 hrs",
    keyWarnings: [
      "May cause mild drowsiness in some people",
      "Use caution before driving until you know how it affects you",
      "Avoid mixing with alcohol or sedating cold medicines",
    ],
    stopWarnings: [
      "Swollen lips/tongue or trouble breathing (urgent allergy)",
      "Severe dizziness or fast irregular heartbeat",
    ],
  },
  loratadine: {
    plainClass: "Non-Drowsy Allergy Reliever",
    whatForChips: ["Sneezing", "Runny Nose", "Itchy Skin"],
    howItWorks: "Blocks histamine receptors outside the brain to calm allergy symptoms.",
    effectStarts: "Usually 1–3 hrs · Lasts ~24 hrs",
    keyWarnings: [
      "Usually non-drowsy — still avoid doubling with other allergy pills",
      "Ask a pharmacist if you have liver or kidney disease",
    ],
    stopWarnings: [
      "Throat swelling, hives getting worse, or trouble breathing",
      "Symptoms do not improve after several days",
    ],
  },
  fexofenadine: {
    plainClass: "Non-Drowsy Allergy Reliever",
    whatForChips: ["Hay Fever", "Sneezing", "Hives"],
    howItWorks: "Blocks histamine to reduce itching, sneezing, and watery eyes.",
    effectStarts: "Usually 1–2 hrs · Lasts ~12–24 hrs",
    keyWarnings: [
      "Avoid taking right with orange, apple, or grapefruit juice (lowers effect)",
      "Do not take at the same time as antacids with aluminum/magnesium",
    ],
    stopWarnings: [
      "Severe rash, face swelling, or breathing trouble",
      "Symptoms worsen or new fever appears",
    ],
  },
  diphenhydramine: {
    plainClass: "Sedating Antihistamine",
    whatForChips: ["Allergies", "Itching", "Short-Term Sleep"],
    howItWorks: "Blocks histamine to stop itching and sneezing — strongly causes sleepiness.",
    effectStarts: "Usually 15–30 min · Lasts ~4–6 hrs",
    keyWarnings: [
      "Causes strong drowsiness — do NOT drive or use machinery",
      "Avoid alcohol, sleep aids, and other antihistamines",
      "Older adults face higher dizziness and confusion risk",
    ],
    stopWarnings: [
      "Severe confusion, fast heartbeat, or trouble urinating",
      "Throat swelling or difficulty breathing",
    ],
  },
  doxylamine: {
    plainClass: "Sedating Antihistamine (Nighttime)",
    whatForChips: ["Runny Nose", "Sneezing", "Night Rest"],
    howItWorks: "Blocks histamine to calm allergy symptoms and cause drowsiness.",
    effectStarts: "Usually ~30 min · Lasts ~6–8 hrs",
    keyWarnings: [
      "Causes marked drowsiness — avoid driving and alcohol",
      "Check nighttime cold syrups for overlapping sedatives",
    ],
    stopWarnings: [
      "Severe confusion, vision changes, or difficulty urinating",
      "Trouble breathing or swelling",
    ],
  },
  dextromethorphan: {
    plainClass: "Dry Cough Suppressant",
    whatForChips: ["Dry Cough", "Night Cough"],
    howItWorks: "Calms the cough reflex signal in the brain temporarily.",
    effectStarts: "Usually 15–30 min · Lasts ~4–6 hrs",
    keyWarnings: [
      "Do not use if taking MAOI depression medicines",
      "Check multi-symptom cold boxes to avoid doubling up",
    ],
    stopWarnings: [
      "Cough lasts > 7 days, brings up blood, or comes with high fever",
      "Shortness of breath or severe agitation",
    ],
  },
  guaifenesin: {
    plainClass: "Chest Mucus Loosener (Expectorant)",
    whatForChips: ["Chest Congestion", "Thick Mucus"],
    howItWorks: "Thins and loosens airway mucus so coughs clear more easily.",
    effectStarts: "Usually ~30 min · Lasts ~4–12 hrs",
    keyWarnings: [
      "Drink plenty of water to help loosen mucus",
      "Avoid combining duplicate cold/cough syrups unnecessarily",
    ],
    stopWarnings: [
      "Cough with fever, rash, or lasting headache",
      "Wheezing or trouble breathing",
    ],
  },
  phenylephrine: {
    plainClass: "Nasal Decongestant",
    whatForChips: ["Stuffy Nose", "Sinus Pressure"],
    howItWorks: "Narrows swollen blood vessels inside nasal passages temporarily.",
    effectStarts: "Usually 15–30 min · Lasts ~4 hrs",
    keyWarnings: [
      "Can raise blood pressure — check with a doctor if hypertensive",
      "Do not use with MAOIs or multiple decongestant products",
    ],
    stopWarnings: [
      "Fast/pounding heartbeat, severe dizziness, or nervousness",
      "Symptoms last > 7 days or include fever",
    ],
  },
  pseudoephedrine: {
    plainClass: "Oral Nasal Decongestant",
    whatForChips: ["Blocked Nose", "Sinus Congestion"],
    howItWorks: "Shrinks swollen nasal tissues to ease breathing through the nose.",
    effectStarts: "Usually 15–30 min · Lasts ~4–6 hrs",
    keyWarnings: [
      "May raise blood pressure, heart rate, or disrupt sleep",
      "Avoid with MAOIs, heart disease, or thyroid disease unless cleared",
    ],
    stopWarnings: [
      "Chest tightness, pounding heartbeat, or severe headache",
      "Dizziness or sleeplessness that worsens",
    ],
  },
  omeprazole: {
    plainClass: "Acid Reducer (Proton Pump Inhibitor)",
    whatForChips: ["Acid Reflux", "Heartburn", "Stomach Acid"],
    howItWorks: "Turns down acid-producing pumps in the stomach lining.",
    effectStarts: "Takes 1–4 days for full effect · Lasts ~24 hrs",
    keyWarnings: [
      "Usually taken before a meal; swallow whole without crushing",
      "Not meant for instant relief of sudden chest pain",
      "Check before taking long-term (> 14 days OTC)",
    ],
    stopWarnings: [
      "Chest pain, trouble swallowing, or unexplained weight loss",
      "Black stools or persistent vomiting",
    ],
  },
  esomeprazole: {
    plainClass: "Acid Reducer (Proton Pump Inhibitor)",
    whatForChips: ["Frequent Heartburn", "Acid Reflux"],
    howItWorks: "Reduces stomach acid output by blocking acid pumps.",
    effectStarts: "Takes 1–4 days for full effect · Lasts ~24 hrs",
    keyWarnings: [
      "Take before eating; do not crush delayed-release capsules",
      "Always seek urgent care for crushing chest pain — not heartburn",
    ],
    stopWarnings: [
      "Trouble swallowing, persistent stomach pain, or bloody stools",
      "Severe diarrhea or sudden skin rash",
    ],
  },
  famotidine: {
    plainClass: "Acid Reducer (H2 Blocker)",
    whatForChips: ["Heartburn", "Sour Stomach", "Acid Indigestion"],
    howItWorks: "Blocks histamine acid signals in the stomach to lower acid.",
    effectStarts: "Usually 30–60 min · Lasts ~10–12 hrs",
    keyWarnings: [
      "Do not take alongside another H2 acid reducer",
      "Ask a pharmacist if you have kidney problems",
    ],
    stopWarnings: [
      "Severe chest pain, bloody vomit, or black stools",
      "Heartburn lasts more than 2 weeks",
    ],
  },
  loperamide: {
    plainClass: "Anti-Diarrheal",
    whatForChips: ["Loose Stools", "Watery Diarrhea"],
    howItWorks: "Slows gut movement so the body absorbs more water.",
    effectStarts: "Usually ~1 hr · Lasts several hrs",
    keyWarnings: [
      "Always pair with ORS / fluids — dehydration is the main risk",
      "Avoid if you have high fever or bloody diarrhea",
      "Never exceed the labeled daily maximum",
    ],
    stopWarnings: [
      "Blood in stool, high fever, or severe belly swelling",
      "Fast/irregular heartbeat or fainting",
    ],
  },
  "bismuth subsalicylate": {
    plainClass: "Stomach & Upset-Gut Soother",
    whatForChips: ["Upset Stomach", "Nausea", "Mild Diarrhea"],
    howItWorks: "Coats the stomach lining and reduces mild gut inflammation.",
    effectStarts: "Usually 30–60 min",
    keyWarnings: [
      "Contains a salicylate — avoid in children/teens with flu/viral fever",
      "Can harmlessly turn tongue or stool dark gray temporarily",
      "Avoid if allergic to aspirin or on blood thinners",
    ],
    stopWarnings: [
      "Ringing in ears, severe belly pain, or worsening fever",
      "Symptoms last longer than 2 days",
    ],
  },
  "calcium carbonate": {
    plainClass: "Fast Antacid",
    whatForChips: ["Quick Heartburn", "Acid Indigestion"],
    howItWorks: "Directly neutralizes stomach acid already present on contact.",
    effectStarts: "Usually 5–15 min · Short-acting",
    keyWarnings: [
      "Chew well before swallowing; space apart from other prescriptions",
      "Do not use maximum doses continuously for > 2 weeks",
    ],
    stopWarnings: [
      "Chest pain spreading to arm/jaw — seek urgent care",
      "Persistent vomiting, weight loss, or severe constipation",
    ],
  },
  metformin: {
    plainClass: "Blood Sugar Medicine (Prescription)",
    whatForChips: ["Type 2 Diabetes", "Blood Sugar"],
    howItWorks: "Lowers liver sugar release and helps cells respond better to insulin.",
    effectStarts: "Works gradually over days–weeks",
    keyWarnings: [
      "Take with meals to reduce stomach upset",
      "Avoid heavy alcohol — raises rare lactic acidosis risk",
      "Prescription-only: never change dose without your doctor",
    ],
    stopWarnings: [
      "Extreme weakness, fast breathing, or severe belly pain",
      "Persistent vomiting or severe dehydration",
    ],
  },
  amoxicillin: {
    plainClass: "Antibiotic (Penicillin Family · Rx)",
    whatForChips: ["Bacterial Infections"],
    howItWorks: "Stops bacteria from building cell walls — does NOT treat viral colds.",
    effectStarts: "Symptoms often ease in 48–72 hrs",
    keyWarnings: [
      "Prescription-only: finish the full course as directed",
      "Avoid if you have a penicillin allergy",
      "Does not help viral colds, flu, or most sore throats",
    ],
    stopWarnings: [
      "Hives, lip/throat swelling, or breathing trouble (urgent allergy)",
      "Severe watery diarrhea or widespread rash",
    ],
  },
  azithromycin: {
    plainClass: "Antibiotic (Macrolide · Rx)",
    whatForChips: ["Certain Bacterial Infections"],
    howItWorks: "Stops bacteria from making proteins — does NOT treat viral colds.",
    effectStarts: "Usually begins easing symptoms in 48–72 hrs",
    keyWarnings: [
      "Prescription-only: complete the prescribed course",
      "Tell your doctor if you have heart-rhythm or liver problems",
    ],
    stopWarnings: [
      "Racing/irregular heartbeat, fainting, or severe dizziness",
      "Yellow skin/eyes, severe diarrhea, or allergic rash",
    ],
  },
  albuterol: {
    plainClass: "Rescue Inhaler (Bronchodilator · Rx)",
    whatForChips: ["Wheezing", "Asthma Tightness"],
    howItWorks: "Relaxes tight airway muscles quickly to open breathing passages.",
    effectStarts: "Usually 5–15 min · Lasts ~4–6 hrs",
    keyWarnings: [
      "Can cause mild shakiness or faster heartbeat briefly",
      "Needing it more often signals poor asthma control — see a doctor",
    ],
    stopWarnings: [
      "Blue lips, trouble speaking full sentences, or no relief after rescue use",
      "Severe chest pain or racing heart",
    ],
  },
};

export function findPlainDrugProfile(candidates: string[]): PlainDrugProfile | null {
  for (const raw of candidates) {
    const low = raw.toLowerCase().trim();
    if (PLAIN_DRUG_PROFILES[low]) return PLAIN_DRUG_PROFILES[low];
    const norm = normalizeInternationalDrugName(low);
    if (PLAIN_DRUG_PROFILES[norm]) return PLAIN_DRUG_PROFILES[norm];
    for (const [key, profile] of Object.entries(PLAIN_DRUG_PROFILES)) {
      if (low.includes(key)) return profile;
    }
  }
  return null;
}

export function stripFdaSectionHeader(text: string): string {
  return text
    .replace(/\s+/g, " ")
    .trim()
    .replace(/^(?:indications?\s+and\s+usage|uses?|purpose|description|do\s+not\s+use|stop\s+use\s+and\s+ask\s+a\s+doctor\s+if|ask\s+a\s+doctor\s+before\s+use\s+if|warnings?|boxed\s+warning|directions?)\s*[:\-•]?\s*/i, "")
    .trim();
}

export function extractLabelBullets(raw: string[] | undefined, max = 3): string[] {
  if (!raw?.length) return [];
  const stripped = stripFdaSectionHeader(raw.join(" "));
  const parts = stripped
    .split(/(?:\s*[•●▪■]\s*|(?<=[.!?])\s+|\s*;\s+)/)
    .map((p) => p.replace(/^[\-\s]+/, "").trim())
    .filter((p) => p.length >= 10 && p.length <= 160);
  if (parts.length > 0) return parts.slice(0, max);
  return stripped.length > 6 ? [stripped.slice(0, 145)] : [];
}

export function extractPurposeChips(rawPurpose: string[] | undefined): string[] {
  if (!rawPurpose?.length) return [];
  const text = rawPurpose
    .join(", ")
    .replace(/\bpurpose\b/gi, "")
    .replace(/\s+/g, " ")
    .trim();
  const parts = text
    .split(/[,;/•]+|\band\b/i)
    .map((s) => s.trim())
    .filter((s) => s.length >= 3 && s.length <= 28);
  return Array.from(new Set(parts)).slice(0, 3);
}
