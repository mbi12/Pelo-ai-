# Claude Code on Kaggle — simple setup

## What you need first
1. A Kaggle account with a **verified phone number** (Settings → Phone). This unlocks the free GPU.
2. A brain for Claude Code — pick ONE:
   - **Claude Pro/Max/Team** → get a token: on a computer/phone browser, install Claude Code and run `claude setup-token`, copy the token it prints.
   - **Anthropic API key** → pay per use (not $0).
   - **$0** → skip keys and use the local-model section in the notebook (runs Qwen3-Coder-30B on Kaggle's free T4 GPUs).

> Note: the free claude.ai plan does **not** include Claude Code.

## Steps in Kaggle
1. kaggle.com → **Create → Notebook**.
2. Right sidebar: **Accelerator = GPU T4 x2**, **Internet = On**, visibility **Private**.
3. **File → Import Notebook** → upload `claude-code.ipynb` from this repo (or just copy the cells).
4. **Add-ons → Secrets** → add:
   - `CLAUDE_CODE_OAUTH_TOKEN` (if you have a Claude plan) or `ANTHROPIC_API_KEY`
   - optional `GITHUB_TOKEN` for cloning a private repo
   → tick them for this notebook.
5. Run the cells top to bottom.

## Good to know
- Kaggle has **no terminal tab** — you run commands in notebook cells. Claude Code works in headless mode there: `claude -p "your task"`.
- Installs are wiped when the session ends (12h max, 30 GPU hours/week) → rerun the cells in each new session.
- Keep work in `/kaggle/working` (20 GB survives) and push to GitHub.
- Easier alternative for interactive Claude Code: **GitHub Codespaces** (free 120 core-hours/month, real terminal in the browser, no GPU).
