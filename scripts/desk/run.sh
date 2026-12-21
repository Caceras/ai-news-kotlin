#!/usr/bin/env bash
set -euo pipefail
before="$RUNNER_TEMP/edition-before.json"
cp content/posts.json "$before"
env -u GH_TOKEN bash scripts/desk/ingest.sh
bash scripts/desk/audio.sh
env -u GH_TOKEN python scripts/desk/delivery.py prepare "$before"
git add content/posts.json content/media
if ! git diff --cached --quiet; then
  git config user.name 'github-actions[bot]'
  git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
  git commit -m 'Publish the narrated edition'
  git push origin HEAD:main
fi
env -u GH_TOKEN python scripts/desk/delivery.py verify "$before"
