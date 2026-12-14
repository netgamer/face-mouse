#!/usr/bin/env bash
# Face Mouse — build helper
#
#   ./build-apk.sh            unit tests, then a debug APK
#   ./build-apk.sh test       JVM unit tests only
#   ./build-apk.sh apk        debug APK only
#   ./build-apk.sh release    release APK (signed only if signing env vars are set)
#   ./build-apk.sh verify     unit tests + release APK + apksigner check
#
# Requirements: JDK 17 and the Android SDK (ANDROID_HOME or sdk.dir in
# local.properties). The Gradle wrapper downloads everything else.
#
# Signing is never committed to the repository. To produce a signed release:
#   export FACE_MOUSE_KEYSTORE=/path/to/release.jks
#   export FACE_MOUSE_STORE_PASSWORD=...
#   export FACE_MOUSE_KEY_ALIAS=...
#   export FACE_MOUSE_KEY_PASSWORD=...
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"

GRADLEW="./gradlew"
if [ ! -x "$GRADLEW" ]; then
  GRADLEW="sh ./gradlew"
fi

mode="${1:-all}"

run_tests() {
  echo "== JVM unit tests (median / One-Euro / mouth click / cursor pipeline)"
  $GRADLEW --no-daemon :testDebugUnitTest
}

case "$mode" in
  test)
    run_tests
    ;;
  apk)
    echo "== Debug APK"
    $GRADLEW --no-daemon :assembleDebug
    ls -l build/outputs/apk/debug/*.apk
    ;;
  release)
    echo "== Release APK"
    $GRADLEW --no-daemon :assembleRelease
    ls -l build/outputs/apk/release/*.apk
    ;;
  verify)
    run_tests
    echo
    echo "== Release APK"
    $GRADLEW --no-daemon :assembleRelease
    apk="$(ls -1 build/outputs/apk/release/*.apk | head -1)"
    echo
    echo "== APK inspection"
    "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}/build-tools/"*/aapt2 dump badging "$apk" 2>/dev/null | sed -n '1,2p' || true
    "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}/build-tools/"*/apksigner verify --print-certs "$apk" 2>/dev/null | sed -n '1,12p' || true
    sha256sum "$apk"
    ;;
  all|*)
    run_tests
    echo
    echo "== Debug APK"
    $GRADLEW --no-daemon :assembleDebug
    ls -l build/outputs/apk/debug/*.apk
    ;;
esac
