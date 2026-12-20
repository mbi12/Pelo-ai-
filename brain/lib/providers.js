// Pelo brain — the 5 chosen brains, tried in order with automatic fallback.
// Every provider is OpenAI-compatible chat/completions, so one code path.
// Keys are optional: unconfigured providers are simply skipped.
//
//   1. Gemini (Google)      — generous free daily quota, strong general brain
//   2. Groq (gpt-oss-120b)  — extremely fast, 1k requests/day free (also Whisper voice)
//   3. NVIDIA NIM           — big open models on a free trial key
//   4. OpenRouter (:free)   — many free models, rotates
//   5. Mistral (free mode)  — European models, free experiment tier
//   +  Ollama / llama.cpp   — optional local model (e.g. Kaggle GPU)

const PROVIDERS = [
  {
    name: "gemini",
    env: "GEMINI_API_KEY",
    url: "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
    model: (env) => env.GEMINI_MODEL || "gemini-flash-latest",
  },
  {
    name: "groq",
    env: "GROQ_API_KEY",
    url: "https://api.groq.com/openai/v1/chat/completions",
    model: (env) => env.GROQ_MODEL || "openai/gpt-oss-120b",
  },
  {
    name: "nvidia",
    env: "NVIDIA_API_KEY",
    url: "https://integrate.api.nvidia.com/v1/chat/completions",
    model: (env) => env.NVIDIA_MODEL || "openai/gpt-oss-120b",
  },
  {
    name: "openrouter",
    env: "OPENROUTER_API_KEY",
    url: "https://openrouter.ai/api/v1/chat/completions",
    model: (env) => env.OPENROUTER_MODEL || "openai/gpt-oss-20b:free",
  },
  {
    name: "mistral",
    env: "MISTRAL_API_KEY",
    url: "https://api.mistral.ai/v1/chat/completions",
    model: (env) => env.MISTRAL_MODEL || "mistral-small-latest",
  },
  {
    // Optional local model server (OpenAI-compatible), e.g. Kaggle llama-server via a tunnel.
    name: "ollama",
    env: "OLLAMA_URL",
    url: (env) => env.OLLAMA_URL.replace(/\/$/, "") + "/v1/chat/completions",
    model: (env) => env.OLLAMA_MODEL || "local",
    noAuth: true,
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
    const model = p.model(env);
    try {
      const headers = { "Content-Type": "application/json" };
      if (!p.noAuth) headers.Authorization = `Bearer ${key}`;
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
      attempts.push({ provider: p.name, status: "network", error: String((e && e.message) || e) });
    }
  }
  const err = new Error("no provider succeeded");
  err.attempts = attempts;
  throw err;
}
