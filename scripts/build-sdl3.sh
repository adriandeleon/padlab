#!/usr/bin/env bash
# Builds SDL3 from source for PadLab.
#
#   build-sdl3.sh                 static library for linking into the Linux native app
#   build-sdl3.sh --shared DIR    shared library (SDL3.dll / libSDL3.0.dylib / libSDL3.so.0),
#                                 copied into DIR, for shipping next to the macOS and
#                                 Windows executables
#
# The static build compiles in only what PadLab uses: joystick/gamepad, HIDAPI
# drivers, haptics, sensors and power. Video, audio, rendering, GPU, camera, dialogs
# and tray are left out, so the library has no link-time dependencies beyond libc;
# anything optional (udev, libusb, D-Bus) is loaded at runtime if present. It also
# compiles src/main/c/padlab_sdl_table.c, the table that gives Java the addresses of
# the linked-in SDL functions.
#
# Static output: build/sdl3/lib/libSDL3.a and libpadlab_sdl.a (+ headers in build/sdl3/include).
# Runs automatically from `mvn -Pnative package` on Linux. Each build is reused until
# SDL_VERSION changes; delete build/sdl3 or build/sdl3-shared to force a rebuild.
set -euo pipefail

SDL_VERSION="${SDL_VERSION:-3.4.22}"
# `pwd -W` gives C:/... paths in Git Bash on Windows, which CMake understands.
ROOT="$(cd "$(dirname "$0")/.." && (pwd -W 2>/dev/null || pwd))"
SRC="$ROOT/build/sdl3-src-$SDL_VERSION"

fetch_source() {
    if [[ ! -d "$SRC" ]]; then
        echo "Fetching SDL $SDL_VERSION source"
        git clone --quiet --depth 1 --branch "release-$SDL_VERSION" \
            https://github.com/libsdl-org/SDL.git "$SRC"
    fi
}

GENERATOR=()
command -v ninja >/dev/null && GENERATOR=(-G Ninja)

# ------------------------------------------------------------------ shared (macOS, Windows)

if [[ "${1:-}" == "--shared" ]]; then
    DEST="${2:?usage: build-sdl3.sh --shared DEST_DIR}"
    BUILD="$ROOT/build/sdl3-shared-build"
    OUT="$ROOT/build/sdl3-shared"
    if [[ "$(cat "$OUT/VERSION" 2>/dev/null)" != "$SDL_VERSION" ]]; then
        fetch_source
        rm -rf "$BUILD" "$OUT"
        cmake -S "$SRC" -B "$BUILD" "${GENERATOR[@]}" \
            -DCMAKE_BUILD_TYPE=Release \
            -DCMAKE_INSTALL_PREFIX="$OUT" \
            -DSDL_SHARED=ON -DSDL_STATIC=OFF \
            -DSDL_TEST_LIBRARY=OFF -DSDL_TESTS=OFF -DSDL_EXAMPLES=OFF
        cmake --build "$BUILD" --config Release
        cmake --install "$BUILD" --config Release >/dev/null
        echo "$SDL_VERSION" > "$OUT/VERSION"
    fi
    mkdir -p "$DEST"
    copied=0
    for lib in "$OUT"/bin/SDL3.dll "$OUT"/lib/libSDL3.0.dylib "$OUT"/lib/libSDL3.so.0; do
        [[ -f "$lib" ]] || continue   # each platform produces only one of these
        cp -L "$lib" "$DEST/"
        echo "Copied $(basename "$lib") to $DEST"
        copied=1
    done
    [[ $copied == 1 ]] || { echo "No SDL3 shared library found in $OUT" >&2; exit 1; }
    exit 0
fi

# ------------------------------------------------------------------ static (Linux)

BUILD="$ROOT/build/sdl3-build"
OUT="$ROOT/build/sdl3"

build_table() {
    cc -c -O2 -fPIC -Wall -Werror -I"$OUT/include" \
        "$ROOT/src/main/c/padlab_sdl_table.c" -o "$OUT/padlab_sdl_table.o"
    rm -f "$OUT/lib/libpadlab_sdl.a"
    ar rcs "$OUT/lib/libpadlab_sdl.a" "$OUT/padlab_sdl_table.o"
    echo "Built SDL address table: $OUT/lib/libpadlab_sdl.a"
}

if [[ -f "$OUT/lib/libSDL3.a" && "$(cat "$OUT/VERSION" 2>/dev/null)" == "$SDL_VERSION" ]]; then
    echo "SDL3 $SDL_VERSION already built in $OUT"
    build_table
    exit 0
fi

fetch_source
rm -rf "$BUILD" "$OUT"
cmake -S "$SRC" -B "$BUILD" "${GENERATOR[@]}" \
    -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
    -DCMAKE_INSTALL_PREFIX="$OUT" \
    -DSDL_SHARED=OFF -DSDL_STATIC=ON \
    -DSDL_TEST_LIBRARY=OFF -DSDL_TESTS=OFF -DSDL_EXAMPLES=OFF \
    -DSDL_AUDIO=OFF -DSDL_VIDEO=OFF -DSDL_GPU=OFF -DSDL_RENDER=OFF -DSDL_CAMERA=OFF \
    -DSDL_DIALOG=OFF -DSDL_TRAY=OFF -DSDL_IBUS=OFF -DSDL_UNIX_CONSOLE_BUILD=ON \
    -DSDL_JOYSTICK=ON -DSDL_HIDAPI=ON -DSDL_HAPTIC=ON -DSDL_SENSOR=ON -DSDL_POWER=ON \
    -DSDL_DEPS_SHARED=ON

cmake --build "$BUILD" --config Release
cmake --install "$BUILD" --config Release >/dev/null
echo "$SDL_VERSION" > "$OUT/VERSION"
echo "Built static SDL3 $SDL_VERSION in $OUT"
build_table
