# CAVS Mesh runtime binaries

> **DRAFT — terms to be confirmed by BitLake Lab (legal review).** Nothing in this file is
> final. Until it is, ask BitLake Lab before you redistribute the binaries in any way not
> described below.

The source code in this repository is licensed under the Apache License 2.0 ([LICENSE](LICENSE)).
That licence does **not** cover the prebuilt CAVS Mesh runtime binaries:

| file | where it ships |
|---|---|
| `libmesh_ffi.so` (`arm64-v8a`, `x86_64`) | the `cav-runtime-android` AAR, the `android` natives bundle |
| `libmesh_ffi.dylib`, `libmesh_ffi.so`, `mesh_ffi.dll` (desktop) | the `cav-runtime-jvm` jar, the `jvm` natives bundle |
| `libmesh_ffi.a` (`ios-arm64`, `ios-simulator-arm64`) | the `cav-runtime-ios*` klibs, the `ios` natives bundle |

The runtime is proprietary software of BitLake Lab. It is distributed in binary form only; its
source code is not published.

The binaries are redistributed only inside applications built with this SDK (the
`com.bitlakelab:cav-runtime` artifacts, `com.bitlakelab.cavs:mesh` before 0.2.0, or this repository built with the natives bundle from its
GitHub Releases).

The C header `cavs_mesh.h` describes the runtime's interface so that this SDK can call it.

The full terms will be written after that review.
