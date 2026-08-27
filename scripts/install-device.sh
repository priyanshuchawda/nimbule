#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
# shellcheck source=java-env.sh
source "$ROOT/scripts/java-env.sh"
SERIAL="${ADB_SERIAL:-1431df87}"

./gradlew :app:assembleDebug
APK="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
adb -s "$SERIAL" push "$APK" /data/local/tmp/nimbule.apk
adb -s "$SERIAL" shell pm install -r /data/local/tmp/nimbule.apk
adb -s "$SERIAL" shell monkey -p app.nimbule.debug -c android.intent.category.LAUNCHER 1
echo "Installed app.nimbule.debug"
