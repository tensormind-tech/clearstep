import { Env } from "../types";

interface GroqMessage {
  role: "system" | "user";
  content: string;
}

/** Robust JSON extraction resilient to markdown fences, preamble text, or trailing commas. */
function safeParseJsonObject(raw: string): unknown {
  let cleaned = raw.trim();
  if (cleaned.startsWith("```")) {
    cleaned = cleaned.replace(/^```(?:json)?\s*/i, "").replace(/\s*```$/i, "").trim();
  }
  try {
    return JSON.parse(cleaned);
  } catch {
    const first = cleaned.indexOf("{");
    const last = cleaned.lastIndexOf("}");
    if (first === -1 || last <= first) throw new Error("GROQ_INVALID_JSON");
    const slice = cleaned.slice(first, last + 1).replace(/,\s*([}\]])/g, "$1");
    return JSON.parse(slice);
  }
}

export async function callGroqJson(
  env: Env,
  model: string,
  messages: GroqMessage[],
  temperature = 0.1,
  timeoutMs = 12000,
  maxTokens = 1800,
): Promise<unknown> {
  const key = (env.GROQ_API_KEY ?? "").trim();
  if (!key) {
    throw new Error("GROQ_KEY_MISSING");
  }

  const candidates = [model, "openai/gpt-oss-20b", "openai/gpt-oss-120b"].filter(
    (m, i, arr) => Boolean(m) && arr.indexOf(m) === i,
  );

  let lastErr: unknown = new Error("GROQ_FAILED");
  for (const candidate of candidates) {
    try {
      const res = await fetch("https://api.groq.com/openai/v1/chat/completions", {
        method: "POST",
        signal: AbortSignal.timeout(timeoutMs),
        headers: {
          Authorization: `Bearer ${key}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          model: candidate,
          temperature,
          max_tokens: maxTokens,
          response_format: { type: "json_object" },
          messages,
        }),
      });

      if (!res.ok) {
        lastErr = new Error(`GROQ_HTTP_${res.status}`);
        continue;
      }

      const data = (await res.json()) as {
        choices?: Array<{ message?: { content?: string } }>;
      };
      const content = data.choices?.[0]?.message?.content;
      if (!content) {
        lastErr = new Error("GROQ_EMPTY");
        continue;
      }
      return safeParseJsonObject(content);
    } catch (e) {
      lastErr = e;
    }
  }
  throw lastErr;
}
