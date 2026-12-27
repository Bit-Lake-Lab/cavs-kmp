# Publishing a release (maintainers)

A release of the SDK is:

1. the artifacts of every module on Maven Central (from 0.1.30) and in GitHub Packages;
2. a git tag `v<version>` on `main`;
3. a GitHub Release with the [CHANGELOG](../CHANGELOG.md) entry and the runtime's binaries
   (`scripts/package-natives.sh`), which `scripts/fetch-natives.sh` downloads.

## Before

- `VERSION_NAME` in `gradle.properties` is the new version, and `CHANGELOG.md` has its entry
  (move "Unreleased" under the version and date it). Both merged to `main` through a pull request.
- The runtime's binaries for `natives/MESH_COMMIT` are in place: `scripts/build-natives.sh`
  (with the runtime's source) or `scripts/fetch-natives.sh --version <the version that
  shipped this runtime>`. A build without them publishes artifacts that compile but cannot run.
- The tests in [Testing](guides/testing.md) pass: the JVM tests, the iOS simulator and an
  Android device, against a model source; and the sample's end-to-end test.

## Publish

From a clean checkout of the release commit on `main`:

```sh
GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token) \
  scripts/publish.sh                                   # every publication, then every file checked
./gradlew centralBundle                                # signed; upload it as in "Maven Central" below
scripts/package-natives.sh build/natives-bundle        # the release's archives and SHA256SUMS
git tag -a v<version> -m "cavs-kmp <version>" && git push origin v<version>
gh release create v<version> --verify-tag --title "cavs-kmp <version>" \
  --notes-file <the CHANGELOG entry> build/natives-bundle/*
```

`scripts/publish.sh` cleans, then publishes one publication at a time, to Maven local
(`~/.m2/repository/com/bitlakelab/cavs/`) and to GitHub Packages in the same Gradle run.
Nothing runs in parallel.

GitHub Packages answers 409 to a file it already has. If Gradle repeats a PUT the server had
already kept, the publication stops partway, and the files after that one are never uploaded.
That is how 0.1.21's `mesh-android` was left empty.

So after each publication the script checks every one of its files in Maven local against the
server. It uploads any file that is missing, takes a 409 as success if the server then lists the
file at its size and SHA-256, and stops if a file is still missing or differs in either.
`scripts/publish.sh --check` publishes nothing and runs the same check on every publication.

The check reads the server's files, sizes and SHA-256 from GitHub's GraphQL API (a package
version's `files`). It downloads nothing from `maven.pkg.github.com`: downloads there count against
the account's monthly data transfer for Packages, and once that is used up every download fails,
the apps' builds included. Deleting old versions frees storage, not data transfer.

Do not use `./gradlew publishAllPublicationsToGitHubPackagesRepository` on its own: a 409 partway
through stops it.

The GitHub Packages token needs `write:packages`. GitHub Packages does not let a version be
published twice: a fix is a new version, or the broken version deleted first (that needs
`delete:packages`).

## Signing

Nothing is signed unless a key is given, and no key is ever kept in this repository. Give it
as Gradle properties, from the environment or from `~/.gradle/gradle.properties`:

| property | environment | what |
|---|---|---|
| `signingInMemoryKey` | `ORG_GRADLE_PROJECT_signingInMemoryKey` | the ASCII-armoured secret key (`gpg --armor --export-secret-keys <id>`) |
| `signingInMemoryKeyId` | `ORG_GRADLE_PROJECT_signingInMemoryKeyId` | optional: a subkey's id |
| `signingInMemoryKeyPassword` | `ORG_GRADLE_PROJECT_signingInMemoryKeyPassword` | its passphrase |

Or `-Pcavs.signing.gpg=true` signs with the local `gpg` agent (`signing.gnupg.keyName` names the
key). With a key, every publication gets `.asc` signatures, whatever repository it goes to.

## Maven Central

From 0.1.30 every release also goes to Maven Central, in the `com.bitlakelab` namespace of Bit
Lake Lab's Central Portal account (verified by the TXT record on bitlakelab.com). The build:

- gives every POM the name, description, URL, licences (Apache-2.0; the `mesh` artifacts also
  list the runtime binaries' terms), developer (Bit Lake Lab), SCM and issue tracker;
- gives every publication a sources jar and a javadoc jar (empty: the API reference is the Dokka
  site below);
- with `./gradlew centralBundle`, publishes every module, signed, into `build/central-bundle/` and
  zips it into `build/distributions/cavs-kmp-<version>-central-bundle.zip`. It fails if anything is
  unsigned. It uploads nothing.

Sign with Bit Lake Lab's key (`129E676353E88CEC8BBF92D875C182E6AA661F67`, "Bit Lake Lab
<admin@bitlakelab.com>"; its public half is on keyserver.ubuntu.com and keys.openpgp.org), given
as the `signingInMemoryKey*` properties above. Then upload the bundle with a Portal user token:

```sh
curl -fsS -H "Authorization: Bearer $(printf '%s:%s' "$USER" "$PASS" | base64)" \
  -F bundle=@build/distributions/cavs-kmp-<version>-central-bundle.zip \
  "https://central.sonatype.com/api/v1/publisher/upload?publishingType=USER_MANAGED&name=cavs-kmp-<version>"
```

It answers a deployment id. `POST /api/v1/publisher/status?id=<id>` reports `VALIDATED` (or the
problems it found); review the deployment in the Portal, then publish it there or with
`POST /api/v1/publisher/deployment/<id>`. A version on Maven Central can never be changed or
removed.

## API reference

```sh
./gradlew dokkaGenerate        # build/dokka/html/index.html, every module
```

It warns about any public declaration without KDoc; keep it at zero warnings. Packages named
`internal` are left out.
