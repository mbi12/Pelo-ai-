import { chat } from "../lib/providers.js";
import { systemPrompt } from "../lib/persona.js";
import {
  supabaseConfig, loadMemory, addMemory, loadHistory, saveMessages,
  extractRemember, memoryBlock,
} from "../lib/supabase.js";

function lastUserText(messages) {
  for (let i = messages.length - 1; i >= 0; i--) {
    if (messages[i].role === "user") return String(messages[i].content || "");
  }
  return "";
}

export default async function handler(req, res) {
  if (req.method !== "POST") return res.status(405).json({ error: "POST only" });

  const body = req.body || {};
  const userId = String(body.userId || "default");
  const conversationId = String(body.conversationId || "default");

  // Accept either { text } or { messages: [...] }
  let incoming = Array.isArray(body.messages) ? body.messages : null;
  if (!incoming && typeof body.text === "string" && body.text.trim()) {
    incoming = [{ role: "user", content: body.text.trim() }];
  }
  if (!incoming || incoming.length === 0) return res.status(400).json({ error: "text or messages[] required" });

  const userText = lastUserText(incoming);
  const hasSupabase = !!supabaseConfig();

  // ---- memory + history (best effort; never breaks the reply) ----
  let memories = [];
  let history = [];
  if (hasSupabase) {
    try { memories = await loadMemory(userId); } catch (e) { console.error("memory load", e.message); }
    try { history = await loadHistory(conversationId); } catch (e) { console.error("history load", e.message); }
  }

  // "remember ..." -> save it right away
  const toRemember = extractRemember(userText);
  if (toRemember && hasSupabase) {
    try {
      await addMemory(userId, toRemember);
      memories = [...memories, toRemember].slice(-12);
    } catch (e) { console.error("memory save", e.message); }
  }

  // Conversation sent to the model: stored history + this turn (avoid duplicating the last user turn)
  const prior = history.length && history[history.length - 1]?.role === "user" &&
    history[history.length - 1]?.content === userText ? history.slice(0, -1) : history;
  const messages = [...prior, ...incoming];

  const sys = [systemPrompt(), memoryBlock(memories)].filter(Boolean).join("\n\n");

  try {
    const out = await chat(messages, { system: sys });
    if (hasSupabase) {
      try {
        await saveMessages(conversationId, userId, [
          ...(incoming.length === 1 && userText ? [{ role: "user", content: userText }] : incoming),
          { role: "assistant", content: out.reply },
        ]);
      } catch (e) { console.error("history save", e.message); }
    }
    res.status(200).json({
      ...out,
      conversationId,
      memoryUsed: memories.length,
      historyUsed: prior.length,
      remembered: toRemember || null,
    });
  } catch (e) {
    res.status(503).json({
      error: "No AI provider is configured yet. Add a free key (GEMINI_API_KEY or GROQ_API_KEY) in Vercel settings.",
      attempts: e.attempts || [],
    });
  }
}
