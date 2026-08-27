#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
BRANCH="$(git branch --show-current)"
gh pr merge --merge --delete-branch
git checkout main
git pull --ff-only origin main
git branch -d "$BRANCH" 2>/dev/null || true
echo "Merged and cleaned. On main."
