#!/usr/bin/env bash
# Builds the Android engine with the patches in go/patches applied to a copy of the WhatsApp
# library. Arguments are passed to "gomobile bind", for example:
#   tools/build_engine.sh -target=android/arm64 -androidapi 24 -o ../app/libs/engine.aar
# Paths are relative to go/. go.mod and go.sum are left as they were.
set -euo pipefail

cd "$(dirname "$0")/../go"
export GOFLAGS=-mod=mod
module=github.com/polymorfa/hypermeow

go mod download "$module"
source_dir=$(go list -m -f '{{.Dir}}' "$module")

work=$(mktemp -d)
cp go.mod go.sum "$work/"
restore() {
    cp "$work/go.mod" "$work/go.sum" .
    rm -rf "$work"
}
trap restore EXIT

cp -R "$source_dir" "$work/library"
chmod -R u+w "$work/library"
for change in patches/*.patch; do
    # a patch that no longer fits stops the build, so a fix is never dropped silently
    patch -d "$work/library" -p1 --fuzz=0 --forward --no-backup-if-mismatch < "$change"
done
go mod edit -replace "$module=$work/library"

gomobile bind -ldflags="-s -w" "$@" .
