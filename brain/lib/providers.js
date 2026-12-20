// Pelo brain — provider chain with automatic fallback.
// Every provider is OpenAI-compatible chat/completions, so one code path.
// Keys are optional: unconfigured providers are simply skipped.

const PROVIDERS = [
  {
    name: "gemini",
    env: "GEMINI_API_KEY",
    url: "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
    model: () => process.env.GEMINI_MODEL || "gemini-flash-latest",
  },
  {
    name: "groq",
    env: "GROQ_API_KEY",
    url: "https://api.groq.com/openai/v1/chat/completions",
    model: () => process.env.GROQ_MODEL || "openai/gpt-oss-120b",
  },
  {
    name: "cerebras",
    env: "CEREBRAS_API_KEY",
    url: "https://api.cerebras.ai/v1/chat/completions",
    model: () => process.env.CEREBRAS_MODEL || "gpt-oss-120b",
  },
  {
    name: "openrouter",
    env: "OPENROUTER_API_KEY",
    url: "https://openrouter.ai/api/v1/chat/completions",
    model: () => process.env.OPENROUTER_MODEL || "openai/gpt-oss-20b:free",
  },
  {
    // Optional: an Ollama / llama.cpp server (e.g. on a free Kaggle GPU), OpenAI-compatible.
    name: "ollama",
    env: "OLLAMA_URL", // full base URL, e.g. https://xxxx.trycloudflare.com
    url: (env) => env.OLLAMA_URL.replace(/\/$/, "") + "/v1/chat/completions",
    model: () => process.env.OLLAMA_MODEL || "local",
    auth: () => null,
  },
];

export function configuredProviders(env = process.env) {
  return PROVIDERS.filter((p) => !!env[p.env]).map((p) => p.name);
}

export async function chat(messages, { env = process.env, fetchImpl = fetch, system, maxTokens = 1024, temperature = 0.4 } = {}) {
  const body = {
    messages: system ? [{ role: "system", content: system }, ...messages] : messages,
    temperature,
    max_tokens: maxTokens,
  };
  const attempts = [];
  for (const p of PROVIDERS) {
    const key = env[p.env];
    if (!key) continue;
    const url = typeof p.url === "function" ? p.url(env) : p.url;
    const model = p.model();
    try {
      const headers = { "Content-Type": "application/json" };
      if (p.auth !== undefined) {
        const token = p.auth();
        if (token) headers.Authorization = `Bearer ${token}`;
      } else {
        headers.Authorization = `Bearer ${key}`;
      }
      const r = await fetchImpl(url, {
        method: "POST",
        headers,
        body: JSON.stringify({ ...body, model }),
      });
      if (!r.ok) {
        attempts.push({ provider: p.name, status: r.status });
        continue; // quota / rate limit / bad model -> try the next brain
      }
      const data = await r.json();
      const reply = data?.choices?.[0]?.message?.content;
      if (!reply) {
        attempts.push({ provider: p.name, status: "empty" });
        continue;
      }
      return { reply, provider: p.name, model, attempts };
    } catch (e) {
      attempts.push({ provider: p.name, status: "network", error: String(e && e.message || e) });
    }
  }
  const err = new Error("no provider succeeded");
  err.attempts = attempts;
  throw err;
}
