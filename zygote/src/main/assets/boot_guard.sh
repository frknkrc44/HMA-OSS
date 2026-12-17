#!/system/bin/sh

# INFO: Conservative boot-failure guard for HMA-OSS Zygisk.
#
# Invoked from hmaoss.sh (installed to /data/adb/boot-completed.d/hmaoss.sh)
# near the end of the boot-completed stage, in the background. It can also be
# run by hand: `sh boot_guard.sh` waits for the status file first, while
# `sh boot_guard.sh resolved` assumes the caller already waited.
#
# Rules (deliberately conservative):
#   workMode=1 (loaded)            -> healthy, reset counter to 0
#   workMode=2 (sick), 3 (loading),
#   0 (unknown), unparseable/empty -> neutral, counter unchanged
#   workMode=4 (crashed)           -> failure, counter +1
#   no status.json after waiting   -> failure, counter +1
#   all files mode=4 only          -> failure, counter +1 (a healthy/neutral
#                                     file anywhere means we do not count)
# After 3 consecutive failures the module's `disable` file is created so the
# next boot does not load the module. Nothing else is modified or deleted.
# When the module is already disabled the counter is cleared, so re-enabling
# starts from a fresh state. Updates/installs also clear it
# (see customize.d/40-setup-module-status.sh).
#
# Known limitation: this runs at boot-completed. A hard bootloop where
# boot-completed never runs (or the status dir never appears while the device
# loops before that stage) cannot be detected or stopped by this script.

# Resolve the module directory even when invoked as `sh boot_guard.sh` (no slash).
if [ "${0%/*}" = "$0" ]; then
    MODDIR="$(pwd)"
else
    MODDIR="${0%/*}"
fi
DISABLE="$MODDIR/disable"
STATE="$MODDIR/boot_guard.state"
LOG="$MODDIR/boot_guard.log"
MAX_FAILURES=3

log_msg() {
    ts=$(date '+%Y-%m-%d %H:%M:%S' 2>/dev/null) || ts="?"
    printf '%s [boot_guard] %s\n' "$ts" "$1" >> "$LOG" 2>/dev/null || true

    lines=$(wc -l < "$LOG" 2>/dev/null) || lines=0
    case "$lines" in
        ''|*[!0-9]*) lines=0 ;;
    esac
    if [ "$lines" -gt 200 ]; then
        if tail -n 100 "$LOG" > "$LOG.tmp.$$" 2>/dev/null; then
            mv -f "$LOG.tmp.$$" "$LOG" 2>/dev/null || rm -f "$LOG.tmp.$$"
        else
            rm -f "$LOG.tmp.$$"
        fi
    fi
}

# Module disabled: clear the counter so a later re-enable gets a fresh start.
if [ -f "$DISABLE" ]; then
    rm -f "$STATE"
    exit 0
fi

# Wait for the service status file unless the caller already waited.
if [ "${1:-}" != "resolved" ]; then
    sleep 5
    wait_i=0
    while [ "$wait_i" -lt 10 ]; do
        found=0
        for f in /data/misc/hide_my_applist_*/status.json; do
            if [ -f "$f" ] && [ -s "$f" ]; then
                found=1
                break
            fi
        done
        [ "$found" -eq 1 ] && break
        sleep 1
        wait_i=$((wait_i + 1))
    done
fi

# Load the previous counter. Reject garbage/leading zeros to stay POSIX-safe.
fails=0
if [ -f "$STATE" ]; then
    raw=$(cat "$STATE" 2>/dev/null) || raw=""
    case "$raw" in
        ''|*[!0-9]*)
            fails=0
            ;;
        *)
            trimmed=$(printf '%s\n' "$raw" | sed 's/^0*//')
            [ -n "$trimmed" ] && fails=$trimmed || fails=0
            ;;
    esac
fi
if [ "$fails" -gt "$MAX_FAILURES" ] 2>/dev/null; then
    fails=$MAX_FAILURES
fi

# Inspect every status.json. Missing file(s) = no status.
status_seen=0
healthy=0
neutral=0
crashed=0
modes=""

for f in /data/misc/hide_my_applist_*/status.json; do
    if [ ! -f "$f" ]; then
        continue
    fi
    status_seen=1

    mode=""
    if [ -s "$f" ]; then
        mode=$(tr -d '\n\r' < "$f" 2>/dev/null | sed -n 's/.*"workMode"[[:space:]]*:[[:space:]]*\([0-9][0-9]*\).*/\1/p' | head -n 1)
    fi
    modes="$modes ${mode:-?}"

    case "$mode" in
        1) healthy=1 ;;
        4) crashed=1 ;;
        2|3|0) neutral=1 ;;
        *) neutral=1 ;;
    esac
done

save_fails() {
    tmp="$STATE.tmp.$$"
    if printf '%s\n' "$1" > "$tmp" 2>/dev/null; then
        if mv -f "$tmp" "$STATE" 2>/dev/null; then
            return 0
        fi
        rm -f "$tmp"
        return 1
    fi
    rm -f "$tmp"
    return 1
}

failure=0

if [ "$healthy" -eq 1 ]; then
    if [ "$fails" -ne 0 ] || [ -f "$STATE" ]; then
        rm -f "$STATE"
        log_msg "workMode=1 (modes:$modes): healthy, failure counter reset from $fails to 0"
    else
        log_msg "workMode=1 (modes:$modes): healthy, failure counter is 0"
    fi
elif [ "$status_seen" -eq 0 ]; then
    failure=1
    fails=$((fails + 1))
    save_fails "$fails" || log_msg "could not persist failure counter"
    log_msg "no status.json after wait: failure #$fails of $MAX_FAILURES"
elif [ "$neutral" -eq 1 ]; then
    log_msg "non-failure status (modes:$modes): failure counter left at $fails"
elif [ "$crashed" -eq 1 ]; then
    failure=1
    fails=$((fails + 1))
    save_fails "$fails" || log_msg "could not persist failure counter"
    log_msg "workMode=4 crashed (modes:$modes): failure #$fails of $MAX_FAILURES"
else
    log_msg "unexpected status state (modes:$modes): failure counter left at $fails"
fi

# After MAX_FAILURES consecutive failed boots, stop the boot loop by creating
# the module disable marker. Nothing is deleted, only the marker is added.
if [ "$failure" -eq 1 ] && [ "$fails" -ge "$MAX_FAILURES" ]; then
    if [ -f "$DISABLE" ]; then
        rm -f "$STATE"
    elif : > "$DISABLE" 2>/dev/null; then
        log_msg "created $DISABLE after $fails consecutive failed boots; module will not load next boot"
        rm -f "$STATE"
    else
        log_msg "failed to create $DISABLE; will retry next boot"
    fi
fi

exit 0
