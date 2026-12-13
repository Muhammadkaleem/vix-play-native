#!/usr/bin/env bash
# Installs a release APK on the connected emulator and opens the parts that have broken in
# release builds before (3.4.7 crashed with a VerifyError the moment the player opened):
# the app from the launcher, then the player on a generated video. Fails if the app dies or
# logs a fatal error. Usage: scripts/ci/release-smoke.sh path/to/app-release.apk
set -euo pipefail
APK="$1"
PKG=com.devbytes.vixplayer.app
WORK="$(mktemp -d)"

adb wait-for-device
adb install -r -g "$APK"
adb logcat -c

check_alive() {
  local what="$1"
  if adb logcat -d | grep -E "FATAL EXCEPTION|java.lang.VerifyError|AndroidRuntime: Process: $PKG" ; then
    echo "::error::$what: the app crashed"; adb logcat -d | tail -200; exit 1
  fi
  if [ -z "$(adb shell pidof "$PKG" | tr -d '\r')" ]; then
    echo "::error::$what: the app isn't running"; adb logcat -d | tail -200; exit 1
  fi
  echo "ok: $what"
}

# 1. Launch from the launcher (permissions were granted at install).
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 12
check_alive "launch"

# 2. Open the player on a 20-second test video, as another app would.
# SMOKE_VIDEO=path/to/clip.mp4 uses an existing file instead (e.g. on a Mac without ffmpeg).
if [ -n "${SMOKE_VIDEO:-}" ]; then
  cp "$SMOKE_VIDEO" "$WORK/smoke.mp4"
else
  ffmpeg -loglevel error -f lavfi -i testsrc=duration=20:size=640x360:rate=30 \
    -f lavfi -i sine=frequency=440:duration=20 -shortest -c:v libx264 -pix_fmt yuv420p -c:a aac \
    "$WORK/smoke.mp4"
fi
adb shell mkdir -p /sdcard/Movies/Smoke
adb push "$WORK/smoke.mp4" /sdcard/Movies/Smoke/smoke.mp4 >/dev/null
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null
URI="$(adb shell content query --uri content://media/external/video/media --projection _id \
  --where "_display_name=\'smoke.mp4\'" | sed -n 's/.*_id=\([0-9]*\).*/\1/p' | head -1)"
adb shell am start -a android.intent.action.VIEW -t video/mp4 \
  -d "content://media/external/video/media/$URI" -n "$PKG/.MainActivity" >/dev/null
sleep 12
check_alive "player"

echo "release smoke test passed"
