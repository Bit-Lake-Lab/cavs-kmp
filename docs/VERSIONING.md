# Versioning

The SDK follows [Semantic Versioning](https://semver.org/) with the usual reading for versions
below 1.0.

| change | 0.x (today) | 1.0 and later |
|---|---|---|
| a breaking change to the public Kotlin API or to behaviour apps rely on | minor (0.1 → 0.2) | major |
| a new feature, a new module, a new runtime build with new abilities | patch (0.1.7 → 0.1.8) | minor |
| a fix, a runtime build that only fixes | patch | patch |

"Public API" is every public declaration in the `com.bitlakelab.cavs.mesh`,
`com.bitlakelab.cavs.models` and `com.bitlakelab.cavs.compose` packages. Anything in an
`internal` package or marked `internal` can change in any version.

Inside a minor version (all of 0.1.x):

- code that compiles against an earlier patch compiles against a later one: new parameters have
  defaults, new properties of data classes go last with defaults, new sealed subtypes are not
  added to types apps match exhaustively (`EnsureEvent`, `ChatEvent`) without a minor bump;
- the artifacts are binary compatible where Kotlin allows it, but apps should rebuild when they
  move to a new version.

## The runtime

Every SDK version pins one runtime build ([natives/MESH_COMMIT](../natives/MESH_COMMIT)) and
ships it inside its artifacts. A new runtime build is a new SDK version, even when the Kotlin
code is unchanged. [COMPATIBILITY.md](COMPATIBILITY.md) lists which SDK ships which runtime.

The runtime's own version (`CavsMesh.runtimeVersion`) moves independently and is informational.

## Model catalogs and model sources

The catalog JSON has a `schema` number (`ModelCatalog.SCHEMA`). An SDK reads catalogs of its
schema or lower; a catalog with a higher schema fails to load with `CatalogException`. New
optional fields do not change the schema; unknown fields are ignored.

## Releases

Each release has a git tag `v<version>`, a GitHub Release with the runtime's binaries
(`scripts/fetch-natives.sh`) and the [CHANGELOG](../CHANGELOG.md) entry, and its artifacts in
GitHub Packages (and in Maven Central once that is set up; planned: [PUBLISHING.md](PUBLISHING.md)).
