#!/usr/bin/env bash
# 연결된 에뮬레이터/기기에서 WidgetSnapshotTest를 실행하고 위젯 PNG를 꺼낸다.
# 사용법: ./scripts/widget-snapshots.sh [출력 폴더]   (android/ 폴더에서 실행)
set -euo pipefail
cd "$(dirname "$0")/.."

OUT="${1:-build/widget-snapshots}"
PKG=com.hvboq.savingswidget
LOG="$(mktemp)"

./gradlew --no-daemon --stacktrace installDebug installDebugAndroidTest

# connectedAndroidTest는 끝나면 앱을 지워 결과 파일도 사라지므로 직접 실행한다.
adb shell am instrument -w -e class "$PKG.WidgetSnapshotTest" \
  "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$LOG"
# am instrument는 테스트가 실패해도 0을 돌려줄 수 있어 출력으로 판정한다.
grep -q "^OK (" "$LOG"

mkdir -p "$OUT"
for f in $(adb shell run-as "$PKG" ls files/snapshots | tr -d '\r'); do
  adb exec-out run-as "$PKG" cat "files/snapshots/$f" > "$OUT/$f"
done
ls -l "$OUT"
