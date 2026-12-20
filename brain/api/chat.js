import { chat } from "../lib/providers.js";

const SYSTEM = [
  "You are Pelo, an on-phone assistant that controls an Android phone for its owner.",
  "The owner wants autonomy: do things without asking, EXCEPT money (payments, banking), deletions,",
  "sending messages to strangers, and installing apps — for those say exactly what needs confirming.",
  "Reply briefly and plainly: one or two sentences, no markdown.",
].join(" ");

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
    const out = await chat(messages, { system: system || SYSTEM });
    res.status(200).json(out);
  } catch (e) {
    res.status(503).json({
      error: "No AI provider is configured yet. Add a free key (GEMINI_API_KEY or GROQ_API_KEY) in Vercel settings.",
      attempts: e.attempts || [],
    });
  }
}
