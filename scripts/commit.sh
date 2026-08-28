#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
MSG="${1:?usage: commit.sh \"message\"}"
git add -A
if [[ -z "$(git status --porcelain)" ]]; then
  echo "nothing to commit"
  exit 0
fi
git status --short
git commit -m "$MSG"
