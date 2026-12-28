#!/bin/bash
# Takes it off again. The TV's own home screen comes back by itself.   ./uninstall.sh <TV address>
set -euo pipefail; adb connect "${1:?TV address}:5555"
adb -s "$1:5555" shell 'on=$(settings get secure enabled_accessibility_services); left=$(echo "$on" | tr ":" "\n" | grep -v -e "^grannysmith.tv/" -e "^null$" | paste -sd: -)
settings put secure enabled_accessibility_services "$left"; [ -n "$left" ] || settings put secure accessibility_enabled 0
pm uninstall --user 0 grannysmith.tv; input keyevent KEYCODE_HOME' </dev/null
