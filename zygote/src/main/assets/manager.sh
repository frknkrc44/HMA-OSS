#!/system/bin/sh

PKG=org.frknkrc44.hma_oss
ACTIVITY=org.frknkrc44.hma_oss.ui.activity.MainActivity

is_hsum() {
  mode=$(cmd user is-headless-system-user-mode 2>/dev/null)
  if [ "$mode" = "true" ]
  then
    return 0
  elif [ "$mode" = "false" ]
  then
    return 1
  fi

  prop=$(getprop ro.fw.mu.headless_system_user 2>/dev/null)
  [ "$prop" = "true" ]
}

install_pkg() {
  target_user="$1"
  if ! pm install --user "$target_user" "$APK_FILE" 2>&1
  then
    ui_print "! Cannot install the manager app for user ${target_user}"
    return 1
  fi
}

launch_pkg() {
  echo "- Launching HMA-OSS manager in user "$1
  am start -n $PKG/$ACTIVITY --user $1
}

CURRENT_USER=$(am get-current-user 2>/dev/null)
case "$CURRENT_USER" in
  '' | *[!0-9]*)
    if is_hsum
    then
      CURRENT_USER=10
    else
      CURRENT_USER=0
    fi
    ;;
esac

if is_hsum && [ "$CURRENT_USER" -eq 0 ]
then
  CURRENT_USER=10
fi

# fix previous issues
if is_hsum && test -n "$(pm list packages --user 0 org.frknkrc44.hma_oss)"
then
  pm install-existing --user $CURRENT_USER org.frknkrc44.hma_oss
  pm uninstall --user 0 org.frknkrc44.hma_oss
fi

install_manager() {
  # we need to determine the manager app was installed or not at first
  installed=0
  for user in $(pm list users 2>/dev/null | sed -n 's/.*UserInfo{\([0-9][0-9]*\):.*/\1/p')
  do
    # if path detected in user then install the manager app for it (except Xiaomi's dual app space)
    if [ "$user" != "999" ] && pm path --user $user org.frknkrc44.hma_oss &> /dev/null
    then
      ui_print "- Installing manager app update for user "$user

      if install_pkg $user
      then
        installed=1
      fi
    fi
  done

  # install it into user 0 (CURRENT_USER for HSUM)
  if [ "$installed" -eq 0 ]
  then
    ui_print "- Installing manager app for ${CURRENT_USER}"

    install_pkg "$CURRENT_USER"
  fi
}

install_launch_manager() {
  for user in $(pm list users 2>/dev/null | sed -n 's/.*UserInfo{\([0-9][0-9]*\):.*/\1/p')
  do
    # if path detected in user then install the manager app for it (except Xiaomi's dual app space)
    if [ "$user" != "999" ] && pm path --user $user org.frknkrc44.hma_oss &> /dev/null
    then
      launch_pkg "$user"
      exit 0
    fi
  done

  install_pkg "$CURRENT_USER"
  launch_pkg "$CURRENT_USER"
}
