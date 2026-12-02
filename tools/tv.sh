#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# MyTV Live helper for a TV on your network. Reads TV_HOST/TV_ADB_PORT/JAVA_HOME/ADB from ../.env (git-ignored).
#   tools/tv.sh connect|build|install|launch|shot [file]|key KEYCODE...|log|uninstall
# Only one Gradle build at a time on this PC: "build" waits while another Gradle build runs.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
[ -f "$ROOT/.env" ] && set -a && . "$ROOT/.env" && set +a
ADB="${ADB:-adb}"
DEV="${TV_HOST:?set TV_HOST in .env}:${TV_ADB_PORT:-5555}"
A() { "$ADB" -s "$DEV" "$@"; }
PKG=com.tinteractive.mytvlive
APK="$ROOT/android/app/build/outputs/apk/release/app-release.apk"
[ -f "$APK" ] || APK="${APK%.apk}-unsigned.apk"    # no signing key configured

# True while another Gradle build (any project) is running on this PC: every running build has a wrapper client
# process; an idle daemon (waiting for the next build) does not count.
other_build() {
  powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | ForEach-Object { \$_.CommandLine }" 2>/dev/null \
    | grep -E "gradle-wrapper.jar|GradleWrapperMain" | grep -q .
}

case "${1:-}" in
  connect)  "$ADB" connect "$DEV"; "$ADB" devices -l ;;
  build)
    while other_build; do echo "Another Gradle build is running; waiting…"; sleep 20; done
    (cd "$ROOT/android" && ./gradlew${OS:+.bat} --no-daemon -q :app:assembleRelease) && ls -la "$ROOT/android/app/build/outputs/apk/release/" ;;
  install)  A install -r "$APK" ;;
  launch)   A shell am start -W -n $PKG/.MainActivity ;;
  shot)     OUT="${2:-$ROOT/private/shots/screencap.png}"; mkdir -p "$(dirname "$OUT")"; A exec-out screencap -p > "$OUT" && echo "$OUT" ;;
  key)      shift; for k in "$@"; do A shell input keyevent "$k"; sleep 0.4; done ;;
  log)      A logcat -d -t 300 | grep -iE "mytvlive|AndroidRuntime" || true ;;
  uninstall) A uninstall $PKG ;;
  *) sed -n '2,4p' "$0"; exit 1 ;;
esac
