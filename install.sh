#!/usr/bin/env bash
# Build Ad Mute and install it on an Android TV over ADB, enabling its notification listener.
#   TV_HOST=<tv ip> ./install.sh
#   TV_HOST=<tv ip> ./install.sh --uninstall
set -euo pipefail
: "${TV_HOST:?set TV_HOST to the TV IP address}"
cd "$(dirname "$0")"
ADB=${ADB:-adb}
PKG=io.github.divakar.admute
SVC="$PKG/io.github.divakar.admute.AdMuteListener"

TARGET=$TV_HOST
case "$TARGET" in *:*) ;; *) TARGET="$TARGET:5555" ;; esac
$ADB connect "$TARGET" >/dev/null
tv() { $ADB -s "$TARGET" shell "$@"; }

disable_listener() {
    local script="
cmd notification disallow_listener '$SVC' 2>/dev/null
s=\$(settings get secure enabled_notification_listeners)
s=\$(echo \":\$s:\" | sed 's#:$SVC:#:#')
s=\${s#:}; s=\${s%:}
if [ -z \"\$s\" ] || [ \"\$s\" = null ]; then
  settings delete secure enabled_notification_listeners
else
  settings put secure enabled_notification_listeners \"\$s\"
fi
"
    tv "$script"
}

enable_listener() {
    local script="
s=\$(settings get secure enabled_notification_listeners)
case \":\$s:\" in
  *\":$SVC:\"*) ;;
  *)
    if [ -z \"\$s\" ] || [ \"\$s\" = null ]; then s='$SVC'; else s=\"\$s:$SVC\"; fi
    settings put secure enabled_notification_listeners \"\$s\"
    ;;
esac
cmd notification allow_listener '$SVC' >/dev/null 2>&1
cmd appops set $PKG APP_AUTO_START allow 2>/dev/null
"
    tv "$script"
}

if [ "${1:-}" = "--uninstall" ]; then
    disable_listener
    tv "pm uninstall $PKG"
    echo "Ad Mute removed and its notification listener disabled."
    exit 0
fi

[ -f local.properties ] || { [ -n "${ANDROID_HOME:-}" ] && echo "sdk.dir=${ANDROID_HOME//\\//}" > local.properties; } || true
if [ -n "${JAVA_HOME:-}" ]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
./gradlew assembleRelease -q --console=plain

$ADB -s "$TARGET" install -r app/build/outputs/apk/release/app-release.apk
enable_listener
tv "am start -n $PKG/.MainActivity"
echo "Installed. Ad Mute is open on the TV."
