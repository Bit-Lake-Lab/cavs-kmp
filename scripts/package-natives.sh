#!/usr/bin/env bash
# For maintainers: pack the runtime's binaries placed in this checkout (by
# scripts/build-natives.sh) into the archives a GitHub Release carries for
# scripts/fetch-natives.sh:
#
#   <out>/cavs-kmp-natives-<version>-android.tar.gz
#   <out>/cavs-kmp-natives-<version>-jvm.tar.gz
#   <out>/cavs-kmp-natives-<version>-ios.tar.gz
#   <out>/SHA256SUMS
#
#   scripts/package-natives.sh [out dir]     (default: build/natives-bundle)
#
# The version is VERSION_NAME in gradle.properties. The placed binaries must
# come from natives/MESH_COMMIT (mesh/natives/BUILT_FROM says so). Then:
#   gh release create v<version> <out>/* --notes-file <notes>
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=scripts/lib/natives.sh
. "$root/scripts/lib/natives.sh"
out="${1:-$root/build/natives-bundle}"
version="$(sed -n 's/^VERSION_NAME=//p' "$root/gradle.properties" | tr -d '[:space:]')"
pinned="$(tr -d '[:space:]' < "$root/natives/MESH_COMMIT")"
built="$(tr -d '[:space:]' < "$root/mesh/natives/BUILT_FROM" 2>/dev/null || true)"
if [ "$built" != "$pinned" ]; then
  echo "the placed binaries come from '${built:-unknown}', natives/MESH_COMMIT pins $pinned:" >&2
  echo "run scripts/build-natives.sh first" >&2
  exit 1
fi

# No local user or group names in the archives.
if tar --version 2>/dev/null | grep -q GNU; then
  owner=(--owner=0 --group=0 --numeric-owner)
else
  owner=(--uid 0 --gid 0 --numeric-owner)
fi
mkdir -p "$out"
out="$(cd "$out" && pwd)"
stage="$out/.stage"
rm -rf "$stage"
rm -f "$out"/cavs-kmp-natives-*.tar.gz "$out/SHA256SUMS"
for p in android jvm ios; do
  bundle="$stage/cavs-kmp-natives-$version-$p"
  n=0
  while read -r from to; do
    [ "$(natives_platform_of "$from")" = "$p" ] || continue
    [ -f "$root/$to" ] || continue
    mkdir -p "$(dirname "$bundle/$from")"
    cp "$root/$to" "$bundle/$from"
    n=$((n + 1))
  done < <(natives_map)
  if [ "$n" = 0 ]; then
    echo "$p: nothing placed, skipped"
    continue
  fi
  mkdir -p "$bundle/include"
  cp "$root/mesh/src/nativeInterop/cinterop/cavs_mesh.h" "$bundle/include/cavs_mesh.h"
  cp "$root/LICENSE-BINARIES.md" "$root/THIRD-PARTY-NOTICES.txt" "$bundle/"
  echo "$pinned" > "$bundle/BUILT_FROM"
  (cd "$bundle" && find . -type f ! -name "SHA256SUMS.*" | sed 's|^\./||' | LC_ALL=C sort | while read -r f; do
    echo "$(natives_sha256 "$f")  $f"
  done > "SHA256SUMS.$p")
  name="cavs-kmp-natives-$version-$p.tar.gz"
  (cd "$stage" && COPYFILE_DISABLE=1 tar "${owner[@]}" -cf - "cavs-kmp-natives-$version-$p" | gzip -9n > "$out/$name")
  echo "$name ($(du -h "$out/$name" | cut -f1), $n binaries)"
done
(cd "$out" && for f in cavs-kmp-natives-*.tar.gz; do echo "$(natives_sha256 "$f")  $f"; done > SHA256SUMS)
rm -rf "$stage"
echo "SHA256SUMS:"
cat "$out/SHA256SUMS"
