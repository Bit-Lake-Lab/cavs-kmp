# libmesh_ffi calls these by name (JNI): keep them as they are.
-keep class com.bitlakelab.cavs.mesh.internal.MeshJni { *; }
-keep class com.bitlakelab.cavs.mesh.internal.NativeCallback { *; }
-keep class * implements com.bitlakelab.cavs.mesh.internal.NativeCallback { *; }
-keep class com.bitlakelab.cavs.mesh.internal.NativeError { <init>(java.lang.String); }
