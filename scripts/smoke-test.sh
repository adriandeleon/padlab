#!/usr/bin/env bash
# Starts a packaged PadLab, checks that it comes up and stays up, then stops it.
#
#   Linux    its window appears, with the class the menu entry names (SDL3 is linked in). Needs a
#            display (xvfb-run) and xwininfo.
#   macOS    the bundled libSDL3 is loaded in the process: the hardened runtime refuses it if it is
#            not signed with the app
#   Windows  SDL3.dll is loaded in the process
#
# Usage: smoke-test.sh <executable>
set -euo pipefail
exe="${1:?executable required}"
log="$(mktemp)"

"$exe" > "$log" 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT

# Output is captured before grep: with pipefail, grep -q closing the pipe early reads as a failure.
ready() {
    local seen
    case "$(uname -s)" in
        Linux)  seen="$(xwininfo -root -tree 2>/dev/null || true)"
                grep -q '"dev\.padlab\.PadLabApp"' <<< "$seen" ;;
        Darwin) seen="$(lsof -p "$pid" 2>/dev/null || true)"
                grep -q 'PadLab\.app/Contents/MacOS/libSDL3' <<< "$seen" ;;
        *)      seen="$(tasklist //M SDL3.dll 2>/dev/null || true)"
                grep -qi "$(basename "$exe")" <<< "$seen" ;;
    esac
}

for _ in $(seq 60); do
    kill -0 "$pid" 2>/dev/null || { cat "$log"; echo "::error::$exe exited at start"; exit 1; }
    if ready; then
        sleep 3   # long enough for a crash in the first frames to show
        kill -0 "$pid" 2>/dev/null || { cat "$log"; echo "::error::$exe crashed after starting"; exit 1; }
        cat "$log"
        echo "Smoke test passed: $exe"
        exit 0
    fi
    sleep 1
done
cat "$log"
echo "::error::$exe is running, but its window or SDL3 did not come up in 60 s"
exit 1
