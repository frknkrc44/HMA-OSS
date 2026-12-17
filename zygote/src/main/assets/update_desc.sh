#!/system/bin/sh

# Resolve the module directory even when invoked as `sh update_desc.sh` (no slash).
if [ "${0%/*}" = "$0" ]; then
    MODDIR="$(pwd)"
else
    MODDIR="${0%/*}"
fi

ORIG_DESC=$(grep "^description=" "$MODDIR/module.prop.bak" 2>/dev/null | cut -d= -f2-)
ORIG_DESC_FIX=$(printf '%s\n' "$ORIG_DESC" | sed 's/[&/\]/\\&/g')

# Pick the most meaningful status.json when several stale dirs happen to
# exist. Precedence matches boot_guard.sh: healthy (1) > neutral (2/3/0)
# > crashed (4) > unknown.
STATUS_FILE=""
MODE="0"
BEST_RANK=0

for f in /data/misc/hide_my_applist_*/status.json; do
    [ -f "$f" ] || continue
    m=""
    if [ -s "$f" ]; then
        m=$(tr -d '\n\r' < "$f" 2>/dev/null | sed -n 's/.*"workMode"[[:space:]]*:[[:space:]]*\([0-9][0-9]*\).*/\1/p' | head -n 1)
    fi
    case "$m" in
        1) rank=4 ;;
        2|3) rank=3 ;;
        0) rank=2 ;;
        4) rank=1 ;;
        *) rank=0 ;;
    esac
    if [ "$rank" -gt "$BEST_RANK" ]; then
        BEST_RANK=$rank
        STATUS_FILE=$f
        MODE=$m
    fi
done

echo "Status file: ${STATUS_FILE:-<none>}"

case "$MODE" in
    1) STATUS="[✅ System service loaded]" ;;
    2) STATUS="[⚠️ Sick mode - Disabled hooks]" ;;
    3) STATUS="[⏳ Loading]" ;;
    4) STATUS="[❌ System service crashed]"  ;;
    *) STATUS="[❓ Unknown]" ;;
esac

echo "Detected status: $STATUS"

if [ -f "$MODDIR/module.prop" ]; then
    sed -i "s/^description=.*/description=$STATUS $ORIG_DESC_FIX/" "$MODDIR/module.prop"
fi
