#!/system/bin/sh

# Try to fix all mess caused by one-click hide modules

if [ -d /data/misc/hide_my_applist ]
then
    ui_print "- Non-randomized config folder detected, fixing it"
    mv /data/misc/hide_my_applist /data/misc/hide_my_applist_$(tr -dc 'a-z0-9' < /dev/urandom | dd bs=1 count=16 2>/dev/null)
fi

for dir in /data/misc/hide_my_applist*
do
    [ -d "$dir" ] || continue
    ui_print "- Applying filesystem permissions for $dir"

    rm -rf "$dir/uid_scope" # remove another fork's mess

    chown system:system "$dir" \
        "$dir/log" \
        "$dir/config.json" \
        "$dir/preset_cache.json" \
        "$dir/preset_cache_v2.json" \
        "$dir/filter_count.json" \
        "$dir/status.json" \
        "$dir/maps_module_thread.txt" \
        "$dir/log/old.log" \
        "$dir/log/runtime.log" 2> /dev/null || true

    chmod 700 "$dir" "$dir/log" 2> /dev/null || true

    chmod 600 "$dir/config.json" \
        "$dir/preset_cache.json" \
        "$dir/preset_cache_v2.json" \
        "$dir/filter_count.json" \
        "$dir/status.json" \
        "$dir/maps_module_thread.txt" \
        "$dir/log/old.log" \
        "$dir/log/runtime.log" 2> /dev/null || true
done
