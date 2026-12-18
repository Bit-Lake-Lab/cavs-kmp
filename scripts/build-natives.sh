#!/usr/bin/env bash
# The runtime's binaries for the SDK, from cavs-mesh at the commit in
# natives/MESH_COMMIT:
#
#   mesh/src/androidMain/jniLibs/{arm64-v8a,x86_64}/libmesh_ffi.so   (into the AAR)
#   mesh/src/jvmMain/resources/natives/<os>-<arch>/                    (into the jar)
#   mesh/natives/{ios-arm64,ios-simulator-arm64}/libmesh_ffi.a        (into the iOS klibs)
#   mesh/src/nativeInterop/cinterop/cavs_mesh.h                       (the C ABI)
#
# cavs-mesh comes from $CAVS_MESH_DIR when set (a checkout at that commit), else
# from a clone kept in .natives/cavs-mesh (gitignored), made from
# $CAVS_MESH_REPO (git@github-personal:orelvis15/cavs-mesh.git by default).
# cavs-mesh's scripts/build-sdk.sh builds them into its out/sdk/.
#
#   scripts/build-natives.sh              build at the pinned commit and place
#   scripts/build-natives.sh --no-build   place what out/sdk/ already holds
#
# Environment: CAVS_MESH_ALLOW_OTHER=1 accepts a $CAVS_MESH_DIR at another commit
# (a branch being tested); CARGO_TARGET_DIR is passed through.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
commit="$(tr -d '[:space:]' < "$root/natives/MESH_COMMIT")"
build=1
[ "${1:-}" = "--no-build" ] && build=0

if [ -n "${CAVS_MESH_DIR:-}" ]; then
  mesh="$(cd "$CAVS_MESH_DIR" && pwd)"
  head="$(git -C "$mesh" rev-parse HEAD)"
  if [ "$head" != "$commit" ] && [ "${CAVS_MESH_ALLOW_OTHER:-0}" != 1 ]; then
    echo "$mesh is at $head, natives/MESH_COMMIT pins $commit" >&2
    echo "(check it out, or set CAVS_MESH_ALLOW_OTHER=1)" >&2
    exit 1
  fi
else
  mesh="$root/.natives/cavs-mesh"
  if [ ! -d "$mesh/.git" ]; then
    mkdir -p "$root/.natives"
    git clone "${CAVS_MESH_REPO:-git@github-personal:orelvis15/cavs-mesh.git}" "$mesh"
  fi
  if ! git -C "$mesh" cat-file -e "$commit^{commit}" 2>/dev/null; then
    git -C "$mesh" fetch origin
  fi
  git -C "$mesh" checkout --detach --quiet "$commit"
fi

if [ "$build" = 1 ]; then
  (cd "$mesh" && scripts/build-sdk.sh)
fi
sdk="$mesh/out/sdk"
[ -d "$sdk" ] || { echo "no $sdk: build it first" >&2; exit 1; }

place() { # from to
  if [ -f "$1" ]; then
    mkdir -p "$(dirname "$2")"
    cp "$1" "$2"
    echo "  $(cd "$root" && echo "${2#$root/}") ($(du -h "$2" | cut -f1))"
  fi
}
echo "natives from cavs-mesh $(git -C "$mesh" rev-parse --short HEAD):"
rm -rf "$root/mesh/src/androidMain/jniLibs" "$root/mesh/src/jvmMain/resources/natives" "$root/mesh/natives"
for abi in arm64-v8a x86_64; do
  place "$sdk/android/$abi/libmesh_ffi.so" "$root/mesh/src/androidMain/jniLibs/$abi/libmesh_ffi.so"
done
place "$sdk/darwin-aarch64/libmesh_ffi.dylib" "$root/mesh/src/jvmMain/resources/natives/darwin-aarch64/libmesh_ffi.dylib"
place "$sdk/darwin-x86_64/libmesh_ffi.dylib" "$root/mesh/src/jvmMain/resources/natives/darwin-x86_64/libmesh_ffi.dylib"
place "$sdk/linux-x86_64/libmesh_ffi.so" "$root/mesh/src/jvmMain/resources/natives/linux-x86_64/libmesh_ffi.so"
place "$sdk/linux-aarch64/libmesh_ffi.so" "$root/mesh/src/jvmMain/resources/natives/linux-aarch64/libmesh_ffi.so"
place "$sdk/windows-x86_64/mesh_ffi.dll" "$root/mesh/src/jvmMain/resources/natives/windows-x86_64/mesh_ffi.dll"
place "$sdk/ios-arm64/libmesh_ffi.a" "$root/mesh/natives/ios-arm64/libmesh_ffi.a"
place "$sdk/ios-simulator-arm64/libmesh_ffi.a" "$root/mesh/natives/ios-simulator-arm64/libmesh_ffi.a"
place "$sdk/include/cavs_mesh.h" "$root/mesh/src/nativeInterop/cinterop/cavs_mesh.h"
mkdir -p "$root/mesh/natives"
git -C "$mesh" rev-parse HEAD > "$root/mesh/natives/BUILT_FROM"
