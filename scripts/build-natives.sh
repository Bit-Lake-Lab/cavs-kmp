#!/usr/bin/env bash
# For maintainers with access to the CAVS Mesh runtime's source: build the
# runtime's binaries at the commit in natives/MESH_COMMIT and place them where
# the SDK's build reads them (see scripts/lib/natives.sh for the paths).
#
# Everyone else: scripts/fetch-natives.sh downloads the same binaries, prebuilt
# and checksummed, from this repository's GitHub Releases.
#
#   scripts/build-natives.sh              build at the pinned commit and place
#   scripts/build-natives.sh --no-build   place what the runtime's out/sdk/ already holds
#
# The runtime's source comes from $CAVS_MESH_DIR when set (a checkout at that
# commit), else from a clone kept in .natives/cavs-mesh (gitignored), made
# from $CAVS_MESH_REPO (a git URL you can read; there is no default). The
# runtime's scripts/build-sdk.sh builds the binaries into its out/sdk/.
#
# Environment: CAVS_MESH_ALLOW_OTHER=1 accepts a $CAVS_MESH_DIR at another
# commit (a branch being tested); CARGO_TARGET_DIR is passed through.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=scripts/lib/natives.sh
. "$root/scripts/lib/natives.sh"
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
    if [ -z "${CAVS_MESH_REPO:-}" ]; then
      echo "set CAVS_MESH_DIR (a runtime checkout) or CAVS_MESH_REPO (its git URL)." >&2
      echo "Without access to the runtime's source, use scripts/fetch-natives.sh." >&2
      exit 1
    fi
    mkdir -p "$root/.natives"
    git clone "$CAVS_MESH_REPO" "$mesh"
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

echo "natives from the runtime at $(git -C "$mesh" rev-parse --short HEAD):"
natives_place "$root" "$sdk" "$(git -C "$mesh" rev-parse HEAD)"
