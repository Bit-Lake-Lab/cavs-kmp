# Model management

## Download progress

```kotlin
mesh.ensure("gemma-4-e2b-it", EnsureOptions(device = Device.Gpu)).collect { e ->
    when (e) {
        is EnsureEvent.Progress -> when (e.phase) {
            "fetch" -> showBytes(e.done, e.total)          // total 0 = unknown
            else -> showStep(e.phase)                       // resolve, verify, materialize, load
        }
        is EnsureEvent.Ready -> {
            println("${e.model} on ${e.device}, ${e.bytesFetched} bytes downloaded, offline=${e.offline}")
        }
    }
}
```

Progress events come at most every 100 ms. Cancel the collecting coroutine to stop: what was
downloaded stays, and the next `ensure` resumes. With the `compose` module,
`rememberModelState(mesh)` turns this into Compose state ([Compose](compose.md)).

Downloads of several GB take time and can be interrupted: let the user leave the screen, and on
Android run long downloads from a foreground service or WorkManager job so the system does not
stop them. Collect again later to resume.

## What is on the device

```kotlin
mesh.installed().forEach { m ->
    println("${m.model}: ${m.bytesOnDisk} bytes, loaded=${m.loaded}")
}
```

## Freeing memory and space

```kotlin
mesh.unload("gemma-4-e2b-it")                 // frees memory; the files stay
val freed = mesh.remove("gemma-4-e2b-it")     // unloads and deletes; returns the bytes freed
```

`remove` keeps files another installed model still uses, so the bytes freed can be less than the
model's size.

## Updates

A bare name (`gemma-4-e2b-it`) resolves to the newest version each time `ensure` runs online, so
an update downloads on the next `ensure` (only what changed). To control updates, name exact
versions (`gemma-4-e2b-it@v3`) and move to a new one when the app decides; `mesh.catalog()`
shows what the source has (`RemoteModel.version`).

## Storage

A model takes about its download size in `dataDir`. Check the free space before a large
download and tell the user how much is needed (`CatalogEntry.bytes` or `RemoteModel.bytes`). On
iOS, keep `dataDir` excluded from iCloud backup.
