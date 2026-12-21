#!/usr/bin/env bash
# For maintainers: publish every module of VERSION_NAME (gradle.properties) to
# GitHub Packages, one publication at a time, and check that every file is there.
#
#   GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token) scripts/publish.sh [--no-clean | --check]
#
# --check publishes nothing: it only checks that every file of every
# publication in Maven local is on the server at its size.
#
# Each publication goes to Maven local and to GitHub Packages in one Gradle run,
# so both get the same files, and no task runs in parallel (--no-parallel,
# --max-workers 1).
#
# GitHub Packages answers 409 to a file it already has. If Gradle repeats a PUT
# that the server had already kept, the publication stops there, and the files
# after that one are never uploaded. A plain `publishAllPublications…` left
# 0.1.21's mesh-android empty, and stopped 0.1.22 halfway.
#
# So after each publication, every file of it in Maven local
# (~/.m2/repository/<group>/<artifact>/<version>/) is checked on the server:
# - a file that is missing is uploaded with curl;
# - a 409 on that upload counts as success if the file then downloads at the
#   local size;
# - a file already there must have the local size.
# It stops at the first file that is still missing or differs in size.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
: "${GITHUB_ACTOR:?GITHUB_ACTOR: the GitHub user that publishes}"
: "${GITHUB_TOKEN:?GITHUB_TOKEN: a token with write:packages}"
prop() { sed -n "s/^$1=//p" gradle.properties | tr -d '[:space:]'; }
version="$(prop VERSION_NAME)"
group="$(prop GROUP)"
repo="$(prop cavs.github.repo)"
[ -n "$version" ] && [ -n "$group" ] && [ -n "$repo" ] || {
  echo "gradle.properties needs VERSION_NAME, GROUP and cavs.github.repo" >&2
  exit 1
}
url="https://maven.pkg.github.com/$repo/${group//.//}"
m2="${MAVEN_LOCAL:-$HOME/.m2/repository}/${group//.//}"
gradle=(./gradlew -q --no-parallel --max-workers 1)
mode="${1:-}"
case "$mode" in
  "" | --no-clean | --check) ;;
  *) echo "usage: scripts/publish.sh [--no-clean | --check]" >&2; exit 2 ;;
esac

[ -n "$mode" ] || "${gradle[@]}" clean

# "mesh:publishJvmPublicationToGitHubPackagesRepository - …" → "mesh jvm".
publications="$("${gradle[@]}" tasks --all |
  sed -n 's/^\([a-z][a-z0-9-]*\):publish\([A-Za-z0-9]*\)PublicationToGitHubPackagesRepository .*/\1 \2/p' |
  sort -u)"
[ -n "$publications" ] || { echo "no publications to GitHub Packages" >&2; exit 1; }

# Kotlin Multiplatform's artifact ids: the root publication is the module's
# name, Android's release is <module>-android, every other target
# <module>-<target in lower case>.
artifact_of() {
  case "$2" in
    KotlinMultiplatform) echo "$1" ;;
    AndroidRelease) echo "$1-android" ;;
    *) echo "$1-$(echo "$2" | tr '[:upper:]' '[:lower:]')" ;;
  esac
}

remote_size() { # the size of a file on the server, or nothing if it does not download
  curl -sfL -u "$GITHUB_ACTOR:$GITHUB_TOKEN" -o /dev/null -w '%{size_download}' "$1" || true
}

check() { # every file of $1 (artifact id) in Maven local, on the server
  local dir="$m2/$1/$version" f name size there code
  [ -d "$dir" ] || { echo "$dir: nothing published to Maven local" >&2; return 1; }
  for f in "$dir"/*; do
    name="$(basename "$f")"
    case "$name" in maven-metadata*) continue ;; esac
    size="$(wc -c < "$f" | tr -d ' ')"
    there="$(remote_size "$url/$1/$version/$name")"
    if [ -z "$there" ] && [ "$mode" != --check ]; then
      code="$(curl -s -o /dev/null -w '%{http_code}' -u "$GITHUB_ACTOR:$GITHUB_TOKEN" \
        -X PUT --upload-file "$f" "$url/$1/$version/$name")"
      echo "  $name: missing, uploaded ($code)"
      there="$(remote_size "$url/$1/$version/$name")"
    fi
    if [ "$there" != "$size" ]; then
      echo "  $name: ${there:-missing} bytes on the server, $size here" >&2
      return 1
    fi
  done
  echo "  $1 $version: every file there"
}

while read -r module publication; do
  artifact="$(artifact_of "$module" "$publication")"
  echo "$module:$publication → $artifact"
  if [ "$mode" = --check ]; then
    check "$artifact"
    continue
  fi
  log="$(mktemp)"
  if ! "${gradle[@]}" --continue \
    ":$module:publish${publication}PublicationToMavenLocal" \
    ":$module:publish${publication}PublicationToGitHubPackagesRepository" > "$log" 2>&1; then
    if grep -q "status code 409" "$log"; then
      grep -o "Could not PUT '[^']*'" "$log" | sed 's/^/  409: /' || true
    else
      cat "$log" >&2
      rm -f "$log"
      exit 1
    fi
  fi
  rm -f "$log"
  check "$artifact"
done <<< "$publications"
if [ "$mode" = --check ]; then
  echo "$group $version: every publication's files are on the server"
else
  echo "published $group $version"
fi
