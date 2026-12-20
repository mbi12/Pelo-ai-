// Speech-to-text via Groq Whisper (free tier) — optional.
// Body: { audio: "<base64>", mime: "audio/m4a" }
export default async function handler(req, res) {
  if (req.method !== "POST") return res.status(405).json({ error: "POST only" });
  const key = process.env.GROQ_API_KEY;
  if (!key) return res.status(503).json({ error: "GROQ_API_KEY not configured" });

  const { audio, mime = "audio/m4a" } = req.body || {};
  if (!audio) return res.status(400).json({ error: "audio (base64) required" });

  const bytes = Buffer.from(audio, "base64");
  const form = new FormData();
  form.append("file", new Blob([bytes], { type: mime }), "speech.m4a");
  form.append("model", process.env.GROQ_WHISPER_MODEL || "whisper-large-v3");
  form.append("response_format", "json");

  const r = await fetch("https://api.groq.com/openai/v1/audio/transcriptions", {
    method: "POST",
    headers: { Authorization: `Bearer ${key}` },
    body: form,
  });
  if (!r.ok) return res.status(502).json({ error: "transcription failed", status: r.status });
  const data = await r.json();
  res.status(200).json({ text: data.text || "" });
}
