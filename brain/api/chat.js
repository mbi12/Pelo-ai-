import { chat } from "../lib/providers.js";
import { systemPrompt } from "../lib/persona.js";

export default async function handler(req, res) {
  if (req.method !== "POST") {
    res.status(405).json({ error: "POST only" });
    return;
  }
  const { messages, system } = req.body || {};
  if (!Array.isArray(messages) || messages.length === 0) {
    res.status(400).json({ error: "messages[] required" });
    return;
  }
  try {
    const out = await chat(messages, { system: system || systemPrompt() });
    res.status(200).json(out);
  } catch (e) {
    res.status(503).json({
      error: "No AI provider is configured yet. Add a free key (GEMINI_API_KEY or GROQ_API_KEY) in Vercel settings.",
      attempts: e.attempts || [],
    });
  }
}
