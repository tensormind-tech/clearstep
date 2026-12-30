const FEMALE_ONLY_RE =
  /\b(pregnan\w*|ectopic|ovari\w*|uterin\w*|uterus|cervic\w*|cervix|vagina\w*|menstrua\w*|period cramps?|pcos|endometriosis|menopaus\w*|preeclampsia|postpartum|miscarriage|ovulation|fallopian|fibroids?)\b/i;

const MALE_ONLY_RE =
  /\b(prostat\w*|bph|testicul\w*|testicle\w*|scrot\w*|epididym\w*|varicocele|erectile|foreskin|phimosis)\b/i;

const PEDIATRIC_ONLY_RE =
  /\b(neonat\w*|newborn|infant|toddler|diaper rash|teething|croup|bronchiolitis|kawasaki|colicky|colic)\b/i;

export function buildProfileConstraintsBlock(
  age?: number,
  gender?: string,
  region?: string,
): string {
  const g = (gender ?? "").trim().toLowerCase();
  const hasAge = typeof age === "number" && Number.isFinite(age) && age >= 1 && age <= 120;
  const rules: string[] = [];

  rules.push(
    `Patient profile: age=${hasAge ? age : "unspecified"}, gender=${g || "unspecified"}, region=${region || "Global"}.`,
  );

  if (g === "male") {
    rules.push(
      "HARD BIOLOGICAL RULE: Patient is MALE. NEVER mention pregnancy, ectopic pregnancy, menstrual/period, ovarian, uterine, cervical, vaginal, PCOS, endometriosis, postpartum, or menopause conditions.",
    );
  } else if (g === "female") {
    rules.push(
      "HARD BIOLOGICAL RULE: Patient is FEMALE. NEVER mention prostate, prostatitis, BPH, testicular, scrotal, epididymitis, or erectile conditions.",
    );
  }

  if (hasAge) {
    if (age! < 18) {
      rules.push(
        `HARD AGE RULE: Patient is a minor (${age} years old). Use pediatric-appropriate reasoning, NEVER suggest aspirin/salicylates (Reye's Syndrome risk), and recommend prompt evaluation by a parent/guardian + pediatrician when uncertain.`,
      );
    } else if (age! >= 60) {
      rules.push(
        `AGE CONTEXT: Patient is an older adult (${age} years old). Stay appropriately cautious about dehydration, atypical infections, blood pressure/cardiac risk, and medication interactions.`,
      );
    } else {
      rules.push(
        `HARD AGE RULE: Patient is an adult (${age} years old). Do NOT suggest newborn/infant/toddler-only conditions (e.g., croup, diaper rash, teething, neonatal jaundice) unless the text explicitly asks about a child.`,
      );
    }
  }

  rules.push(
    "CONSISTENCY RULE: Every sentence in the overview and every possible condition MUST logically match the user's exact reported symptoms, negations, age, gender, and quiz answers. Never invent symptoms the user did not report or contradict reassuring/normal answers.",
  );

  return rules.join("\n");
}

/** Deterministic guard that strips biologically impossible or age-inappropriate conditions after LLM synthesis. */
export function isConditionAllowedForProfile(
  text: string,
  age?: number,
  gender?: string,
  userText = "",
): boolean {
  const g = (gender ?? "").trim().toLowerCase();
  const uLow = userText.toLowerCase();
  const asksAboutChild = /\b(baby|infant|newborn|toddler|my child|my kid|son|daughter|pediatric)\b/i.test(uLow);

  if (g === "male" && FEMALE_ONLY_RE.test(text) && !/\b(wife|partner|sister|mother|girlfriend)\b/i.test(uLow)) {
    return false;
  }
  if (g === "female" && MALE_ONLY_RE.test(text) && !/\b(husband|partner|brother|father|boyfriend)\b/i.test(uLow)) {
    return false;
  }
  if (typeof age === "number" && age >= 18 && !asksAboutChild && PEDIATRIC_ONLY_RE.test(text)) {
    return false;
  }
  return true;
}
