#!/usr/bin/env bash
set -euo pipefail
python -m pip install -q pillow==11.3.0 feedparser==6.0.14
python scripts/desk/tests.py
python scripts/desk/brands.py
dir="$RUNNER_TEMP/desk"
mkdir -p "$dir"
(
  cd "$dir"
  test -s server.tar.gz || curl -fsSL --retry 3 https://github.com/ggml-org/llama.cpp/releases/download/b13558/llama-b13558-bin-ubuntu-x64.tar.gz -o server.tar.gz
  echo '4497ece01e2e7af8559e07cd08c2f69d897534445e01dce211b3e8ee09abff3b  server.tar.gz' | sha256sum -c -
  tar xzf server.tar.gz --strip-components=1
  test -s news.gguf || curl -fsSL --retry 3 https://huggingface.co/unsloth/Qwen3-4B-Instruct-2507-GGUF/resolve/a06e946bb6b655725eafa393f4a9745d460374c9/Qwen3-4B-Instruct-2507-Q4_K_M.gguf -o news.gguf
  echo '3605803b982cb64aead44f6c1b2ae36e3acdb41d8e46c8a94c6533bc4c67e597  news.gguf' | sha256sum -c -
)
LD_LIBRARY_PATH="$dir" "$dir/llama-server" -m "$dir/news.gguf" --host 127.0.0.1 --port 8791 -c 4096 -np 1 -t 4 --no-webui > "$dir/log" 2>&1 &
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
for i in {1..60}; do
  if curl -sf http://127.0.0.1:8791/health; then break; fi
  if ! kill -0 "$server"; then tail "$dir/log"; exit 1; fi
  sleep 2
done
curl -fsS http://127.0.0.1:8791/health
python -u scripts/desk/edition.py
