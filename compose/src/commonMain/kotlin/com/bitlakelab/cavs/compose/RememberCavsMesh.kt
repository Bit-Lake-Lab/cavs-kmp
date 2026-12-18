package com.bitlakelab.cavs.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.bitlakelab.cavs.mesh.CavsMesh
import com.bitlakelab.cavs.mesh.MeshConfig

/**
 * A [CavsMesh] opened with [config] for as long as this call stays in the composition, and
 * closed when it leaves (or when [config] changes, which opens a new one).
 *
 * Call it once, high in the tree (the app's root composable), and hand the mesh down, for
 * example with [LocalCavsMesh]: the mesh is meant to be one per app. An app that opens the mesh
 * outside Compose (in its `Application`, or a dependency container) passes that one instead.
 *
 * Opening does not touch the network. On the desktop, the first open in a process unpacks the
 * runtime library from the SDK's jar, which takes a moment.
 *
 * @throws com.bitlakelab.cavs.mesh.CavsMeshException when the mesh cannot be opened (an
 *   unusable data directory, for example).
 */
@Composable
fun rememberCavsMesh(config: MeshConfig): CavsMesh {
    val mesh = remember(config) { CavsMesh.open(config) }
    DisposableEffect(mesh) {
        onDispose { mesh.close() }
    }
    return mesh
}

/**
 * The app's [CavsMesh], for composables deep in the tree. Nothing is provided by default:
 * reading it outside a `CompositionLocalProvider(LocalCavsMesh provides mesh)` fails.
 */
val LocalCavsMesh: ProvidableCompositionLocal<CavsMesh> =
    staticCompositionLocalOf { error("No CavsMesh provided: wrap the content in CompositionLocalProvider(LocalCavsMesh provides mesh)") }
