# Catalog and device fit

`mesh.catalog()` says what a model source has. An app that shows models to people usually needs
more: a display name, a description, which features each model serves, sensible defaults, its
licence, and whether it fits the device. That is the `models` module (`com.bitlakelab.cavs:models`).

## The catalog file

An app ships a catalog (as a resource) and may refresh it from a URL:

```json
{
  "schema": 1,
  "source": "https://models.example.com",
  "models": [{
    "id": "gemma-4-e2b-it",
    "displayName": "Gemma 4 E2B",
    "description": "Chat, images and sound, on most phones.",
    "model": "gemma-4-e2b-it",
    "bytes": 2687580471,
    "minRamGb": 8,
    "tasks": ["llm_chat", "llm_ask_image", "llm_ask_audio"],
    "capabilities": ["text", "image", "audio", "tools", "thinking"],
    "defaults": {"topK": 64, "topP": 0.95, "temperature": 1.0, "maxTokens": 4000,
                 "maxContext": 32000, "devices": ["gpu", "cpu"]},
    "license": {"id": "gemma", "url": "https://ai.google.dev/gemma/terms", "mustAccept": true}
  }]
}
```

| Field | Meaning |
| --- | --- |
| `id` | the app's own id for the entry |
| `model` | the reference passed to `mesh.ensure` (and then to `chat`…) |
| `bytes` | the download size, to show before downloading |
| `minRamGb` | the RAM the model needs; without it `DeviceFit` estimates from `bytes` |
| `tasks` | the features it serves; the ids are Google AI Edge Gallery's (`Tasks.LLM_CHAT`…) |
| `capabilities` | what it takes and does (`Capabilities.IMAGE`, `TOOLS`, `EMBEDDING`…) |
| `defaults` | sampling and context defaults for the app to apply; `devices` in order of preference |
| `license` | the model's licence; `mustAccept` asks the app to show it before the download |

## Reading and refreshing it

```kotlin
val bundled = ModelCatalog.parse(readResource("catalog.json"))
val catalog = CatalogClient().use { it.refresh(bundled, "https://example.com/catalog.json") }

val chatModels = catalog.forTask(Tasks.LLM_CHAT)
val canSee = chatModels.filter { it.can(Capabilities.IMAGE) }
```

`fetch` throws `CatalogException` when the catalog cannot be fetched or is of a newer schema;
`refresh` returns the bundled one instead. `CatalogClient` takes an `HttpClient` (Ktor) for
proxies, timeouts or tests, and a bearer `token`.

## Does it fit?

```kotlin
val fit = DeviceFit.check(entry, deviceRamBytes)
if (!fit.fits) showWarning(fit.reason)   // "Gemma 4 E4B needs at least 12 GB of RAM; this device has 8 GB"
```

`deviceRamBytes` is the device's total memory: `ActivityManager.MemoryInfo.totalMem` on
Android, `NSProcessInfo.processInfo.physicalMemory` on iOS, the machine's on desktops. The check
uses `minRamGb` when the entry has one, else about 1.3 times the download size, and allows 10 %
for devices that report a little less RAM than they are sold with. It is an estimate; the
runtime's own limit is whether the model loads.
