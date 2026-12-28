#!/bin/bash
# Lets the home screen read show names on Stan's own pages, or stops it.   ./stan.sh <TV address> on|off
set -euo pipefail; W=grannysmith.tv/.StanWatch; T="${1:?TV address}:5555"
case "${2:-}" in on|off) ;; *) echo "say on or off"; exit 1;; esac
adb connect "$T"
adb -s "$T" shell "on=\$(settings get secure enabled_accessibility_services); [ \"\$on\" = null ] && on=
left=\$(echo \"\$on\" | tr ':' '\n' | grep -v -e '^$W\$' -e '^\$' | paste -sd: -)
[ $2 = on ] && left=\"\${left:+\$left:}$W\"
settings put secure enabled_accessibility_services \"\$left\"; settings get secure enabled_accessibility_services" </dev/null
