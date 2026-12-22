#!/usr/bin/env bash
# Signs PadLab.app: the libraries in it, then the bundle, whose seal covers them.
#
#   PADLAB_MAC_IDENTITY unset or "-"   ad hoc, for development and pull-request builds
#   PADLAB_MAC_IDENTITY="Developer ID Application: Name (TEAMID)"
#                                      hardened runtime, secure timestamp and entitlements, as
#                                      notarization requires. The identity must be in a keychain on
#                                      the search list (ci-signing-credentials.sh).
#
# Usage: sign-mac.sh <PadLab.app>
set -euo pipefail
app="${1:?app bundle required}"
root="$(cd "$(dirname "$0")/.." && pwd)"
identity="${PADLAB_MAC_IDENTITY:--}"

options=(--force --sign "$identity")
if [ "$identity" != "-" ]; then
    options+=(--options runtime --timestamp --entitlements "$root/packaging/macos/entitlements.plist")
fi

# Apple's timestamp server does not always answer, so a failed signing is tried again.
sign() {
    local attempt
    for attempt in 1 2 3 4 5; do
        codesign "${options[@]}" "$1" && return 0
        [ "$attempt" -lt 5 ] || return 1
        echo "codesign failed on $1, trying again ($attempt of 5)" >&2
        sleep 5
    done
}

xattr -cr "$app"
for library in "$app"/Contents/MacOS/*.dylib; do
    if [ -f "$library" ]; then sign "$library"; fi
done
sign "$app"
codesign --verify --deep --strict --verbose=2 "$app"
