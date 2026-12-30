import { z } from "zod";
import { resolveRegion } from "../clinical/region";
import { Env } from "../types";
import { callGroqJson } from "./groq";

export const UrgentExplainSchema = z.object({
  query: z.string().trim().min(2).max(1200),
  category: z.string().trim().max(48).default("urgent"),
  isCrisis: z.boolean().default(false),
  countryCode: z.string().trim().max(8).optional(),
  language: z.string().default("en"),
});

const UrgentExplainReplySchema = z.object({
  headline: z.string().min(4).max(90),
  explanation: z.string().min(10).max(520),
  whyNoReport: z.string().min(8).max(260),
});

const RAW_URL_RE = /\b(?:https?:\/\/|www\.)\S+/gi;

export async function handleUrgentExplain(
  req: z.infer<typeof UrgentExplainSchema>,
  env: Env,
): Promise<{
  ok: boolean;
  headline: string;
  explanation: string;
  whyNoReport: string;
  region: {
    countryCode: string;
    countryName: string;
    emergencyNumber: string;
    emergencyLabel: string;
    altEmergencyNumber: string;
    altEmergencyLabel: string;
    crisisNumber: string;
    crisisLabel: string;
  };
}> {
  const region = resolveRegion(req.countryCode);
  const fastModel = env.GROQ_FAST_MODEL ?? "openai/gpt-oss-20b";

  const fallback = req.isCrisis
    ? {
        headline: "Human Support Matters Right Now",
        explanation:
          "You deserve real human care and support right now. Because this involves personal safety, ClearStep has paused automated reports so you can focus on reaching out to someone you trust or a trained confidential helpline.",
        whyNoReport:
          "An automated summary cannot safely replace compassionate, live crisis support from trained professionals.",
      }
    : {
        headline: "Too Serious for an Automated Report",
        explanation:
          "What you described may involve a time-critical medical problem where minutes can matter. Because an automated report can miss rapid changes or vital physical exam findings, ClearStep paused report generation and recommends checking in with local medical professionals or emergency services.",
        whyNoReport:
          "Automated tools cannot examine you, monitor vitals, or rule out life-threatening conditions safely.",
      };

  try {
    const raw = await callGroqJson(
      env,
      fastModel,
      [
        {
          role: "system",
          content: `You are ClearStep's calm safety communicator. A user typed a potentially dangerous or life-threatening health concern (${req.isCrisis ? "self-harm/mental health crisis" : `urgent category: ${req.category}`}), so ClearStep intentionally REFUSED to generate a report.

Your ONLY task: explain calmly, clearly, and empathetically WHY ClearStep cannot safely generate an automated report for this input.
STRICT RULES:
1. NEVER diagnose definitively or name a guaranteed disease.
2. NEVER prescribe medicines, dosages, or home treatments.
3. NEVER tell the user everything is fine or give false reassurance.
4. NEVER include URLs, phone numbers (the app displays verified local numbers separately), or instructions to call immediately as a command — respect the user's choice while encouraging real medical/human evaluation.
5. ${req.isCrisis ? "Be warm, non-judgmental, compassionate, and remind them free confidential human support exists." : "Briefly note why symptoms like this can be time-sensitive and need in-person clinical checks (vitals, exam, or rapid treatment)."}
6. Respond in language code "${req.language}".

Return strictly JSON:
{
  "headline": "short calm heading (max 7 words)",
  "explanation": "2-3 concise empathetic sentences explaining the risk calmly",
  "whyNoReport": "1 short sentence explaining why an automated report is unsafe here"
}`,
        },
        {
          role: "user",
          content: `<user_input>${req.query.slice(0, 600)}</user_input>\nRegion: ${region.countryName}`,
        },
      ],
      0.1,
      8000,
      900,
    );
    const parsed = UrgentExplainReplySchema.parse(raw);
    const clean = (s: string) => s.replace(RAW_URL_RE, "").replace(/\s{2,}/g, " ").trim();
    return {
      ok: true,
      headline: clean(parsed.headline),
      explanation: clean(parsed.explanation),
      whyNoReport: clean(parsed.whyNoReport),
      region: {
        countryCode: region.countryCode,
        countryName: region.countryName,
        emergencyNumber: region.emergencyNumber,
        emergencyLabel: region.emergencyLabel,
        altEmergencyNumber: region.altEmergencyNumber,
        altEmergencyLabel: region.altEmergencyLabel,
        crisisNumber: region.crisisNumber,
        crisisLabel: region.crisisLabel,
      },
    };
  } catch {
    return {
      ok: true,
      ...fallback,
      region: {
        countryCode: region.countryCode,
        countryName: region.countryName,
        emergencyNumber: region.emergencyNumber,
        emergencyLabel: region.emergencyLabel,
        altEmergencyNumber: region.altEmergencyNumber,
        altEmergencyLabel: region.altEmergencyLabel,
        crisisNumber: region.crisisNumber,
        crisisLabel: region.crisisLabel,
      },
    };
  }
}
