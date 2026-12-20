import test from "node:test";
import assert from "node:assert/strict";
import { chat, configuredProviders } from "../lib/providers.js";

const okResponse = (reply) => ({ ok: true, status: 200, json: async () => ({ choices: [{ message: { content: reply } }] }) });
const errResponse = (status) => ({ ok: false, status, json: async () => ({}) });

test("skips unconfigured providers", async () => {
  assert.deepEqual(configuredProviders({ GROQ_API_KEY: "x" }), ["groq"]);
  assert.deepEqual(configuredProviders({}), []);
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

test("falls through on network error", async () => {
  let n = 0;
  const fakeFetch = async () => {
    if (++n === 1) throw new Error("boom");
    return okResponse("ok from cerebras");
  };
  const out = await chat([{ role: "user", content: "hi" }], {
    env: { GEMINI_API_KEY: "g", CEREBRAS_API_KEY: "c" }, fetchImpl: fakeFetch,
  });
  assert.equal(out.provider, "cerebras");
  assert.equal(out.attempts[0].status, "network");
});

test("throws with attempts when all providers fail", async () => {
  const fakeFetch = async () => errResponse(500);
  await assert.rejects(
    () => chat([{ role: "user", content: "hi" }], { env: { GROQ_API_KEY: "q" }, fetchImpl: fakeFetch }),
    (e) => e.attempts.length === 1 && e.attempts[0].provider === "groq"
  );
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
