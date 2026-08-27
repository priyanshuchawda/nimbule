#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
TITLE="${1:?usage: pr-create.sh \"title\"}"
BODY="${2:-## Summary
- ${TITLE}

## Test plan
- [ ] ./gradlew test
- [ ] ./gradlew :app:assembleDebug
}"
git push -u origin HEAD
gh pr create --title "$TITLE" --body "$BODY" --base main
