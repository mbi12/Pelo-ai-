# Pelo

A voice assistant that controls your Android phone and does tasks autonomously — no approval
prompts for normal things, but **always pauses for money** (payments, banking apps, checkouts).

## Repo layout

| Folder | What it is |
|---|---|
| `brain/` | Cloud brain — Vercel functions with an automatic provider fallback chain (Gemini → Groq → Cerebras → OpenRouter → local Ollama). |
| `android/` | Pelo Android app (Kotlin): accessibility "hands", MoneyGuard, voice service, chat screen. |
| `kaggle/` | Notebooks to run a powerful offline model (e.g. Qwen3-Coder-30B) on Kaggle's free GPU. |
| `docs/` | Simple setup guides. |
| `.github/workflows/build-apk.yml` | Builds the APK in GitHub Actions (no PC needed). |

## How it fits together

```
phone (P40)                      internet
┌─────────────────────────┐      ┌──────────────────────────┐
│ Pelo app                │ HTTPS│ pelo-brain (Vercel)      │
│  • voice (VoiceService) ├─────►│  /transcribe (Whisper)   │
│  • hands (Accessibility│      │  /chat → provider chain  │
│    Service)             │      │  /health                 │
│  • MoneyGuard (pause)   │      └──────────────────────────┘
└─────────────────────────┘
```

- **Hands**: `PeloAccessibilityService` reads the screen and can tap, click by text, go back/home/open apps.
- **Money guard**: `MoneyGuard.kt` — banking/wallet packages + payment words/amounts (P…) → Pelo stops and asks.
- **Brains (top 5, no card needed)**: the brain tries them in order until one answers —
  1. **Gemini** (`GEMINI_API_KEY`) — generous free daily quota
  2. **Groq** (`GROQ_API_KEY`) — gpt-oss-120b, fastest; also powers voice transcription
  3. **NVIDIA NIM** (`NVIDIA_API_KEY`) — big open models, trial key
  4. **OpenRouter** (`OPENROUTER_API_KEY`) — `:free` models
  5. **Mistral** (`MISTRAL_API_KEY`) — free mode
  - plus optional **Ollama/llama.cpp** (`OLLAMA_URL`) for a local model.
  Set whatever keys you have in Vercel → Settings → Environment Variables; missing ones are skipped.
- **Creator**: Pelo says it was created by **Mbiganyi Sebele** when asked (`PELO_CREATOR_NAME` to change).
- **Local model (optional)**: run `kaggle/one-cell.py` on Kaggle, expose the server with a tunnel, set `OLLAMA_URL` in Vercel.

## Deploy the brain

Already linked: Vercel project **pelo-brain** (root `brain/`, repo `mbi12/Pelo-ai-`).
Just add an env key and it works: `GET /health` shows which providers are configured.

## Build the APK

Push to GitHub → Actions tab → **Build Pelo APK** → download the `pelo-debug-apk` artifact
→ install on the Huawei P40 (allow "install from unknown sources").

## First run on the P40

1. Open Pelo → **1. Enable accessibility** → turn Pelo on in the list.
2. **2. Speak to Pelo** → allow microphone → speak → reply appears as a notification.
3. The brain URL is pre-filled; change it on screen if needed.
4. EMUI: Settings → Battery → App launch → Pelo → manage manually → enable all (keeps the mic service alive).

## Status (v0.1)

- [x] Brain: /chat with provider fallback, /transcribe, /health
- [x] Android: accessibility service, MoneyGuard + unit tests, voice capture → brain, minimal UI
- [x] Kaggle: one-cell offline model runner + Claude Code notebook
- [ ] Action planner (turn "open WhatsApp and message Mum" into taps) — next
- [ ] Supabase action log + settings (allow/deny apps, limits)
- [ ] Built-in WebView browser for reliable web tasks
