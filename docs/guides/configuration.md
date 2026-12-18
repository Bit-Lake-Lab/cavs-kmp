# Configuration

## Opening the mesh

```kotlin
val mesh = CavsMesh.open(
    MeshConfig(
        dataDir = dataDir,                         // the model cache; keep it across launches
        source = "https://models.example.com",     // the model source
        token = sourceToken,                       // if the source asks for one
        requires = listOf("signed-by $publicKeyHex"),
    ),
)
```

| `MeshConfig` | Meaning |
| --- | --- |
| `dataDir` | A directory the app owns, created if missing. It holds the models, what was verified, and which version each reference resolved to. Android: under `filesDir`; iOS: under Application Support, excluded from backup; desktop: the app's data directory. |
| `source` | The model source: a CAVS DB server's URL (`https://host`, or `https://host/r/<repo>` when the server hosts several repositories), or a repository's path on desktops. See [Where models come from](../HOW_IT_WORKS.md#where-models-come-from). |
| `token` | A bearer token for the source. Keep it out of the app's code and logs; read it from the app's secure storage. |
| `requires` | Requirements every model must meet on the device. `signed-by <hex public key>`: only versions signed with that key run. |

Open one `CavsMesh` for the app's lifetime; opening is quick and does not touch the network.
Changing `source` or `token` means opening a new one (close the old one first; the cache in
`dataDir` stays valid).

## Making a model ready

```kotlin
mesh.ensure(
    "gemma-3-1b-it",
    EnsureOptions(
        device = Device.Gpu,
        threads = 4,
        context = 8192,
        engineArgs = mapOf("precision" to "fast", "named_sessions" to "2"),
    ),
).collect { }
```

| `EnsureOptions` | Default | Meaning |
| --- | --- | --- |
| `engine` | `native` | The engine that runs the model. `native` is the runtime's own and the only one this SDK supports. |
| `device` | `Auto` | `Cpu`, `Gpu` or `Auto`. See [CPU or GPU](../HOW_IT_WORKS.md#cpu-or-gpu). |
| `threads` | the fast cores | CPU threads. |
| `context` | the model's own | Context length in positions (prompt plus answer). Smaller uses less memory. |
| `engineArgs` | — | Engine settings passed through as they are (below). |

| `engineArgs` key | Values | Meaning |
| --- | --- | --- |
| `precision` | `fast` (default), `exact` | `exact` computes in higher precision, slower; for checking results. |
| `named_sessions` | a number, 4 by default | How many chat sessions keep their context at once. |

Unknown keys are passed to the engine as they are; keys the engine does not know may be
ignored or refused.

## Sampling

Per request, on `ChatRequest`: `temperature` (0 is greedy), `topK`, `topP`, `minP`, `seed`,
`maxTokens`, `stop`. Left `null`, the model's or engine's defaults apply. The `models` module's
catalog can carry per-model defaults (`ModelDefaults`) for an app to apply.

## Logging and diagnostics

- `CavsMesh.runtimeVersion` and `SDK_VERSION` identify the build.
- `mesh.deviceInfo()` reports the engines, the CPU (architecture, cores, features), the GPUs and
  the memory the runtime sees.
- `EnsureEvent.Ready` and `ChatResponse.timings` carry the load time, time to first token and
  tokens per second; log them rather than measuring around the calls.
