#!/system/bin/sh

# ref: https://github.com/PerformanC/ReZygisk/blob/main/module/src/rezygisk.sh

set -e

# INFO: This script gets moved to /data/adb/boot-completed.d/hmaoss.sh

# INFO: This script is utilized so that when HMA-OSS is disabled, it still can clean up its
#         module.prop, making it not have traces of its old status.

MODDIR=/data/adb/modules/hma_oss_zygisk
ACTION="$MODDIR/action.sh"
ACTION_BAK="$MODDIR/action.sh.bak"
DISABLE="$MODDIR/disable"
GUARD="$MODDIR/boot_guard.sh"
GUARD_STATE="$MODDIR/boot_guard.state"

# INFO: Resets HMA-OSS's module.prop to its default state which is saved upon installation.
if [ -f "$MODDIR/module.prop.bak" ]; then
    cp "$MODDIR/module.prop.bak" "$MODDIR/module.prop"
fi

if [ -f "$DISABLE" ]; then
    # INFO: The module is disabled. Drop any stale boot-guard counter so that
    #         re-enabling the module later starts from a clean slate.
    rm -f "$GUARD_STATE"

    if [ -f "$ACTION" ] && [ ! -f "$ACTION_BAK" ]; then
        mv "$ACTION" "$ACTION_BAK"
    fi
else
    if [ -f "$ACTION_BAK" ] && [ ! -f "$ACTION" ]; then
        mv "$ACTION_BAK" "$ACTION"
    fi

    (
        sleep 5

        try=1
        while [ "$try" -le 10 ]; do
            status_found=0
            for status_file in /data/misc/hide_my_applist_*/status.json; do
                if [ -f "$status_file" ] && [ -s "$status_file" ]; then
                    status_found=1
                    break
                fi
            done
            [ "$status_found" -eq 1 ] && break
            sleep 1
            try=$((try + 1))
        done

        sh "$MODDIR/update_desc.sh" || true

        # INFO: Conservative boot-failure guard; the status wait above is
        #         already done, so pass `resolved` and do not wait again.
        if [ -f "$GUARD" ]; then
            sh "$GUARD" resolved || true
        fi
    ) &
fi

true
