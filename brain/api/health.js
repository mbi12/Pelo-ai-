import { configuredProviders } from "../lib/providers.js";

export default function handler(req, res) {
  res.status(200).json({ ok: true, service: "pelo-brain", providers: configuredProviders() });
}
