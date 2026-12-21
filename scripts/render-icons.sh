#!/usr/bin/env bash
# Renders branding/padlab.svg to the PNG sizes the app uses (window icons, About window).
# Needs ImageMagick. The PNGs are committed, so this only needs rerunning after editing the SVG.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/src/main/resources/icons"
mkdir -p "$OUT"
for size in 16 24 32 48 64 128 256 512; do
    magick -background none -density 384 "$ROOT/branding/padlab.svg" \
        -resize "${size}x${size}" "PNG32:$OUT/padlab-$size.png"
done
echo "Rendered icons to $OUT"
