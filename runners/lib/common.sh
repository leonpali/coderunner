# Exit codes (mapped by RunStatus.fromExitCode in the backend):
#   0    success
#   100  compilation failed
#   124  time limit exceeded (compile or run)
#   *    the program's own exit code (137 = killed, e.g. OOM)
# Limitation: a program that itself exits with 100 or 124 is misreported.

STDIN=/code/stdin.txt
TIMEOUT="${RUN_TIMEOUT:-10}"
COMPILE_TIMEOUT="${COMPILE_TIMEOUT:-30}"
BUILD_DIR=$(mktemp -d /tmp/build.XXXXXX)

[ -f "$STDIN" ] || STDIN=/dev/null

# Returns 124 only if the deadline actually passed. Exit status alone can't tell a
# deadline SIGKILL from an OOM kill (both 137), so the watchdog leaves a marker file.
# Usage: run_limited <seconds> <stdin-file> <command...>
# stdin is a parameter because background jobs in sh always start with /dev/null as stdin.
run_limited() {
    limit=$1
    input=$2
    shift 2
    marker="$BUILD_DIR/deadline"
    rm -f "$marker"
    "$@" < "$input" &
    pid=$!
    (
        sleep "$limit"
        touch "$marker"
        kill -TERM "$pid" 2>/dev/null
        sleep 2
        kill -KILL "$pid" 2>/dev/null
    ) &
    watchdog=$!
    wait "$pid"
    rc=$?
    kill "$watchdog" 2>/dev/null
    [ -f "$marker" ] && return 124
    return "$rc"
}

require_source() {
    if [ ! -f "$1" ]; then
        echo "$(basename "$1") not found in /code"
        exit 100
    fi
}

compile_step() {
    run_limited "$COMPILE_TIMEOUT" /dev/null "$@" 2>&1
    code=$?
    if [ "$code" -eq 124 ]; then
        echo "Compilation exceeded ${COMPILE_TIMEOUT}s"
        exit 124
    elif [ "$code" -ne 0 ]; then
        exit 100
    fi
}

run_step() {
    run_limited "$TIMEOUT" "$STDIN" "$@"
    exit $?
}
