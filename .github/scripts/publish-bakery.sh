#!/usr/bin/env bash
set -euo pipefail

for attempt in $(seq 1 12); do
  git fetch origin main
  if ! git rebase origin/main; then
    git rebase --abort
    echo "::error::Content conflict; refusing to overwrite concurrent edits."
    exit 1
  fi
  if git push origin HEAD:main; then
    exit 0
  fi
  echo "Concurrent update or temporary push failure (attempt $attempt/12); retrying."
  sleep "$((attempt * 2))"
done
echo "::error::Unable to publish after 12 attempts."
exit 1
