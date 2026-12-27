# FAQ

**Is the whole stack open source?**
This SDK is (Apache-2.0). The runtime it ships is a prebuilt binary under
[its own terms](../../LICENSE-BINARIES.md), and the model source server is not part of it.

**Does anything leave the device?**
The SDK opens the runtime with the model source and the token you give it, and downloads models
from there. Prompts, images, sounds and answers are processed on the device and are not sent
anywhere. The SDK collects no analytics.

**Do I need a server?**
No. With `MeshConfig.catalog = "https://cavchat-api.bitlakelab.com/v1/models/catalog"`, models are downloaded from their publishers (Ollama,
Hugging Face) and checked against Bit Lake Lab's signed catalog. A CAVS DB server, or on
desktops a repository on disk, is only for models you serve yourself
([Where models come from](../HOW_IT_WORKS.md#where-models-come-from)). Once a model is on the
device, it runs without the network.

**Can I bundle a model inside the app?**
Not yet; models are downloaded on first use. A Gradle plugin for it is on the
[roadmap](../ROADMAP.md).

**Which models run?**
What the catalog lists (or your source holds) and the runtime's engine supports: Gemma 3 and 4 (with images and sound),
Gemma 3n, FunctionGemma, EmbeddingGemma, SmolLM2, Parakeet TDT (speech to text), Kokoro, Pocket
TTS and Phonon (text to speech), and MediaPipe's interactive segmenter, among others.

**How big is the runtime?**
About 55 MB per Android ABI (uncompressed); 43 MB (macOS), 46 MB (Linux) and 78 MB (Windows) in
the desktop jar, which unpacks only the running machine's; and a static library of about 160 MB
per iOS target before the app's linker strips it.

**Does it run on the GPU?**
On Apple devices (Metal) by default, on Android GPUs when asked (`Device.Gpu`), and on desktop
GPUs where the platform supports it. See [CPU or GPU](../HOW_IT_WORKS.md#cpu-or-gpu).

**Is `CavsMesh` thread-safe?**
Yes. Use one instance for the whole app, from any coroutine.

**Can I use it from Swift or Java?**
From Swift, through the app's Kotlin framework (`export` the `mesh` module to call it
directly). From Java, the JVM artifacts work, but the API is built on coroutines and `Flow`, so
a small Kotlin wrapper is easier.

**Why does `Auto` run on the CPU on my phone?**
Mobile GPUs are not reliably faster for these models; ask for `Device.Gpu` and measure.

**How do I update a model?**
Name it without a version and it moves to the newest version on the next online `ensure`, or
name versions explicitly and choose when to move ([Model management](model-management.md)).

**Where do I report a bug or a vulnerability?**
Bugs: this repository's issues. Vulnerabilities: [SECURITY.md](../../SECURITY.md).
