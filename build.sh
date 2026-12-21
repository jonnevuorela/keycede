#!/usr/bin/env bash
# Builds dist/keycede.apk with aapt2 + javac + d8 + apksigner (no Gradle needed).
#
# Requirements:
#   - JDK 17+ (JAVA_HOME, or javac/jarsigner on PATH)
#   - Android build-tools 34 (ANDROID_BUILD_TOOLS)
#   - Android platform android.jar (ANDROID_PLATFORM_JAR)
#   - zip
#
# Signing:
#   KEYCEDE_KEYSTORE      default ~/.config/keycede/release.keystore
#   KEYCEDE_KEYSTORE_PASS default keycede
#   KEYCEDE_KEY_ALIAS     default keycede
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP="$ROOT/app"
BUILD="$ROOT/build"
DIST="$ROOT/dist"

find_tool_dir() {
  local candidate
  for candidate in "$@"; do
    if [[ -n "$candidate" && -x "$candidate/aapt2" ]]; then
      echo "$candidate"
      return 0
    fi
  done
  return 1
}

find_platform_jar() {
  local candidate
  for candidate in "$@"; do
    if [[ -n "$candidate" && -f "$candidate" ]]; then
      echo "$candidate"
      return 0
    fi
  done
  return 1
}

if [[ -z "${BUILD_TOOLS:-}" ]]; then
  BUILD_TOOLS="$(find_tool_dir \
    /tmp/opencode/moonfinkey/toolchain/android-14 \
    "${ANDROID_HOME:-}/build-tools/34.0.0" \
    /opt/android-sdk/build-tools/34.0.0 \
    "$HOME/Android/Sdk/build-tools/34.0.0" \
    /opt/android-sdk/build-tools/* 2>/dev/null || true)" || {
      echo "Could not find Android build-tools. Set ANDROID_BUILD_TOOLS." >&2
      exit 1
    }
fi

if [[ -z "${PLATFORM_JAR:-}" ]]; then
  PLATFORM_JAR="$(find_platform_jar \
    /tmp/opencode/moonfinkey/toolchain/android-34/android.jar \
    "${ANDROID_HOME:-}/platforms/android-34/android.jar" \
    /opt/android-sdk/platforms/android-34/android.jar \
    "$HOME/Android/Sdk/platforms/android-34/android.jar" \
    /opt/android-sdk/platforms/*/android.jar 2>/dev/null || true)" || {
      echo "Could not find android.jar. Set ANDROID_PLATFORM_JAR." >&2
      exit 1
    }
fi

if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME:-}/bin/javac" ]]; then
  JAVA_HOME=""
  for candidate in \
    /tmp/opencode/moonfinkey/jdk/jdk-21* \
    "$HOME/.local/share/keycede/jdk/jdk-21"* \
    /usr/lib/jvm/java-*; do
    if [[ -x "$candidate/bin/javac" ]]; then
      JAVA_HOME="$candidate"
      break
    fi
  done
  if [[ -z "$JAVA_HOME" ]]; then
    echo "Could not find a JDK. Set JAVA_HOME." >&2
    exit 1
  fi
fi
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

KEYSTORE="${KEYCEDE_KEYSTORE:-$HOME/.config/keycede/release.keystore}"
KEYSTORE_PASS="${KEYCEDE_KEYSTORE_PASS:-keycede}"
KEY_ALIAS="${KEYCEDE_KEY_ALIAS:-keycede}"
mkdir -p "$(dirname "$KEYSTORE")"
if [[ ! -f "$KEYSTORE" ]]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  chmod 700 "$(dirname "$KEYSTORE")"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" \
    -keypass "$KEYSTORE_PASS" -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=Keycede" >/dev/null 2>&1
  chmod 600 "$KEYSTORE"
  echo "Created new signing key: $KEYSTORE (back it up!)"
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/dex" "$DIST"

"$BUILD_TOOLS/aapt2" compile --dir "$APP/res" -o "$BUILD/res.zip"
"$BUILD_TOOLS/aapt2" link -I "$PLATFORM_JAR" --manifest "$APP/AndroidManifest.xml" \
  -o "$BUILD/unaligned.apk" "$BUILD/res.zip"

javac -source 11 -target 11 -parameters -classpath "$PLATFORM_JAR" -d "$BUILD/classes" \
  $(find "$APP/src" -name '*.java')

"$BUILD_TOOLS/d8" --release --lib "$PLATFORM_JAR" --min-api 24 \
  --output "$BUILD/dex" $(find "$BUILD/classes" -name '*.class')
(cd "$BUILD/dex" && zip -q ../unaligned.apk classes.dex)

"$BUILD_TOOLS/zipalign" -f -p 4 "$BUILD/unaligned.apk" "$BUILD/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KEYSTORE_PASS" --key-pass "pass:$KEYSTORE_PASS" \
  --out "$DIST/keycede.apk" "$BUILD/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose "$DIST/keycede.apk" >/dev/null

ls -lh "$DIST/keycede.apk"
