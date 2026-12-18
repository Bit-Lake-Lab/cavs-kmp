# shellcheck shell=bash
# Shared by scripts/build-natives.sh, fetch-natives.sh and package-natives.sh.
# Source it; it defines functions and sets nothing else.
#
# A natives directory ("sdk layout") holds the runtime's binaries as the runtime's
# own build writes them, and as the release bundles carry them:
#
#   android/{arm64-v8a,x86_64}/libmesh_ffi.so
#   darwin-aarch64/libmesh_ffi.dylib       darwin-x86_64/libmesh_ffi.dylib
#   linux-x86_64/libmesh_ffi.so            linux-aarch64/libmesh_ffi.so
#   windows-x86_64/mesh_ffi.dll
#   ios-arm64/libmesh_ffi.a                ios-simulator-arm64/libmesh_ffi.a
#   include/cavs_mesh.h
#   BUILT_FROM                             the runtime commit they were built from
#
# The SDK's build reads them from (all gitignored):
#
#   mesh/src/androidMain/jniLibs/<abi>/libmesh_ffi.so    into the AAR
#   mesh/src/jvmMain/resources/natives/<os>-<arch>/      into the jar
#   mesh/natives/<ios target>/libmesh_ffi.a              into the iOS klibs
#   mesh/src/nativeInterop/cinterop/cavs_mesh.h          the C interface (tracked in git)
#   mesh/natives/BUILT_FROM                              what was placed

# The file of each placed binary, relative to the repository root, and where it
# comes from in the sdk layout ("<from> <to>" per line).
natives_map() {
  cat <<'EOF'
android/arm64-v8a/libmesh_ffi.so mesh/src/androidMain/jniLibs/arm64-v8a/libmesh_ffi.so
android/x86_64/libmesh_ffi.so mesh/src/androidMain/jniLibs/x86_64/libmesh_ffi.so
darwin-aarch64/libmesh_ffi.dylib mesh/src/jvmMain/resources/natives/darwin-aarch64/libmesh_ffi.dylib
darwin-x86_64/libmesh_ffi.dylib mesh/src/jvmMain/resources/natives/darwin-x86_64/libmesh_ffi.dylib
linux-x86_64/libmesh_ffi.so mesh/src/jvmMain/resources/natives/linux-x86_64/libmesh_ffi.so
linux-aarch64/libmesh_ffi.so mesh/src/jvmMain/resources/natives/linux-aarch64/libmesh_ffi.so
windows-x86_64/mesh_ffi.dll mesh/src/jvmMain/resources/natives/windows-x86_64/mesh_ffi.dll
ios-arm64/libmesh_ffi.a mesh/natives/ios-arm64/libmesh_ffi.a
ios-simulator-arm64/libmesh_ffi.a mesh/natives/ios-simulator-arm64/libmesh_ffi.a
include/cavs_mesh.h mesh/src/nativeInterop/cinterop/cavs_mesh.h
EOF
}

# Which bundle a file of the sdk layout belongs to: android, jvm, ios or common.
natives_platform_of() {
  case "$1" in
    android/*) echo android ;;
    darwin-*|linux-*|windows-*) echo jvm ;;
    ios-*) echo ios ;;
    *) echo common ;;
  esac
}

# The repository-relative directories a platform's binaries are placed in.
natives_dest_dirs() {
  case "$1" in
    android) echo "mesh/src/androidMain/jniLibs" ;;
    jvm) echo "mesh/src/jvmMain/resources/natives" ;;
    ios) echo "mesh/natives/ios-arm64 mesh/natives/ios-simulator-arm64" ;;
  esac
}

# sha256 of a file, hex.
natives_sha256() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | cut -d' ' -f1
  else
    shasum -a 256 "$1" | cut -d' ' -f1
  fi
}

# Check "<hex>  <file>" lines (a SHA256SUMS file) in directory $1 against file $2.
natives_check_sums() {
  local dir="$1" sums="$2" line want file got bad=0
  while IFS= read -r line; do
    [ -n "$line" ] || continue
    want="${line%% *}"
    file="${line#*  }"
    if [ ! -f "$dir/$file" ]; then
      echo "missing: $file" >&2
      bad=1
      continue
    fi
    got="$(natives_sha256 "$dir/$file")"
    if [ "$got" != "$want" ]; then
      echo "checksum mismatch: $file" >&2
      bad=1
    fi
  done < "$sums"
  return "$bad"
}

# Place the binaries of sdk-layout directory $2 into repository root $1, for the
# platforms that directory has (the others are left as they are). $3: the commit
# to record in mesh/natives/BUILT_FROM (default: $2/BUILT_FROM).
natives_place() {
  local root="$1" sdk="$2" commit="${3:-}" from to platform cleared=" "
  if [ -z "$commit" ] && [ -f "$sdk/BUILT_FROM" ]; then
    commit="$(tr -d '[:space:]' < "$sdk/BUILT_FROM")"
  fi
  while read -r from to; do
    [ -f "$sdk/$from" ] || continue
    platform="$(natives_platform_of "$from")"
    if [ "$platform" != common ] && [[ "$cleared" != *" $platform "* ]]; then
      for d in $(natives_dest_dirs "$platform"); do rm -rf "${root:?}/$d"; done
      cleared="$cleared$platform "
    fi
    mkdir -p "$(dirname "$root/$to")"
    cp "$sdk/$from" "$root/$to"
    echo "  $to ($(du -h "$root/$to" | cut -f1))"
  done < <(natives_map)
  if [ -n "$commit" ]; then
    mkdir -p "$root/mesh/natives"
    echo "$commit" > "$root/mesh/natives/BUILT_FROM"
  fi
}
