// Friendly status page at the root URL (https://pelo-brain.vercel.app/)
import { configuredProviders } from "../lib/providers.js";
import { supabaseConfig } from "../lib/supabase.js";
import { creatorName } from "../lib/persona.js";

export default function handler(req, res) {
  const providers = configuredProviders();
  const memory = supabaseConfig() ? "on" : "off";
  res.setHeader("Content-Type", "text/html; charset=utf-8");
  res.status(200).send(`<!doctype html>
<html><head><meta name="viewport" content="width=device-width,initial-scale=1"><title>Pelo Brain</title>
<style>body{font-family:system-ui,sans-serif;padding:24px;max-width:560px;margin:auto;line-height:1.5}
code{background:#f2f2f2;padding:2px 6px;border-radius:6px}li{margin:4px 0}</style></head>
<body>
<h2>Pelo Brain is running ✅</h2>
<p>Created by ${creatorName()}.</p>
<ul>
  <li><b>Brains ready:</b> ${providers.length ? providers.join(", ") : "none yet — add an API key in Vercel"}</li>
  <li><b>Memory:</b> ${memory}</li>
</ul>
<p>Endpoints: <code>/health</code> · <code>/memory</code> · <code>POST /chat</code> · <code>POST /transcribe</code></p>
</body></html>`);
}
