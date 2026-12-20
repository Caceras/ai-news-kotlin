#!/usr/bin/env bash
set -euo pipefail
python scripts/publish-post.py --validate
if python -c 'from scripts.desk.voice import *; exit(int(any(map(needed, json.loads(EDITION.read_text())["posts"]))))'; then
  echo 'All recordings are current.'
  exit 0
fi
python -m pip install -q kokoro-onnx==0.6.1 num2words==0.5.14 imageio-ffmpeg==0.8.2
export VOICE_DIR="$RUNNER_TEMP/heart"
mkdir -p "$VOICE_DIR"
(
  cd "$VOICE_DIR"
  for file in kokoro-v1.0.onnx voices-v1.0.bin; do
    test -s "$file" || curl -fsSL --retry 4 "https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0/$file" -o "$file"
  done
  sha256sum -c "$GITHUB_WORKSPACE/scripts/desk/weights.sha256"
)
python -u scripts/desk/voice.py
python scripts/publish-post.py --validate
