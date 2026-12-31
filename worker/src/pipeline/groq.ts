import { Env } from "../types";
import { getApiControlConfig, resolveGroqApiKey } from "../telemetry/apiConfig";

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

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

export async function callGroqJson(
  env: Env,
  model: string,
  messages: GroqMessage[],
  temperature = 0.1,
  timeoutMs = 12000,
  maxTokens = 1800,
): Promise<unknown> {
  const apiCfg = await getApiControlConfig(env);
  const key = resolveGroqApiKey(env, apiCfg);
  if (!key) {
    throw new Error(!apiCfg.groqEnabled || apiCfg.groqSlot === "disabled" ? "GROQ_DISABLED" : "GROQ_KEY_MISSING");
  }

  const candidates = [model, "openai/gpt-oss-20b", "openai/gpt-oss-120b"].filter(
    (m, i, arr) => Boolean(m) && arr.indexOf(m) === i,
  );

  let lastErr: unknown = new Error("GROQ_FAILED");
  for (let i = 0; i < candidates.length; i++) {
    const candidate = candidates[i];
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
        // Brief backoff on transient rate-limit / overload before trying the next model.
        if (i < candidates.length - 1 && (res.status === 429 || res.status === 503 || res.status === 504)) {
          const retryAfter = Number(res.headers.get("Retry-After") ?? "0");
          const waitMs = Number.isFinite(retryAfter) && retryAfter > 0
            ? Math.min(2000, Math.round(retryAfter * 1000))
            : 650;
          await sleep(waitMs);
        }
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
      if (i < candidates.length - 1) await sleep(350);
    }
  }
  throw lastErr;
}
