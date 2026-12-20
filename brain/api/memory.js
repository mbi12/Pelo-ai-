import { supabaseConfig, loadMemory, addMemory, clearMemory } from "../lib/supabase.js";

// GET  /memory?userId=default            -> list memories
// POST /memory { userId, content }       -> add one
// DELETE /memory?userId=default          -> clear all
export default async function handler(req, res) {
  const userId = String(req.query?.userId || req.body?.userId || "default");
  if (!supabaseConfig()) {
    return res.status(503).json({ error: "Memory is off: add SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY in Vercel." });
  }
  try {
    if (req.method === "GET") {
      return res.status(200).json({ memories: await loadMemory(userId, 50) });
    }
    if (req.method === "POST") {
      const content = String(req.body?.content || "").trim();
      if (!content) return res.status(400).json({ error: "content required" });
      await addMemory(userId, content);
      return res.status(200).json({ ok: true, memories: await loadMemory(userId, 50) });
    }
    if (req.method === "DELETE") {
      await clearMemory(userId);
      return res.status(200).json({ ok: true });
    }
    res.status(405).json({ error: "GET, POST or DELETE only" });
  } catch (e) {
    res.status(500).json({ error: String(e.message || e) });
  }
}
