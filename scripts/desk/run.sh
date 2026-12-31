#!/usr/bin/env bash
# Narrates new or corrected stories and checks that the public edition is what the app will read.
# Stories themselves are written by the daily edition task (docs/NEWSROOM.md).
set -euo pipefail
before="$RUNNER_TEMP/edition-before.json"
cp content/posts.json "$before"
python -m pip install -q pillow==11.3.0
env -u GH_TOKEN python scripts/desk/tests.py
bash scripts/desk/audio.sh
env -u GH_TOKEN python scripts/desk/delivery.py prepare "$before"
git add content/posts.json
if ! git diff --cached --quiet; then
  git config user.name 'github-actions[bot]'
  git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
  git commit -m 'Add narration'
  git pull --rebase -q origin main
  git push origin HEAD:main
fi
env -u GH_TOKEN python scripts/desk/delivery.py verify "$before"
