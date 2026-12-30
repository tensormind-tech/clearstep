// ClearStep — Preliminary reference ICD-11 / SNOMED CT code lookup
// Always labeled as reference terminology only — never a confirmed diagnosis.

import { CanonicalIntake } from "./normalizer";

export interface TerminologyRef {
  icd11: string;
  snomed: string;
}

export function mapPreliminaryCodes(intake: CanonicalIntake): TerminologyRef {
  const s = new Set(intake.symptoms);

  if (s.has("chest_pain")) {
    return { icd11: "MD30 | Chest pain (preliminary ref.)", snomed: "29857009 | Chest pain (finding)" };
  }
  if (s.has("stroke_cue")) {
    return { icd11: "8B20 | Cerebrovascular concern (ref.)", snomed: "230145002 | Stroke warning pattern" };
  }
  if (s.has("shortness_of_breath") || s.has("wheezing")) {
    return { icd11: "MD11 | Dyspnea (preliminary ref.)", snomed: "267036007 | Dyspnea (finding)" };
  }
  if (s.has("anaphylaxis")) {
    return { icd11: "4A84 | Anaphylaxis pattern (ref.)", snomed: "39579001 | Anaphylaxis (disorder)" };
  }
  if (s.has("sore_throat")) {
    return { icd11: "MD36 | Throat pain (preliminary ref.)", snomed: "162397003 | Pain in throat (finding)" };
  }
  if (s.has("reflux")) {
    return { icd11: "DA22 | Acid reflux / GERD (ref.)", snomed: "16331000 | Heartburn (finding)" };
  }
  if (s.has("abdominal_pain") || s.has("nausea_vomiting") || s.has("diarrhea")) {
    return { icd11: "MD80 / MD90 | Digestive symptom (ref.)", snomed: "21522001 | Abdominal pain (finding)" };
  }
  if (s.has("headache")) {
    return { icd11: "8A80 / MB48 | Headache (preliminary ref.)", snomed: "25064002 | Headache (finding)" };
  }
  if (s.has("fever")) {
    return { icd11: "MG26 | Fever (preliminary ref.)", snomed: "386661002 | Fever (finding)" };
  }
  if (s.has("rash")) {
    return { icd11: "ME62 | Skin eruption (preliminary ref.)", snomed: "271807003 | Eruption of skin (disorder)" };
  }
  if (s.has("urinary")) {
    return { icd11: "MF50 | Urinary symptom (preliminary ref.)", snomed: "49650001 | Dysuria (finding)" };
  }
  if (s.has("back_pain") || s.has("joint_injury")) {
    return { icd11: "ME84 | Musculoskeletal pain (ref.)", snomed: "161891005 | Backache (finding)" };
  }
  if (s.has("diabetes")) {
    return { icd11: "5A14 | Glycemic concern (ref.)", snomed: "44054006 | Diabetes mellitus context" };
  }
  return { icd11: "MG48 | General symptom (ref.)", snomed: "418799008 | Finding reported by subject" };
}
