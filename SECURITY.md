# Security policy

## Reporting a vulnerability

Please do **not** open a public issue for a security problem.

Report it through GitHub's private vulnerability reporting: on this repository's **Security**
tab, choose **Report a vulnerability**. The report is visible only to you and the maintainers.

Include what you found, the SDK version (`SDK_VERSION`) and runtime version
(`CavsMesh.runtimeVersion`), the platform, and the steps to reproduce it. We will acknowledge the
report, keep you informed while we work on it, and credit you in the release notes if you wish.

## Scope

- The Kotlin code in this repository (the `mesh`, `models` and `compose` modules, the samples
  and the scripts).
- The prebuilt runtime binaries the SDK ships. Report problems in them here as well; the
  maintainers handle them with the runtime's developers.
- How the SDK checks what it downloads (model signatures, the natives bundles' checksums).

## Supported versions

Security fixes go into the latest released version. While the SDK is below 1.0, there are no
backports to older versions.
