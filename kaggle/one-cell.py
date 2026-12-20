# Pelo — run a powerful offline model on Kaggle's free GPU (single cell version)
# 1) Right sidebar/menu: Accelerator = GPU T4 x2, Internet = On
# 2) Paste this whole cell and press Run
# 3) When it says READY, add a new cell with:  print(ask("your question here"))

import os, glob, json, time, subprocess, urllib.request, zipfile

PRESET = "qwen3-coder-30b"   # or "gpt-oss-20b"  or "qwen2.5-coder-7b"
CTX = 32768

PRESETS = {
    "qwen3-coder-30b": {"repo": "unsloth/Qwen3-Coder-30B-A3B-Instruct-GGUF", "pattern": "ud-q4_k_xl.gguf"},
    "gpt-oss-20b":     {"repo": "ggml-org/gpt-oss-20b-GGUF", "pattern": "mxfp4.gguf"},
    "qwen2.5-coder-7b": {"repo": "Qwen/Qwen2.5-Coder-7B-Instruct-GGUF", "pattern": "q4_k_m.gguf"},
}
CFG = PRESETS[PRESET]

print(subprocess.run("nvidia-smi --query-gpu=name,memory.total --format=csv,noheader || echo NO_GPU",
                     shell=True, capture_output=True, text=True).stdout.strip())
gpu_count = int(subprocess.run("nvidia-smi -L 2>/dev/null | wc -l", shell=True,
                               capture_output=True, text=True).stdout.strip() or 0)

# ---- 1. get the model (skip download if it's already attached as a Dataset) ----
attached = sorted(glob.glob("/kaggle/input/**/*.gguf", recursive=True))
if attached:
    MODEL_PATH = attached[0]
    print("using attached model:", MODEL_PATH)
else:
    subprocess.run('pip -q install -U "huggingface_hub>=0.30"', shell=True, check=True)
    from huggingface_hub import list_repo_files, hf_hub_download
    files = [f for f in list_repo_files(CFG["repo"]) if f.lower().endswith(".gguf") and "mmproj" not in f.lower()]
    matches = [f for f in files if CFG["pattern"] in f.lower()]
    single = [f for f in matches if "-0000" not in f]
    pick = (single or matches or files)[0]
    print("downloading:", pick, "from", CFG["repo"], "(this can take a while)")
    os.makedirs("/kaggle/working/models", exist_ok=True)
    MODEL_PATH = hf_hub_download(repo_id=CFG["repo"], filename=pick, local_dir="/kaggle/working/models")
print("model:", MODEL_PATH, round(os.path.getsize(MODEL_PATH) / 1e9, 2), "GB")

# ---- 2. get llama.cpp (prebuilt CUDA build, else compile) ----
BIN_DIR = "/kaggle/working/llama-bin"
existing = glob.glob(BIN_DIR + "/**/llama-server", recursive=True) + glob.glob("/kaggle/input/**/llama-server", recursive=True)
if existing:
    llama_server = existing[0]
else:
    llama_server = None
    try:
        rel = json.load(urllib.request.urlopen("https://api.github.com/repos/ggml-org/llama.cpp/releases/latest"))
        assets = [a for a in rel["assets"] if a["name"].endswith(".zip") and "ubuntu" in a["name"].lower()
                  and "cuda" in a["name"].lower() and ("x64" in a["name"].lower() or "x86_64" in a["name"].lower())]
        if assets:
            print("downloading prebuilt:", assets[0]["name"])
            os.makedirs("/tmp/llama", exist_ok=True)
            zp = "/tmp/llama/llama.zip"
            urllib.request.urlretrieve(assets[0]["browser_download_url"], zp)
            os.makedirs(BIN_DIR, exist_ok=True)
            with zipfile.ZipFile(zp) as z:
                z.extractall(BIN_DIR)
            found = glob.glob(BIN_DIR + "/**/llama-server", recursive=True)
            llama_server = found[0] if found else None
    except Exception as e:
        print("prebuilt failed:", e)
    if llama_server is None:
        print("building llama.cpp from source (10-15 min)...")
        subprocess.run("git clone --depth 1 https://github.com/ggml-org/llama.cpp /tmp/llama/src", shell=True, check=True)
        subprocess.run("cmake -S /tmp/llama/src -B /tmp/llama/build -DGGML_CUDA=ON -DLLAMA_CURL=OFF", shell=True, check=True)
        subprocess.run("cmake --build /tmp/llama/build -j 4 --target llama-server llama-cli", shell=True, check=True)
        llama_server = "/tmp/llama/build/bin/llama-server"
subprocess.run(f"chmod +x {llama_server}", shell=True)
print("llama-server:", llama_server)

# ---- 3. start the server on the GPU(s) ----
env = os.environ.copy()
env["LD_LIBRARY_PATH"] = os.path.dirname(llama_server) + ":" + env.get("LD_LIBRARY_PATH", "")
cmd = [llama_server, "-m", MODEL_PATH, "--host", "127.0.0.1", "--port", "8080",
       "-c", str(CTX), "--alias", "local", "-ngl", "99" if gpu_count else "0"]
if gpu_count > 1:
    cmd += ["--tensor-split", ",".join(["1"] * gpu_count)]
print("starting:", " ".join(cmd))
log = open("/tmp/llama-server.log", "w")
proc = subprocess.Popen(cmd, stdout=log, stderr=subprocess.STDOUT, env=env)

ready = False
for _ in range(120):
    time.sleep(5)
    try:
        urllib.request.urlopen("http://127.0.0.1:8080/health", timeout=2)
        ready = True
        break
    except Exception:
        pass
if not ready:
    print("NOT ready. Log tail:")
    print(open("/tmp/llama-server.log").read()[-2000:])
else:
    print("READY at http://127.0.0.1:8080")

# ---- 4. ask() for chat ----
def ask(prompt, system="You are a helpful assistant running offline on Kaggle.", max_tokens=1024):
    body = json.dumps({"messages": [{"role": "system", "content": system},
                                    {"role": "user", "content": prompt}],
                       "temperature": 0.7, "max_tokens": max_tokens}).encode()
    req = urllib.request.Request("http://127.0.0.1:8080/v1/chat/completions", data=body,
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=900) as r:
        return json.load(r)["choices"][0]["message"]["content"]

if ready:
    print("\nTEST:", ask("In one sentence: what model are you and what are you good at?"))
    print("\nNow add a new cell and run:  print(ask(\"your question\"))")
