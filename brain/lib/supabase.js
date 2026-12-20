// Tiny Supabase REST helper (no SDK needed).
// Configured when SUPABASE_URL + (SUPABASE_SERVICE_ROLE_KEY or SUPABASE_ANON_KEY) are set.

export function supabaseConfig(env = process.env) {
  const url = (env.SUPABASE_URL || "").replace(/\/$/, "");
  const key = env.SUPABASE_SERVICE_ROLE_KEY || env.SUPABASE_ANON_KEY || "";
  return url && key ? { url, key } : null;
}

async function sb(config, path, { method = "GET", body, fetchImpl = fetch, prefer } = {}) {
  const headers = {
    apikey: config.key,
    Authorization: `Bearer ${config.key}`,
    "Content-Type": "application/json",
  };
  if (prefer) headers.Prefer = prefer;
  const r = await fetchImpl(`${config.url}/rest/v1/${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!r.ok) throw new Error(`supabase ${method} ${path} -> ${r.status}`);
  const text = await r.text();
  return text ? JSON.parse(text) : null;
}

export async function loadMemory(userId, limit = 12, env = process.env, fetchImpl = fetch) {
  const c = supabaseConfig(env);
  if (!c) return [];
  const q = `pelo_memory?user_id=eq.${encodeURIComponent(userId)}&select=content&order=created_at.desc&limit=${limit}`;
  const rows = await sb(c, q, { fetchImpl });
  return (rows || []).map((r) => r.content).reverse(); // oldest first
}

export async function addMemory(userId, content, env = process.env, fetchImpl = fetch) {
  const c = supabaseConfig(env);
  if (!c) return null;
  return sb(c, "pelo_memory", {
    method: "POST", body: { user_id: userId, content }, prefer: "return=minimal", fetchImpl,
  });
}

export async function clearMemory(userId, env = process.env, fetchImpl = fetch) {
  const c = supabaseConfig(env);
  if (!c) return null;
  return sb(c, `pelo_memory?user_id=eq.${encodeURIComponent(userId)}`, { method: "DELETE", fetchImpl });
}

export async function loadHistory(conversationId, limit = 20, env = process.env, fetchImpl = fetch) {
  const c = supabaseConfig(env);
  if (!c) return [];
  const q = `pelo_messages?conversation_id=eq.${encodeURIComponent(conversationId)}&select=role,content&order=created_at.desc&limit=${limit}`;
  const rows = await sb(c, q, { fetchImpl });
  return (rows || []).reverse(); // oldest first
}

export async function saveMessages(conversationId, userId, turns, env = process.env, fetchImpl = fetch) {
  const c = supabaseConfig(env);
  if (!c) return null;
  const body = turns.map((t) => ({ conversation_id: conversationId, user_id: userId, role: t.role, content: t.content }));
  return sb(c, "pelo_messages", { method: "POST", body, prefer: "return=minimal", fetchImpl });
}

// "remember X" / "my name is X" -> should this be saved to long-term memory?
export function extractRemember(text) {
  if (!text) return null;
  const t = text.trim();
  let m = t.match(/^(?:please\s+)?remember(?:\s+that)?[:,]?\s+(.+)$/i);
  if (m && m[1].trim().length > 1) return m[1].trim();
  m = t.match(/^(?:my name is|my name's|i am|i'm|i live in|i work at|i like|i love|i hate|call me)\s+.+$/i);
  if (m) return t;
  return null;
}

export function memoryBlock(memories) {
  if (!memories || memories.length === 0) return "";
  return `Things you remember about the owner:\n- ${memories.join("\n- ")}`;
}
