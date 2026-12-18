# Publishing a release (maintainers)

A release of the SDK is:

1. the artifacts of every module in GitHub Packages (and, later, Maven Central);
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
./gradlew clean
./gradlew publishToMavenLocal                          # ~/.m2/repository/com/bitlakelab/cavs/
GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token) \
  ./gradlew publishAllPublicationsToGitHubPackagesRepository
scripts/package-natives.sh build/natives-bundle        # the release's archives and SHA256SUMS
git tag -a v<version> -m "cavs-kmp <version>" && git push origin v<version>
gh release create v<version> --verify-tag --title "cavs-kmp <version>" \
  --notes-file <the CHANGELOG entry> build/natives-bundle/*
```

The GitHub Packages token needs `write:packages`. GitHub Packages does not let a version be
published twice: a fix is a new version.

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

## Maven Central (planned)

Not set up yet: see [OPEN_SOURCE_CHECKLIST.md](OPEN_SOURCE_CHECKLIST.md) (namespace, key,
whether the runtime binaries may be published there). The build is ready for it:

- every POM carries the name, description, URL, licences (Apache-2.0; the `mesh` artifacts also
  list the runtime binaries' terms), developer (BitLake Lab), SCM and issue tracker;
- every publication has a sources jar and a javadoc jar (empty: the API reference is the Dokka
  site below);
- `./gradlew centralBundle` publishes every module, signed, into `build/central-bundle/` and zips
  it into `build/distributions/cavs-kmp-<version>-central-bundle.zip`. It fails if anything is
  unsigned. It uploads nothing.

Uploading that bundle, once the namespace exists, is a manual step: the Central Portal's
"Publish component" page, or its publisher API with a Portal user token
(`POST https://central.sonatype.com/api/v1/publisher/upload`, form field `bundle`). Review the
deployment in the Portal before releasing it: a version on Maven Central can never be changed or
removed.

## API reference

```sh
./gradlew dokkaGenerate        # build/dokka/html/index.html, every module
```

It warns about any public declaration without KDoc; keep it at zero warnings. Packages named
`internal` are left out.
