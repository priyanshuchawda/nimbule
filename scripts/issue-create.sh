#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
TITLE="${1:?usage: issue-create.sh \"title\" [body]}"
BODY="${2:-}"
if [[ -n "$BODY" ]]; then
  gh issue create --title "$TITLE" --body "$BODY"
else
  gh issue create --title "$TITLE" --body "Track in Nimbule."
fi
