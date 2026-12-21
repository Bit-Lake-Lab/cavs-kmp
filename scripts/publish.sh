#!/usr/bin/env bash
# For maintainers: publish every module of VERSION_NAME (gradle.properties) to
# GitHub Packages, one publication at a time, and check that every file is there.
#
#   GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token) scripts/publish.sh [--no-clean | --check]
#
# --check publishes nothing: it only checks that every file of every
# publication in Maven local is on the server, at its size and SHA-256.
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
# - a 409 on that upload counts as success if the server then lists the file
#   at the local size and SHA-256;
# - a file already there must have the local size and SHA-256.
# It stops at the first file that is still missing or differs.
#
# The server's files, their sizes and their SHA-256 come from GitHub's GraphQL
# API (a package version's `files`): nothing is downloaded from
# maven.pkg.github.com, whose downloads count against the account's monthly
# data transfer for Packages; once that runs out, every download fails.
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

remote_files() { # "<name> <size> <sha256>" for every file of $1 (artifact id) on the server
  GITHUB_TOKEN="$GITHUB_TOKEN" python3 - "$repo" "$group.$1" "$version" <<'EOF'
import json, os, sys, urllib.request
repo, package, version = sys.argv[1:]
owner, name = repo.split("/", 1)
query = """query($owner: String!, $name: String!, $package: String!, $version: String!) {
  repository(owner: $owner, name: $name) { packages(first: 1, names: [$package]) { nodes {
    version(version: $version) { files(first: 100) { totalCount nodes { name size sha256 } } } } } } }"""
body = json.dumps({"query": query, "variables": {
    "owner": owner, "name": name, "package": package, "version": version}}).encode()
req = urllib.request.Request("https://api.github.com/graphql", body,
                             {"Authorization": "bearer " + os.environ["GITHUB_TOKEN"]})
r = json.load(urllib.request.urlopen(req, timeout=60))
if r.get("errors"):
    sys.exit("GraphQL: " + "; ".join(e.get("message", "") for e in r["errors"]))
nodes = ((r["data"]["repository"] or {}).get("packages") or {}).get("nodes") or []
files = (nodes[0].get("version") or {}).get("files") if nodes else None
if files:
    if files["totalCount"] > len(files["nodes"]):
        sys.exit("%d files, more than one page" % files["totalCount"])
    for f in files["nodes"]:
        print(f["name"], f["size"], f["sha256"])
EOF
}

check() { # every file of $1 (artifact id) in Maven local, on the server
  local dir="$m2/$1/$version" f name remote there here code uploaded=0
  [ -d "$dir" ] || { echo "$dir: nothing published to Maven local" >&2; return 1; }
  remote="$(remote_files "$1")" || { echo "  $1: the API did not list its files" >&2; return 1; }
  if [ "$mode" != --check ]; then
    for f in "$dir"/*; do
      name="$(basename "$f")"
      case "$name" in maven-metadata*) continue ;; esac
      if [ -z "$(awk -v n="$name" '$1 == n' <<< "$remote")" ]; then
        code="$(curl -s -o /dev/null -w '%{http_code}' -u "$GITHUB_ACTOR:$GITHUB_TOKEN" \
          -X PUT --upload-file "$f" "$url/$1/$version/$name")"
        echo "  $name: missing, uploaded ($code)"
        uploaded=1
      fi
    done
    if [ "$uploaded" = 1 ]; then
      remote="$(remote_files "$1")" || { echo "  $1: the API did not list its files" >&2; return 1; }
    fi
  fi
  for f in "$dir"/*; do
    name="$(basename "$f")"
    case "$name" in maven-metadata*) continue ;; esac
    here="$(wc -c < "$f" | tr -d ' ') $(shasum -a 256 "$f" | cut -d' ' -f1)"
    there="$(awk -v n="$name" '$1 == n { print $2, $3 }' <<< "$remote")"
    if [ "$there" != "$here" ]; then
      echo "  $name: ${there:-missing} on the server, $here here" >&2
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
