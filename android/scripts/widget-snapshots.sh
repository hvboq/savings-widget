#!/usr/bin/env bash
# 연결된 에뮬레이터/기기에서 WidgetSnapshotTest를 실행하고 위젯 PNG를 꺼낸다.
# 사용법: ./scripts/widget-snapshots.sh [출력 폴더]   (android/ 폴더에서 실행)
set -euo pipefail
cd "$(dirname "$0")/.."

OUT="${1:-build/widget-snapshots}"
if [[ -z "$OUT" || "$OUT" == /* || "$OUT" == -* || ! "$OUT" =~ ^[A-Za-z0-9._/-]+$ || "/$OUT/" == *"/../"* || "$OUT" == "." || "$OUT" == ".." ]]; then
  echo "출력 경로는 android/ 내부의 안전한 상대 경로여야 합니다." >&2
  exit 1
fi
PKG=com.hvboq.savingswidget
LOG="$(mktemp)"
trap 'rm -f "$LOG"' EXIT

if command -v adb >/dev/null 2>&1; then
  ADB="$(command -v adb)"
else
  SDK_DIR="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
  ADB="$SDK_DIR/platform-tools/adb"
fi

if [[ ! -x "$ADB" ]]; then
  echo "adb를 찾을 수 없습니다. ANDROID_HOME 또는 PATH를 확인하세요." >&2
  exit 1
fi

ADB_ARGS=()
if [[ -n "${ANDROID_SERIAL:-}" ]]; then
  if [[ "$ANDROID_SERIAL" == -* || ! "$ANDROID_SERIAL" =~ ^[A-Za-z0-9._:@-]+$ ]]; then
    echo "유효하지 않은 ANDROID_SERIAL 형식입니다." >&2
    exit 1
  fi
  ADB_ARGS=(-s "$ANDROID_SERIAL")
else
  DEVICE_COUNT=0
  FIRST_DEVICE=""
  while IFS= read -r serial; do
    [[ -n "$serial" ]] || continue
    DEVICE_COUNT=$((DEVICE_COUNT + 1))
    if [[ -z "$FIRST_DEVICE" ]]; then
      FIRST_DEVICE="$serial"
    fi
  done < <("$ADB" devices | awk 'NR>1 && $2=="device" {print $1}')

  if [[ "$DEVICE_COUNT" -eq 0 ]]; then
    echo "연결된 Android 기기 또는 에뮬레이터가 없습니다." >&2
    exit 1
  elif [[ "$DEVICE_COUNT" -gt 1 ]]; then
    echo "여러 기기가 연결되어 있습니다. ANDROID_SERIAL 환경변수로 대상 기기를 지정하세요." >&2
    "$ADB" devices -l >&2
    exit 1
  fi

  export ANDROID_SERIAL="$FIRST_DEVICE"
  ADB_ARGS=(-s "$FIRST_DEVICE")
fi

./gradlew --no-daemon --stacktrace installDebug installDebugAndroidTest

# connectedAndroidTest는 끝나면 앱을 지워 결과 파일도 사라지므로 직접 실행한다.
"$ADB" "${ADB_ARGS[@]}" shell am instrument -w -e class "$PKG.WidgetSnapshotTest" \
  "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$LOG"
# am instrument는 테스트가 실패해도 0을 돌려줄 수 있어 출력으로 판정한다.
grep -q "^OK (" "$LOG"

# 출력 경로 및 상위 경로의 심볼릭 링크를 거부해 경로 탈출을 차단한다.
check_path=""
IFS='/' read -r -a out_parts <<< "$OUT"
for part in "${out_parts[@]}"; do
  [[ -n "$part" ]] || continue
  check_path="${check_path:+$check_path/}$part"
  if [[ -L "$check_path" ]]; then
    echo "심볼릭 링크 출력 경로는 허용되지 않습니다: $check_path" >&2
    exit 1
  fi
done

mkdir -p -- "$OUT"
rm -f -- "$OUT"/*.png
while IFS= read -r f; do
  [[ -n "$f" ]] || continue
  if [[ ! "$f" =~ ^[A-Za-z0-9][A-Za-z0-9._-]*\.png$ ]]; then
    echo "예상 형식과 다른 스냅샷 파일명을 건너뜁니다." >&2
    continue
  fi
  if [[ -L "$OUT/$f" ]]; then
    echo "심볼릭 링크 대상 파일은 허용되지 않습니다." >&2
    exit 1
  fi
  "$ADB" "${ADB_ARGS[@]}" exec-out run-as "$PKG" cat "files/snapshots/$f" > "$OUT/$f"
done < <("$ADB" "${ADB_ARGS[@]}" shell run-as "$PKG" ls files/snapshots | tr -d '\r')
if ! compgen -G "$OUT/*.png" >/dev/null; then
  echo "추출된 위젯 스냅샷 PNG가 없습니다." >&2
  exit 1
fi
ls -l -- "$OUT"
