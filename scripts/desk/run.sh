#!/usr/bin/env bash
set -euo pipefail
env -u GH_TOKEN bash scripts/desk/ingest.sh
bash scripts/desk/audio.sh
git add content/posts.json content/media
if git diff --cached --quiet; then exit 0; fi
git config user.name 'github-actions[bot]'
git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
git commit -m 'Publish the narrated edition'
git push origin HEAD:main
