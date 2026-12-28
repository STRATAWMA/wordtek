#!/usr/bin/env bash
# Extract libtdjson.so (and libc++_shared.so when present) from a TDLib AAR
# into app/src/main/jniLibs/<abi>/.
#
# Usage: ./tools/install-tdlib.sh /path/to/tdlib.aar
set -euo pipefail

aar="${1:-}"
if [[ -z "$aar" || ! -f "$aar" ]]; then
    echo "usage: $0 /path/to/tdlib.aar" >&2
    exit 2
fi

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
dest="$root/app/src/main/jniLibs"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

unzip -q "$aar" -d "$work"

found=0
for abi_dir in "$work"/jni/*/; do
    [[ -d "$abi_dir" ]] || continue
    abi="$(basename "$abi_dir")"
    for lib in libtdjson.so libc++_shared.so; do
        if [[ -f "$abi_dir/$lib" ]]; then
            mkdir -p "$dest/$abi"
            cp "$abi_dir/$lib" "$dest/$abi/$lib"
            echo "installed $abi/$lib ($(du -h "$dest/$abi/$lib" | cut -f1))"
            [[ "$lib" == libtdjson.so ]] && found=1
        fi
    done
done

if [[ "$found" -eq 0 ]]; then
    echo "no libtdjson.so inside the AAR; is this really a TDLib build?" >&2
    exit 1
fi

echo
echo "Done. Rebuild with:  ./gradlew :app:assembleRelease"
