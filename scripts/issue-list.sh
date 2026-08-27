#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
gh issue list --limit 30
