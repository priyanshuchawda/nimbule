#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# shellcheck source=java-env.sh
source "$(dirname "$0")/java-env.sh"
./gradlew :app:assembleDebug
