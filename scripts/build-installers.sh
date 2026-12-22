#!/usr/bin/env bash
# Wraps the app image from build-app-image.sh into this platform's installers:
#
#   Linux    padlab-<target>.deb and .rpm   signed later, by sign-linux-packages.sh
#   macOS    padlab-<target>.dmg            signed and notarized later, by notarize-mac.sh
#   Windows  padlab-<target>.msi            not signed
#
# PADLAB_DEB_MAINTAINER sets the email address in the deb's Maintainer field.
#
# Usage: build-installers.sh <app-image> <version> <target> <dest-dir>
#        e.g. build-installers.sh target/image/PadLab 0.1.0 linux-x64 dist
set -euo pipefail

image="${1:?app image required}"
version="${2:?version required}"
target="${3:?target required}"
dest="${4:?destination required}"
root="$(cd "$(dirname "$0")/.." && pwd)"
jpackage="${JAVA_HOME:+$JAVA_HOME/bin/}jpackage"
# jpackage reads its arguments in the locale's encoding, and there are accents in them.
if [ "$(uname -s)" = Linux ]; then export LC_ALL=C.UTF-8; fi
maintainer="${PADLAB_DEB_MAINTAINER:-adriandeleon@users.noreply.github.com}"

[ -d "$image" ] || { echo "no app image at $image" >&2; exit 1; }
# Beside the app image, not in /tmp: jpackage on Windows cannot read Git Bash's /tmp paths.
work="$(dirname "$image")/installer-work"
rm -rf "$work"
mkdir -p "$dest" "$work/out" "$work/resources"

build() {   # build <type> <icon> <jpackage options...>
    local type="$1" icon="$2"; shift 2
    echo "Building $type"
    "$jpackage" --type "$type" --app-image "$image" --name PadLab --app-version "$version" \
        --dest "$work/out" --icon "$icon" --resource-dir "$work/resources" \
        --vendor "Adrián Arturo De León Saldivar" \
        --description "Test the sticks, buttons, motion sensors and rumble of game controllers" \
        --copyright "Copyright (c) 2026 Adrián Arturo De León Saldivar" \
        --about-url "https://github.com/adriandeleon/padlab" "$@"
}

# Rebuilds jpackage's deb with the menu entry as a file it owns (see packaging/linux/postinst) and
# exactly the given dependencies: jpackage adds the build machine's own package names, such as
# libgtk-3-0t64, which other releases of Debian and Ubuntu do not have.
fix_deb() {   # fix_deb <deb> <depends>
    local tree="$work/deb" size
    dpkg-deb -R "$1" "$tree"
    sed -i "s/^Depends: .*/Depends: $2/" "$tree/DEBIAN/control"
    install -D -m 644 "$tree/opt/padlab/lib/padlab-PadLab.desktop" "$tree/usr/share/applications/padlab.desktop"
    (cd "$tree" && find . -path ./DEBIAN -prune -o -type f -printf '%P\0' | LC_ALL=C sort -z |
        xargs -0 md5sum) > "$tree/DEBIAN/md5sums"
    size=$(du -sk --exclude=DEBIAN "$tree" | cut -f1)
    sed -i "s/^Installed-Size: .*/Installed-Size: $size/" "$tree/DEBIAN/control"
    dpkg-deb --root-owner-group --build "$tree" "$1" > /dev/null
}

case "$(uname -s)" in
    Darwin)
        # hdiutil, not jpackage: jpackage's dmg wants a Java runtime inside the bundle.
        mkdir "$work/dmg"
        cp -R "$image" "$work/dmg/"
        ln -s /Applications "$work/dmg/Applications"
        # hdiutil now and then fails on GitHub's runners ("Resource busy") and passes when rerun.
        for attempt in 1 2 3 4 5; do
            hdiutil create -volname PadLab -srcfolder "$work/dmg" -fs HFS+ -format UDZO -ov \
                "$dest/padlab-$target.dmg" && break
            [ "$attempt" -lt 5 ] || { echo "::error::hdiutil failed five times" >&2; exit 1; }
            sleep 10
        done
        ;;
    Linux)
        icon="$root/src/main/resources/icons/padlab-512.png"
        # Found by name in the resource directory: the menu entry must be named after the launcher,
        # and the deb and rpm ignore --icon and ship a stock Java icon without a PadLab.png here.
        cp "$root/packaging/linux/PadLab.desktop" "$root/packaging/linux/postinst" \
            "$root/packaging/linux/prerm" "$work/resources/"
        cp "$icon" "$work/resources/PadLab.png"

        # The executable takes the newest glibc symbols of the machine it was linked on.
        glibc="$(readelf -V -W "$image/bin/PadLab" | grep -o 'GLIBC_[0-9.]*' | sort -uV | tail -1)"
        glibc="${glibc#GLIBC_}"
        # What the executable links (readelf -d), and fontconfig, which JavaFX loads by name. Debian names, with the t64 rename as an
        # alternative; for the rpm, library names, which every distribution shares.
        deb_deps="libc6 (>= $glibc), libgtk-3-0t64 | libgtk-3-0, libglib2.0-0t64 | libglib2.0-0"
        deb_deps+=", libgdk-pixbuf-2.0-0, libcairo2, libpango-1.0-0, libpangoft2-1.0-0"
        deb_deps+=", libfontconfig1, libfreetype6, libgl1, libx11-6"
        deb_deps+=", libstdc++6, zlib1g"
        rpm_deps="libc.so.6(GLIBC_$glibc)(64bit), libgtk-3.so.0()(64bit), libGL.so.1()(64bit)"
        rpm_deps+=", libX11.so.6()(64bit)"
        rpm_deps+=", libpangoft2-1.0.so.0()(64bit), libfontconfig.so.1()(64bit)"
        rpm_deps+=", libfreetype.so.6()(64bit), libstdc++.so.6()(64bit)"

        common=(--linux-package-name padlab --linux-shortcut --linux-menu-group Utility
                --license-file "$root/LICENSE")
        build deb "$icon" "${common[@]}" --linux-package-deps "$deb_deps" \
            --linux-deb-maintainer "$maintainer"
        fix_deb "$(ls "$work"/out/*.deb)" "$deb_deps"
        mv "$work"/out/*.deb "$dest/padlab-$target.deb"
        build rpm "$icon" "${common[@]}" --linux-package-deps "$rpm_deps" --linux-rpm-license-type MIT
        mv "$work"/out/*.rpm "$dest/padlab-$target.rpm"
        ;;
    *)
        icon="$root/packaging/icons/padlab.ico"
        # jpackage stores the whole main executable in the msi as its Add/Remove Programs icon.
        # overrides.wxi, which its main.wxs includes first, points that at the .ico instead.
        cat > "$work/resources/overrides.wxi" <<WXI
<?xml version="1.0" encoding="utf-8"?>
<Include xmlns="http://schemas.microsoft.com/wix/2006/wi">
  <?ifdef JpIcon ?><?undef JpIcon ?><?endif?>
  <?define JpIcon = "$(cygpath -w "$icon")" ?>
</Include>
WXI
        # Never change the upgrade UUID: it is how a new version replaces the installed one.
        build msi "$icon" --win-menu --win-menu-group PadLab --win-shortcut --win-dir-chooser \
            --win-per-user-install --win-upgrade-uuid "65f81e57-90aa-48da-9691-63d06a7b8eb3"
        mv "$work"/out/*.msi "$dest/padlab-$target.msi"
        ;;
esac
ls -la "$dest"
