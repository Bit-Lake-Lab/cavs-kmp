#!/usr/bin/env bash
# Download the CAVS Mesh runtime's prebuilt binaries for this SDK from the
# repository's GitHub Release, verify them, and place them where the build
# reads them. No access to the runtime's source is needed.
#
#   scripts/fetch-natives.sh                     every platform, for the version in gradle.properties
#   scripts/fetch-natives.sh --platform jvm      only the desktop libraries (repeatable: android, jvm, ios)
#   scripts/fetch-natives.sh --version 0.1.7     another release's bundle
#   scripts/fetch-natives.sh --from <dir>        bundles already downloaded into <dir>
#
# Each release carries one archive per platform,
# cavs-kmp-natives-<version>-<platform>.tar.gz, and SHA256SUMS over them. Every
# archive holds the binaries, include/cavs_mesh.h, BUILT_FROM (the runtime commit)
# and SHA256SUMS.<platform> over its own files. This script checks both levels,
# and that BUILT_FROM is the commit natives/MESH_COMMIT pins (--any-commit skips
# that check).
#
# Download: with the GitHub CLI when it is logged in (needed while the repository
# is private), else with curl: through the API with $GITHUB_TOKEN when it is set,
# or from the public release URL. --repo owner/name (or $CAVS_KMP_REPO) reads
# another repository's releases. Files go to .natives/releases/ (gitignored).
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=scripts/lib/natives.sh
. "$root/scripts/lib/natives.sh"

repo="${CAVS_KMP_REPO:-Bit-Lake-Lab/cavs-kmp}"
version=""
from=""
any_commit=0
platforms=()
while [ $# -gt 0 ]; do
  case "$1" in
    --version) version="${2:?--version needs a value}"; shift 2 ;;
    --platform) platforms+=("${2:?--platform needs android, jvm or ios}"); shift 2 ;;
    --from) from="$(cd "${2:?--from needs a directory}" && pwd)"; shift 2 ;;
    --repo) repo="${2:?--repo needs owner/name}"; shift 2 ;;
    --any-commit) any_commit=1; shift ;;
    -h|--help) sed -n '2,23p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "unknown argument: $1 (see --help)" >&2; exit 2 ;;
  esac
done
[ -n "$version" ] || version="$(sed -n 's/^VERSION_NAME=//p' "$root/gradle.properties" | tr -d '[:space:]')"
[ ${#platforms[@]} -gt 0 ] || platforms=(android jvm ios)
for p in "${platforms[@]}"; do
  case "$p" in android|jvm|ios) ;; *) echo "unknown platform: $p (android, jvm or ios)" >&2; exit 2 ;; esac
done
tag="v$version"
pinned="$(tr -d '[:space:]' < "$root/natives/MESH_COMMIT")"
dir="$root/.natives/releases/$tag"
mkdir -p "$dir"

asset_id() { # name: reads a release's JSON on stdin, prints the asset's id
  if command -v jq >/dev/null 2>&1; then
    jq -r --arg n "$1" '.assets[] | select(.name == $n) | .id'
  else
    python3 -c 'import json,sys; n=sys.argv[1]; print(next(a["id"] for a in json.load(sys.stdin)["assets"] if a["name"]==n))' "$1"
  fi
}

use_gh=0
if [ -z "$from" ] && command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  use_gh=1
fi

download() { # asset name -> $dir/<name>
  local name="$1" out="$dir/$1"
  if [ -n "$from" ]; then
    cp "$from/$name" "$out"
  elif [ "$use_gh" = 1 ]; then
    gh release download "$tag" --repo "$repo" --pattern "$name" --dir "$dir" --clobber
  elif [ -n "${GITHUB_TOKEN:-}" ]; then
    local id
    id="$(curl -fsSL -H "Authorization: Bearer $GITHUB_TOKEN" \
      "https://api.github.com/repos/$repo/releases/tags/$tag" | asset_id "$name")"
    [ -n "$id" ] || { echo "$tag of $repo has no asset $name" >&2; exit 1; }
    curl -fL --progress-bar -H "Authorization: Bearer $GITHUB_TOKEN" -H "Accept: application/octet-stream" \
      -o "$out.part" "https://api.github.com/repos/$repo/releases/assets/$id"
    mv "$out.part" "$out"
  else
    curl -fL --progress-bar -o "$out.part" "https://github.com/$repo/releases/download/$tag/$name"
    mv "$out.part" "$out"
  fi
}

echo "natives for $tag of $repo: ${platforms[*]}"
download SHA256SUMS
for p in "${platforms[@]}"; do
  name="cavs-kmp-natives-$version-$p.tar.gz"
  want="$(awk -v n="$name" '$2 == n { print $1 }' "$dir/SHA256SUMS")"
  [ -n "$want" ] || { echo "SHA256SUMS of $tag lists no $name" >&2; exit 1; }
  if [ ! -f "$dir/$name" ] || [ "$(natives_sha256 "$dir/$name")" != "$want" ]; then
    download "$name"
  fi
  [ "$(natives_sha256 "$dir/$name")" = "$want" ] || { echo "checksum mismatch: $name" >&2; exit 1; }

  x="$dir/x/$p"
  rm -rf "$x"
  mkdir -p "$x"
  tar -xzf "$dir/$name" -C "$x"
  bundle="$x/cavs-kmp-natives-$version-$p"
  [ -f "$bundle/SHA256SUMS.$p" ] || { echo "$name has no SHA256SUMS.$p" >&2; exit 1; }
  natives_check_sums "$bundle" "$bundle/SHA256SUMS.$p" || { echo "$name: its files do not match its sums" >&2; exit 1; }
  built="$(tr -d '[:space:]' < "$bundle/BUILT_FROM")"
  if [ "$built" != "$pinned" ] && [ "$any_commit" != 1 ]; then
    echo "$name was built from $built; natives/MESH_COMMIT pins $pinned." >&2
    echo "(fetch the release that matches, or pass --any-commit)" >&2
    exit 1
  fi
  echo "$p (runtime $(echo "$built" | cut -c1-7), verified):"
  natives_place "$root" "$bundle"
done
