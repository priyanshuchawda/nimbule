#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
SLUG="${1:?usage: branch-new.sh <slug>}"
git fetch origin 2>/dev/null || true
git checkout main
git pull --ff-only origin main 2>/dev/null || true
git checkout -b "feat/${SLUG}"
echo "On branch feat/${SLUG}"
