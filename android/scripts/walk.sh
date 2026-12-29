#!/bin/bash
# Installs the built app on the running emulator and walks through the parts named.
set -o pipefail
mkdir -p shots
adb shell 'settings put global window_animation_scale 0; settings put global transition_animation_scale 0'
case "$LOOK" in
  dark) adb shell cmd uimode night yes ;;
  large) adb shell settings put system font_scale 2.0 ;;
esac
adb install -r walk.apk && python3 -u android/scripts/walk.py shots "$@" 2>&1 | tee "shots/walk-${LOOK:-$1}.log"
