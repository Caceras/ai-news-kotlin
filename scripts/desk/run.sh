#!/usr/bin/env bash
set -euo pipefail
before="$RUNNER_TEMP/edition-before.json"
cp content/posts.json "$before"
if [ -f scripts/desk/revisions.json ]; then
  env -u GH_TOKEN python scripts/desk/revise.py
  python -m pip install -q pillow==11.3.0
  git rm scripts/desk/revisions.json
else
  env -u GH_TOKEN bash scripts/desk/ingest.sh
fi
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
