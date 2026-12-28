#!/usr/bin/env bash
# Builds the Android engine with the patches in go/patches applied to a copy of the WhatsApp library
# (hypermeow-*.patch) and the calls library taken from our fork (MEOWCALLER_DIR, default ../meowcaller
# next to this repository; clone https://github.com/adithyanlabs/meowcaller, branch whatsgo). Arguments are passed to "gomobile bind", for example:
#   tools/build_engine.sh -target=android/arm,android/arm64 -androidapi 24 -o ../app/libs/engine.aar
# Paths are relative to go/. go.mod and go.sum are left as they were.
set -euo pipefail

cd "$(dirname "$0")/../go"
export GOFLAGS=-mod=mod

work=$(mktemp -d)
cp go.mod go.sum "$work/"
restore() {
    cp "$work/go.mod" "$work/go.sum" .
    rm -rf "$work"
}
trap restore EXIT

patch_module() {
    local module=$1 name=$2
    go mod download "$module"
    local source_dir
    source_dir=$(go list -m -f '{{.Dir}}' "$module")
    cp -R "$source_dir" "$work/$name"
    chmod -R u+w "$work/$name"
    for change in patches/"$name"-*.patch; do
        # a patch that no longer fits stops the build, so a fix is never dropped silently
        patch -d "$work/$name" -p1 --fuzz=0 --forward --no-backup-if-mismatch < "$change"
    done
    go mod edit -replace "$module=$work/$name"
}

patch_module github.com/polymorfa/hypermeow hypermeow
meowcaller_dir=${MEOWCALLER_DIR:-$(cd .. && pwd)/../meowcaller}
if [ ! -f "$meowcaller_dir/go.mod" ]; then
    echo "meowcaller fork not found at $meowcaller_dir (set MEOWCALLER_DIR)" >&2
    exit 1
fi
go mod edit -replace "github.com/purpshell/meowcaller=$(cd "$meowcaller_dir" && pwd)"

gomobile bind -ldflags="-s -w" "$@" .
