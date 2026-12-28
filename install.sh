#!/bin/bash
# Installs it on a TV and gives it the Home button.   ./install.sh <TV address>
# The TV's own home screen stays installed and switched on: the Assistant shows its results inside it.
set -euo pipefail; cd "$(dirname "$0")"; A=(adb -s "${1:?TV address, such as 192.168.1.50}:5555"); W=grannysmith.tv/.HomeWatch
adb connect "$1:5555"
# A normal install, not the fast (incremental) one: with that the TV cannot keep the optimised version, and moving around lags.
"${A[@]}" install -r --no-incremental --user 0 granny-smith-tv.apk
"${A[@]}" shell "pm grant --user 0 grannysmith.tv android.permission.READ_TV_LISTINGS
cmd package compile -m speed -f grannysmith.tv
on=\$(settings get secure enabled_accessibility_services); [ \"\$on\" = null ] && on=
case \":\$on:\" in *:$W:*) ;; *) settings put secure enabled_accessibility_services \"\${on:+\$on:}$W\";; esac
settings put secure accessibility_enabled 1
am start -n grannysmith.tv/.MainActivity" </dev/null
