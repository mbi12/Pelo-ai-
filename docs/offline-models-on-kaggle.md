# Powerful offline models inside Kaggle — simple guide

Kaggle gives you a free machine with **2 NVIDIA T4 GPUs (16 GB each)**, 29 GB RAM, 4 CPU cores.
That is enough to run real 20–30B open models. Here's what fits and how.

## Which model to pick

| Preset in notebook | Params | Size on disk | Fits on | Good for |
|---|---|---|---|---|
| `qwen3-coder-30b` (default) | 30B MoE (3B active) | ~18 GB | both T4s (32 GB) | coding, agent tasks |
| `gpt-20b` → `gpt-oss-20b` | 21B MoE (3.6B active) | ~12 GB | 1–2 T4s | general chat, reasoning |
| `qwen2.5-coder-7b` | 7B dense | ~4.7 GB | 1 T4 | quick test, fast answers |

All are open-weight (Qwen: Apache 2.0; gpt-oss: Apache 2.0 + usage policy), free download from Hugging Face — no API key needed for these.

Too big for the free T4s: 70B, gpt-oss-120b, Qwen3-Coder-Next (~44–65 GB). Those need rented GPUs or a big desktop.

## Steps
1. kaggle.com → new **Notebook**.
2. Right sidebar: **Accelerator = GPU T4 x2**, **Internet = On**, **Private**.
3. Upload `kaggle/run-offline-model.ipynb` (File → Import Notebook).
4. Run the cells in order:
   - cell 2: choose `PRESET`
   - cell 3: downloads the GGUF from Hugging Face to `/kaggle/working/models`
   - cell 4: installs llama.cpp (prebuilt CUDA, else compiles)
   - cell 5: starts `llama-server` on the GPUs
   - cell 6: test question
   - cell 8: typed chat loop
5. First run takes ~5–20 min (download) + ~1–3 min (load).

## Keeping it between sessions
- Kaggle wipes the machine when the session ends. Only `/kaggle/working` (20 GB) survives.
- So: **Save Version → Save & Run All**, then create a **private Dataset** from the output.
- Next session: **Add Input → Datasets** → attach it. Cell 2 auto-detects `/kaggle/input/**/*.gguf` and skips the download.
- Limits: 12-hour sessions, ~30 GPU hours/week, reset weekly (check Kaggle settings for your reset day).

## Using it
- Chat: the notebook's chat cell, or call the API at `http://127.0.0.1:8080/v1/chat/completions` (OpenAI-compatible, model `local`).
- Only works **while the notebook session is running** — it's a workshop, not an always-on server.
- T4 GPUs are older (no bf16, slower than modern cards) — expect usable but not blazing speed; a 30B MoE (only 3B active) is actually quite fast.

## If a model repo name fails
Open huggingface.co, search e.g. `Qwen3-Coder-30B-A3B GGUF`, copy the repo id (like `someone/Model-GGUF`) and a `.gguf` filename into the `PRESETS` dict in cell 2. Prefer single-file GGUF (not `-00001-of-00002` parts) in `Q4_K_M` / `UD-Q4_K_XL`.
