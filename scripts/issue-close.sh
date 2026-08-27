#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
NUM="${1:?usage: issue-close.sh <number>}"
gh issue close "$NUM"
