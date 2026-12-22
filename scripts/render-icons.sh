#!/usr/bin/env bash
# Renders branding/padlab.svg to the PNG sizes the app uses (window icons, About window) and to the
# installers' icons, packaging/icons/padlab.ico (Windows) and padlab.icns (macOS).
# Needs ImageMagick and a JDK. The results are committed, so this only needs rerunning after
# editing the SVG.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/src/main/resources/icons"
mkdir -p "$OUT"
for size in 16 24 32 48 64 128 256 512; do
    magick -background none -density 384 "$ROOT/branding/padlab.svg" \
        -resize "${size}x${size}" "PNG32:$OUT/padlab-$size.png"
done
echo "Rendered icons to $OUT"

ICONS="$ROOT/packaging/icons"
mkdir -p "$ICONS"
magick "$OUT"/padlab-{16,24,32,48,64,128,256}.png "$ICONS/padlab.ico"
LARGE="$(mktemp --suffix=.png)"
trap 'rm -f "$LARGE"' EXIT
magick -background none -density 384 "$ROOT/branding/padlab.svg" -resize 1024x1024 "PNG32:$LARGE"
java "$ROOT/scripts/Icns.java" "$ICONS/padlab.icns" "ic07=$OUT/padlab-128.png" \
    "ic08=$OUT/padlab-256.png" "ic09=$OUT/padlab-512.png" "ic10=$LARGE"
echo "Rendered installer icons to $ICONS"
