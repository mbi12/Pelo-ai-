import test from "node:test";
import assert from "node:assert/strict";
import { chat, configuredProviders } from "../lib/providers.js";

const okResponse = (reply) => ({ ok: true, status: 200, json: async () => ({ choices: [{ message: { content: reply } }] }) });
const errResponse = (status) => ({ ok: false, status, json: async () => ({}) });

test("skips unconfigured providers", async () => {
  assert.deepEqual(configuredProviders({ GROQ_API_KEY: "x" }), ["groq"]);
  assert.deepEqual(configuredProviders({}), []);
});

test("provider order is gemini -> groq -> nvidia -> openrouter -> mistral -> ollama", async () => {
  const all = {
    GEMINI_API_KEY: "1", GROQ_API_KEY: "2", NVIDIA_API_KEY: "3",
    OPENROUTER_API_KEY: "4", MISTRAL_API_KEY: "5", OLLAMA_URL: "http://x",
  };
  assert.deepEqual(configuredProviders(all), ["gemini", "groq", "nvidia", "openrouter", "mistral", "ollama"]);
});

test("uses first configured provider when healthy", async () => {
  const calls = [];
  const fakeFetch = async (url) => { calls.push(url); return okResponse("hi from gemini"); };
  const out = await chat([{ role: "user", content: "hi" }], {
    env: { GEMINI_API_KEY: "g", GROQ_API_KEY: "q" }, fetchImpl: fakeFetch,
  });
  assert.equal(out.provider, "gemini");
  assert.equal(out.reply, "hi from gemini");
  assert.equal(calls.length, 1);
});

test("falls through to next provider on 429", async () => {
  let n = 0;
  const fakeFetch = async () => (++n === 1 ? errResponse(429) : okResponse("hi from groq"));
  const out = await chat([{ role: "user", content: "hi" }], {
    env: { GEMINI_API_KEY: "g", GROQ_API_KEY: "q" }, fetchImpl: fakeFetch,
  });
  assert.equal(out.provider, "groq");
  assert.deepEqual(out.attempts, [{ provider: "gemini", status: 429 }]);
});

test("walks the whole chain: gemini 500, groq 429, nvidia network error, openrouter empty -> mistral answers", async () => {
  let n = 0;
  const fakeFetch = async () => {
    n++;
    if (n === 1) return errResponse(500);
    if (n === 2) return errResponse(429);
    if (n === 3) throw new Error("timeout");
    if (n === 4) return { ok: true, status: 200, json: async () => ({ choices: [] }) };
    return okResponse("answer from mistral");
  };
  const out = await chat([{ role: "user", content: "hi" }], {
    env: { GEMINI_API_KEY: "1", GROQ_API_KEY: "2", NVIDIA_API_KEY: "3", OPENROUTER_API_KEY: "4", MISTRAL_API_KEY: "5" },
    fetchImpl: fakeFetch,
  });
  assert.equal(out.provider, "mistral");
  assert.equal(out.attempts.length, 4);
});

test("throws with attempts when all providers fail", async () => {
  const fakeFetch = async () => errResponse(500);
  await assert.rejects(
    () => chat([{ role: "user", content: "hi" }], { env: { GROQ_API_KEY: "q" }, fetchImpl: fakeFetch }),
    (e) => e.attempts.length === 1 && e.attempts[0].provider === "groq"
  );
});

test("nvidia uses its own base url and bearer auth", async () => {
  let seen;
  const fakeFetch = async (url, opts) => { seen = { url, opts }; return okResponse("nv reply"); };
  const out = await chat([{ role: "user", content: "hi" }], {
    env: { NVIDIA_API_KEY: "nv" }, fetchImpl: fakeFetch,
  });
  assert.equal(out.provider, "nvidia");
  assert.equal(seen.url, "https://integrate.api.nvidia.com/v1/chat/completions");
  assert.equal(seen.opts.headers.Authorization, "Bearer nv");
});

test("ollama provider uses base URL without auth", async () => {
  let seen;
  const fakeFetch = async (url, opts) => { seen = { url, opts }; return okResponse("local reply"); };
  const out = await chat([{ role: "user", content: "hi" }], {
    env: { OLLAMA_URL: "https://abc.trycloudflare.com/" }, fetchImpl: fakeFetch,
  });
  assert.equal(out.provider, "ollama");
  assert.equal(seen.url, "https://abc.trycloudflare.com/v1/chat/completions");
  assert.equal(seen.opts.headers.Authorization, undefined);
});
