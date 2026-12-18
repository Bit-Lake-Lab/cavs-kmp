package com.bitlakelab.cavs.mesh.internal

/** The APK carries libmesh_ffi.so for the device's ABI (jniLibs in the AAR). */
internal actual fun loadMeshLibrary() = System.loadLibrary("mesh_ffi")
