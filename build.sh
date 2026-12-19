#!/usr/bin/env bash
# Build debug + release APKs. Requires JDK 17, Gradle 8.9, and Android SDK
# packages: platform 34 and build-tools 34.0.0.
set -euo pipefail
cd "$(dirname "$0")"

if ! command -v java >/dev/null 2>&1; then
  echo "ERROR: Java is not installed." >&2
  exit 1
fi
if [ -z "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}" ]; then
  echo "ERROR: Set ANDROID_HOME or ANDROID_SDK_ROOT to your Android SDK." >&2
  exit 1
fi
if [ -x ./gradlew ]; then
  GRADLE=./gradlew
elif command -v gradle >/dev/null 2>&1; then
  GRADLE=gradle
else
  echo "ERROR: Gradle is unavailable. Install Gradle 8.9 or add the Gradle wrapper." >&2
  exit 1
fi

"$GRADLE" --no-daemon --stacktrace clean assembleDebug assembleRelease
mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk dist/GlassLauncher-debug.apk
cp app/build/outputs/apk/release/app-release.apk dist/GlassLauncher-release.apk
echo "Build succeeded. APKs are in ./dist"
