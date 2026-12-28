#!/system/bin/sh

MODDIR="${0%/*}"
APK_FILE="$MODDIR/manager.apk"

# reload module status first (regardless of launch outcome)
sh "$MODDIR/update_desc.sh"
echo "- Updated module status"

source "$MODDIR/manager.sh"

install_launch_manager
