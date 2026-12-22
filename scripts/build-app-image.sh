#!/usr/bin/env bash
# Puts the native executable into a jpackage app image, which build-installers.sh wraps into the
# platform's installers:
#
#   Linux    <out>/PadLab/bin/PadLab
#   macOS    <out>/PadLab.app/Contents/MacOS/PadLab, with libSDL3 beside it; signed (sign-mac.sh)
#   Windows  <out>/PadLab/PadLab.exe, with SDL3.dll and the Visual C++ runtime beside it
#
# jpackage only makes images that hold a Java runtime, so it makes a minimal one and the native
# executable then replaces its launcher; the runtime and the jar are deleted. The image stays
# jpackage's because its deb, rpm and msi bundlers need its .jpackage.xml.
#
# Run after `mvn -Pnative package`; on macOS and Windows also `build-sdl3.sh --shared target`, and
# on Windows `windows-native-deps.sh runtime target`.
#
# Usage: build-app-image.sh <native-build-dir> <version> <out-dir>
set -euo pipefail

build="${1:?native build directory required}"
version="${2:?version required}"
out="${3:?output directory required}"
root="$(cd "$(dirname "$0")/.." && pwd)"
jpackage="${JAVA_HOME:+$JAVA_HOME/bin/}jpackage"
# jpackage reads its arguments in the locale's encoding, and there are accents in them.
if [ "$(uname -s)" = Linux ]; then export LC_ALL=C.UTF-8; fi
# macOS refuses a bundle version that starts with 0: a placeholder, corrected in Info.plist below.
bundle_version="$version"

shopt -s nullglob
case "$(uname -s)" in
    Darwin)
        exe="$build/padlab"; libs=("$build"/*.dylib); icon="$root/packaging/icons/padlab.icns"
        image="$out/PadLab.app"; bin="$image/Contents/MacOS"; launcher="$bin/PadLab"
        appdir="$image/Contents/app"; runtime="$image/Contents/runtime"
        bundle_version="${version/#0./1.}"
        ;;
    Linux)
        exe="$build/padlab"; libs=("$build"/*.so "$build"/*.so.*); icon="$root/src/main/resources/icons/padlab-512.png"
        image="$out/PadLab"; bin="$image/bin"; launcher="$bin/PadLab"
        appdir="$image/lib/app"; runtime="$image/lib/runtime"
        ;;
    *)
        exe="$build/padlab.exe"; libs=("$build"/*.dll); icon="$root/packaging/icons/padlab.ico"
        image="$out/PadLab"; bin="$image"; launcher="$bin/PadLab.exe"
        appdir="$image/app"; runtime="$image/runtime"
        ;;
esac
[ -f "$exe" ] || { echo "no native executable at $exe; run mvn -Pnative package" >&2; exit 1; }

# Inside the build directory: jpackage on Windows cannot read Git Bash's /tmp paths.
input="$build/jpackage-input"
rm -rf "$input" "$image"
mkdir -p "$input" "$out"
cp "$build/padlab-$version.jar" "$input/padlab.jar"
"$jpackage" --type app-image --name PadLab --app-version "$bundle_version" --dest "$out" \
    --input "$input" --main-jar padlab.jar --main-class dev.padlab.Launcher \
    --add-modules java.base --icon "$icon" \
    --vendor "Adrián Arturo De León Saldivar" \
    --copyright "Copyright (c) 2026 Adrián Arturo De León Saldivar"

rm -rf "$runtime" "$appdir/padlab.jar" "$appdir/PadLab.cfg" \
    "$bin/libapplauncher.dylib" "$image/lib/libapplauncher.so"
rm -f "$launcher"
cp "$exe" "$launcher"
chmod 755 "$launcher"
if [ "${#libs[@]}" -gt 0 ]; then cp "${libs[@]}" "$bin/"; fi
cp "$root/LICENSE" "$root/THIRD-PARTY-NOTICES.md" "$appdir/"

case "$(uname -s)" in
    Darwin)
        [ -f "$bin/libSDL3.0.dylib" ] || { echo "no libSDL3.0.dylib in $build; run build-sdl3.sh --shared" >&2; exit 1; }
        plist="$image/Contents/Info.plist"
        /usr/libexec/PlistBuddy -c "Set :CFBundleShortVersionString $version" "$plist"
        /usr/libexec/PlistBuddy -c "Set :CFBundleVersion $version" "$plist"
        # The oldest macOS the executable was linked for, so an older Mac says so instead of
        # crashing at launch.
        minos="$(xcrun vtool -show-build "$launcher" | awk '$1 == "minos" { print $2; exit }')"
        if [ -n "$minos" ]; then
            /usr/libexec/PlistBuddy -c "Set :LSMinimumSystemVersion $minos" "$plist" ||
                /usr/libexec/PlistBuddy -c "Add :LSMinimumSystemVersion string $minos" "$plist"
        fi
        # Last: any change after signing breaks the seal.
        bash "$root/scripts/sign-mac.sh" "$image"
        ;;
    Linux) ;;
    *)
        [ -f "$bin/SDL3.dll" ] || { echo "no SDL3.dll in $build; run build-sdl3.sh --shared" >&2; exit 1; }
        java "$root/scripts/CheckWindowsDlls.java" "$image"
        ;;
esac

echo "App image: $image"
du -sh "$image"
