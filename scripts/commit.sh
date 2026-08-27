#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
MSG="${1:?usage: commit.sh \"message\"}"
git add -A
git status --short
git commit -m "$MSG"
