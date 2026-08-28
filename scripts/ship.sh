#!/usr/bin/env bash
# One entry: other scripts do the work.
#   ./scripts/ship.sh                      # test
#   ./scripts/ship.sh --phone              # test + install on device
#   ./scripts/ship.sh "feat: …"            # test + commit if dirty + push
#   ./scripts/ship.sh "feat: …" --phone    # all of the above
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
cd "$HERE/.."

PHONE=0
MSG=""
for a in "$@"; do
  case "$a" in
    -h|--help)
      sed -n '2,7p' "$0"
      exit 0
      ;;
    --phone|--install)
      PHONE=1
      ;;
    --skip-test)
      SKIP_TEST=1
      ;;
    *)
      if [[ -n "$MSG" ]]; then
        echo "usage: ship.sh [\"commit message\"] [--phone] [--skip-test]" >&2
        exit 1
      fi
      MSG="$a"
      ;;
  esac
done
SKIP_TEST="${SKIP_TEST:-0}"

if [[ "$SKIP_TEST" -eq 0 ]]; then
  echo "== test =="
  "$HERE/test.sh"
fi

if [[ -n "$MSG" ]]; then
  if [[ -n "$(git status --porcelain)" ]]; then
    echo "== commit =="
    "$HERE/commit.sh" "$MSG"
  else
    echo "No local changes to commit."
  fi
  echo "== push =="
  "$HERE/push.sh"
fi

if [[ "$PHONE" -eq 1 ]]; then
  echo "== install =="
  "$HERE/install-device.sh"
fi

echo "Done. $(git status -sb)  $(git log -1 --format='%h %s')"
