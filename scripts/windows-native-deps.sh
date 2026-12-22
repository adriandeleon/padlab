#!/usr/bin/env bash
# Windows only, the two things the native build does not produce itself:
#
#   windows-native-deps.sh icon <out.res>    the app icon as a compiled resource, to link into
#                                            padlab.exe (native-image has no option for one)
#   windows-native-deps.sh runtime <dir>     the Visual C++ runtime DLLs the executable imports,
#                                            copied into <dir>. Windows does not include them;
#                                            Microsoft lets an application carry them.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
command="${1:?icon or runtime}"
target="${2:?destination required}"

case "$command" in
    icon)
        rc="$(printf '%s\n' "/c/Program Files (x86)/Windows Kits/10/bin/"*/x64/rc.exe | sort -V | tail -1)"
        mkdir -p "$(dirname "$target")"
        script="$(dirname "$target")/padlab.rc"
        # Forward slashes: a backslash starts an escape in a .rc string.
        echo "1 ICON \"$(cygpath -m "$root/packaging/icons/padlab.ico")\"" > "$script"
        # Git Bash would rewrite /nologo and /fo as paths.
        MSYS2_ARG_CONV_EXCL='*' "$rc" /nologo "/fo$(cygpath -w "$target")" "$(cygpath -w "$script")"
        ;;
    runtime)
        vswhere="/c/Program Files (x86)/Microsoft Visual Studio/Installer/vswhere.exe"
        vs="$("$vswhere" -latest -products '*' -property installationPath | tr -d '\r')"
        crt="$(printf '%s\n' "$(cygpath -u "$vs")"/VC/Redist/MSVC/*/x64/Microsoft.VC14*.CRT | sort -V | tail -1)"
        for dll in vcruntime140.dll vcruntime140_1.dll msvcp140.dll; do
            cp "$crt/$dll" "$target/"
        done
        echo "Visual C++ runtime from $crt"
        ;;
    *) echo "unknown command $command" >&2; exit 2 ;;
esac
