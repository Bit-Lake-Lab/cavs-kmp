#!/usr/bin/env bash
# Move the SDK to another cavs-mesh commit in one step: pin it, build and place
# the natives, and (optionally) set the SDK's version.
#
#   scripts/bump-natives.sh <cavs-mesh commit or ref> [new SDK version] [build-natives.sh options]
#
# Options after the version go to build-natives.sh (--no-build to place what
# the checkout's out/sdk/ holds; pass "" as the version to keep it).
# A ref (origin/main) is resolved to its commit in the cavs-mesh checkout
# build-natives.sh uses. A $CAVS_MESH_DIR must already be at that commit.
# Then: run the tests, commit natives/MESH_COMMIT (and
# gradle.properties), publish.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
ref="${1:?usage: scripts/bump-natives.sh <commit or ref> [version]}"
version="${2:-}"
shift $(( $# < 2 ? $# : 2 ))
mesh="${CAVS_MESH_DIR:-$root/.natives/cavs-mesh}"
if [ -d "$mesh/.git" ] || git -C "$mesh" rev-parse --git-dir >/dev/null 2>&1; then
  git -C "$mesh" fetch --quiet origin || true
  commit="$(git -C "$mesh" rev-parse "$ref^{commit}")"
else
  commit="$ref"
fi
echo "$commit" > "$root/natives/MESH_COMMIT"
echo "natives/MESH_COMMIT = $commit"
if [ -n "$version" ]; then
  sed -i.bak "s/^VERSION_NAME=.*/VERSION_NAME=$version/" "$root/gradle.properties" && rm "$root/gradle.properties.bak"
  echo "VERSION_NAME = $version"
fi
"$root/scripts/build-natives.sh" "$@"
