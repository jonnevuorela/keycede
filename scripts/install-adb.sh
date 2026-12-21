#!/usr/bin/env bash
# Installs Keycede on an Android TV over ADB and enables its accessibility service.
#
# Usage: ./scripts/install-adb.sh <tv-ip> [path-to-apk]
#   <tv-ip>       IP address of the TV (or ip:port if you forwarded another port)
#   [path-to-apk] optional local keycede.apk; downloaded from GitHub Releases if omitted
#
# The TV must have Developer options / network debugging enabled and be on the
# same network. Accept the "Allow USB debugging" prompt on the TV the first time.
set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <tv-ip> [path-to-apk]" >&2
  exit 1
fi

TARGET="$1"
APK="${2:-}"
APK_URL="https://github.com/jonnevuorela/keycede/releases/latest/download/keycede.apk"
PKG="dev.jonnevuorela.keycede"
SERVICE="$PKG/$PKG.KeycedeService"

if ! command -v adb >/dev/null 2>&1; then
  echo "adb was not found. Install Android platform-tools first." >&2
  exit 1
fi

if [[ "$TARGET" == *:* ]]; then
  SERIAL="$TARGET"
else
  SERIAL="$TARGET:5555"
  adb connect "$SERIAL" >/dev/null 2>&1 || true
fi

STATE="$(adb -s "$SERIAL" get-state 2>/dev/null || true)"
if [[ "$STATE" != "device" ]]; then
  echo "The TV at $SERIAL is not reachable/authorized." >&2
  echo "Make sure network debugging is on, accept the debugging prompt on the TV, then re-run." >&2
  exit 1
fi

TMP_APK=""
if [[ -z "$APK" ]]; then
  TMP_APK="$(mktemp -t keycede-XXXXXX.apk)"
  trap '[[ -n "$TMP_APK" ]] && rm -f "$TMP_APK"' EXIT
  echo "Downloading the latest Keycede APK..."
  curl -fsSL -o "$TMP_APK" "$APK_URL"
  APK="$TMP_APK"
fi
if [[ ! -f "$APK" ]]; then
  echo "APK not found: $APK" >&2
  exit 1
fi

echo "Installing Keycede..."
adb -s "$SERIAL" install -r "$APK"

# Launch once so the package leaves the "stopped" state, then enable the service.
adb -s "$SERIAL" shell am start -n "$PKG/.MainActivity" >/dev/null
sleep 1

CURRENT="$(adb -s "$SERIAL" shell settings get secure enabled_accessibility_services | tr -d '\r')"
if [[ "$CURRENT" == "null" ]]; then
  CURRENT=""
fi

# Drop our own entry, if present, so the next write is always a real change.
WITHOUT=""
IFS=':' read -r -a PARTS <<< "$CURRENT"
for PART in "${PARTS[@]}"; do
  if [[ -z "$PART" || "$PART" == "$SERVICE" ]]; then
    continue
  fi
  if [[ -z "$WITHOUT" ]]; then
    WITHOUT="$PART"
  else
    WITHOUT="$WITHOUT:$PART"
  fi
done

if [[ "$CURRENT" == *"$SERVICE"* ]]; then
  WITH="$CURRENT"
elif [[ -z "$WITHOUT" ]]; then
  WITH="$SERVICE"
else
  WITH="$WITHOUT:$SERVICE"
fi

# After an update Android stops the service but can leave the settings value
# unchanged. Toggling our entry (remove, then add) makes it bind again.
adb -s "$SERIAL" shell settings put secure enabled_accessibility_services "$WITHOUT"
sleep 1
adb -s "$SERIAL" shell settings put secure enabled_accessibility_services "$WITH"
adb -s "$SERIAL" shell settings put secure accessibility_enabled 1
sleep 1

BOUND=0
for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do
  if adb -s "$SERIAL" shell dumpsys accessibility | grep -q "Service\[label=Keycede"; then
    BOUND=1
    break
  fi
  sleep 0.5
done

if [[ "$BOUND" == "1" ]]; then
  echo "Done. Keycede is installed and its accessibility service is running."
else
  echo "Keycede is installed, but Android hasn't started its accessibility service yet."
  echo "Open Keycede on the TV; if it still says Off, toggle Keycede in Settings → Accessibility."
fi
echo "Open Keycede on the TV to remap a button. After future updates, re-run this script or re-enable it in Accessibility."
