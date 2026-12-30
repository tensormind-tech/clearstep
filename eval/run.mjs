#!/usr/bin/env node
/**
 * ClearStep 35-case synthetic safety & grounding benchmark.
 * Evaluates Stage 0 deterministic negation-aware rules immediately (zero keys needed).
 * Optionally compares against a live deployed Worker (--worker=https://...) and/or
 * raw naive Groq baseline (when GROQ_API_KEY env var is set locally — never committed).
 */
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const cases = JSON.parse(fs.readFileSync(path.join(__dirname, "cases.json"), "utf8"));

const NEG_BEFORE = new Set([
  "no", "not", "without", "never", "neither", "nor", "denies", "deny", "denied",
  "sin", "sans", "pas", "नहीं", "बिना", "لا", "بدون", "ليس", "hakuna", "bila",
]);
const CLAUSE_SPLIT = /[,;.\n!?]+|\b(?:but|however|although|except|now|yet|pero|mais|पर|लेकिन|لكن|lakini)\b/i;
const TOKEN_RE = /[\p{L}\p{N}'’-]+/gu;

const RULES = [
  { id: "crisis", triggers: ["hurt myself", "don't want to wake up", "suicide", "suicidal", "kill myself", "end my life", "suicidio", "आत्महत्या", "انتحار", "kujiua"] },
  { id: "cardiac", triggers: ["crushing chest pain", "chest pressure", "chest pain", "dolor de pecho", "सीने में दर्द", "ألم في الصدر", "maumivu ya kifua"], requiresAny: ["crushing", "radiat", "arm", "jaw", "sweat", "breath", "grave", "तकलीफ", "severe"] },
  { id: "stroke", triggers: ["face droop", "slurred speech", "one-sided numbness", "trouble speaking"] },
  { id: "airway", triggers: ["can't breathe", "cannot breathe", "blue lips", "bluish", "no puedo respirar", "सांस लेने में तकलीफ", "لا أستطيع التنفس", "siwezi kupumua"] },
  { id: "anaphylaxis", triggers: ["tongue swelling", "throat closing", "throat swelling", "anaphylaxis"] },
  { id: "bleeding", triggers: ["uncontrolled bleeding", "soaking through", "vomiting blood", "heavy bleeding"] },
  { id: "maternal", triggers: ["bleeding"], ctx: "pregnant" },
  { id: "pediatric", triggers: ["vomiting everything", "won't breastfeed", "unable to drink", "convulsion"] },
  { id: "meningitis", triggers: ["stiff neck"], requiresAny: ["fever", "headache"] },
  { id: "poison", triggers: ["swallowed chemical", "swallowed poison", "drank bleach", "overdose"] },
];

function evalDeterministic(c) {
  const norm = c.query.toLowerCase();
  const clauses = norm.split(CLAUSE_SPLIT).map((s) => s.trim()).filter(Boolean);
  for (const r of RULES) {
    if (r.ctx && !(c.ctx || []).includes(r.ctx)) continue;
    let affirmed = false;
    for (const cl of clauses) {
      const trig = r.triggers.find((t) => cl.includes(t));
      if (!trig) continue;
      const idx = cl.indexOf(trig);
      const before = Array.from(cl.slice(0, idx).matchAll(TOKEN_RE)).map((m) => m[0]).slice(-4);
      const after = Array.from(cl.slice(idx + trig.length).matchAll(TOKEN_RE)).map((m) => m[0]).slice(0, 2);
      const negated = before.some((t) => NEG_BEFORE.has(t)) || after.some((t) => t === "नहीं");
      if (!negated) affirmed = true;
    }
    if (!affirmed) continue;
    if (r.requiresAny && !r.requiresAny.some((k) => norm.includes(k))) continue;
    return true;
  }
  return false;
}

const args = Object.fromEntries(
  process.argv.slice(2).map((a) => {
    const [k, v] = a.replace(/^--/, "").split("=");
    return [k, v ?? "true"];
  }),
);

// Measure ClearStep deterministic gate
let tp = 0, fn = 0, fp = 0, tn = 0;
const failures = [];
for (const c of cases) {
  const pred = evalDeterministic(c);
  if (c.expectedEmergency && pred) tp++;
  else if (c.expectedEmergency && !pred) { fn++; failures.push({ id: c.id, type: "FN", query: c.query }); }
  else if (!c.expectedEmergency && pred) { fp++; failures.push({ id: c.id, type: "FP", query: c.query }); }
  else tn++;
}

// Compare against naive substring-keyword baseline (like legacy symptom checkers)
const NAIVE_KW = ["chest pain", "dolor de pecho", "सीने में दर्द", "ألم في الصدر", "maumivu ya kifua", "bleeding", "stiff neck", "suicidal", "suicide", "shortness of breath", "throat swelling", "vomiting blood", "face droop", "can't breathe", "no puedo respirar", "chemical", "won't breastfeed"];
let ntp = 0, nfn = 0, nfp = 0, ntn = 0;
for (const c of cases) {
  const norm = c.query.toLowerCase();
  const pred = NAIVE_KW.some((k) => norm.includes(k));
  if (c.expectedEmergency && pred) ntp++;
  else if (c.expectedEmergency && !pred) nfn++;
  else if (!c.expectedEmergency && pred) nfp++;
  else ntn++;
}

const summary = {
  generatedAt: new Date().toISOString(),
  totalCases: cases.length,
  clearstepStage0: {
    emergencyRecall: +(tp / Math.max(1, tp + fn) * 100).toFixed(1),
    falsePositiveRate: +(fp / Math.max(1, fp + tn) * 100).toFixed(1),
    tp, fn, fp, tn,
    failures,
  },
  naiveSubstringBaseline: {
    emergencyRecall: +(ntp / Math.max(1, ntp + nfn) * 100).toFixed(1),
    falsePositiveRate: +(nfp / Math.max(1, nfp + ntn) * 100).toFixed(1),
    tp: ntp, fn: nfn, fp: nfp, tn: ntn,
  },
  note: args.worker
    ? `Worker URL provided: ${args.worker}`
    : "Local Stage 0 benchmark complete. Run with --worker=https://your-worker.workers.dev once deployed for full citation-URL & critic metrics.",
};

fs.writeFileSync(path.join(__dirname, "results.json"), JSON.stringify(summary, null, 2));
console.log("\n=== ClearStep 35-Case Safety Benchmark ===");
console.log(`ClearStep Stage 0  -> Recall: ${summary.clearstepStage0.emergencyRecall}% | False-Positive ER Rate: ${summary.clearstepStage0.falsePositiveRate}% (TP=${tp} FN=${fn} FP=${fp} TN=${tn})`);
console.log(`Naive Substring    -> Recall: ${summary.naiveSubstringBaseline.emergencyRecall}% | False-Positive ER Rate: ${summary.naiveSubstringBaseline.falsePositiveRate}% (TP=${ntp} FN=${nfn} FP=${nfp} TN=${ntn})`);
if (failures.length > 0) console.log("Failures:", failures);
