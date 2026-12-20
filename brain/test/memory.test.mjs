import test from "node:test";
import assert from "node:assert/strict";
import {
  extractRemember, memoryBlock, loadMemory, addMemory, loadHistory, saveMessages, supabaseConfig,
} from "../lib/supabase.js";
import { chat } from "../lib/providers.js";

test("extractRemember catches remember / personal facts", () => {
  assert.equal(extractRemember("remember that my sister is named Ama"), "my sister is named Ama");
  assert.equal(extractRemember("Remember: I hate onions"), "I hate onions");
  assert.equal(extractRemember("my name is Mbiganyi"), "my name is Mbiganyi");
  assert.equal(extractRemember("i live in Gaborone"), "i live in Gaborone");
  assert.equal(extractRemember("open WhatsApp"), null);
});

test("memoryBlock formats memories for the prompt", () => {
  assert.equal(memoryBlock([]), "");
  assert.match(memoryBlock(["my name is X", "likes tea"]), /- my name is X\n- likes tea/);
});

test("supabaseConfig needs url + key", () => {
  assert.equal(supabaseConfig({}), null);
  assert.equal(supabaseConfig({ SUPABASE_URL: "https://x", SUPABASE_ANON_KEY: "k" }).key, "k");
  assert.equal(supabaseConfig({ SUPABASE_URL: "https://x/", SUPABASE_SERVICE_ROLE_KEY: "s" }).url, "https://x");
});

const env = { SUPABASE_URL: "https://proj.supabase.co", SUPABASE_SERVICE_ROLE_KEY: "svc" };

test("loadMemory queries most recent and returns oldest-first", async () => {
  let seenUrl;
  const fakeFetch = async (url) => {
    seenUrl = url;
    return { ok: true, text: async () => JSON.stringify([{ content: "newest" }, { content: "oldest" }]) };
  };
  const out = await loadMemory("default", 12, env, fakeFetch);
  assert.deepEqual(out, ["oldest", "newest"]);
  assert.match(seenUrl, /pelo_memory\?user_id=eq\.default/);
  assert.match(seenUrl, /order=created_at\.desc&limit=12/);
});

test("addMemory posts content", async () => {
  let body;
  const fakeFetch = async (url, opts) => { body = JSON.parse(opts.body); return { ok: true, text: async () => "" }; };
  await addMemory("default", "likes tea", env, fakeFetch);
  assert.deepEqual(body, { user_id: "default", content: "likes tea" });
});

test("loadHistory returns oldest-first", async () => {
  const fakeFetch = async () => ({ ok: true, text: async () => JSON.stringify([
    { role: "assistant", content: "b" }, { role: "user", content: "a" },
  ]) });
  const out = await loadHistory("c1", 20, env, fakeFetch);
  assert.deepEqual(out, [{ role: "user", content: "a" }, { role: "assistant", content: "b" }]);
});

test("saveMessages inserts turns", async () => {
  let body;
  const fakeFetch = async (url, opts) => { body = JSON.parse(opts.body); return { ok: true, text: async () => "" }; };
  await saveMessages("c1", "default", [{ role: "user", content: "hi" }, { role: "assistant", content: "hello" }], env, fakeFetch);
  assert.equal(body.length, 2);
  assert.equal(body[0].conversation_id, "c1");
  assert.equal(body[1].role, "assistant");
});

test("chat still works when memory/supabase env is absent", async () => {
  const fakeFetch = async () => ({ ok: true, status: 200, json: async () => ({ choices: [{ message: { content: "ok" } }] }) });
  const out = await chat([{ role: "user", content: "hi" }], { env: { GROQ_API_KEY: "q" }, fetchImpl: fakeFetch });
  assert.equal(out.reply, "ok");
});
