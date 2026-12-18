# Embeddings

An embedding model turns an input into a vector; inputs that mean similar things get vectors
that point the same way. Use them for search, grouping and deduplication.

```kotlin
mesh.ensure("embeddinggemma-300m").collect { }
val (query, a, b) = mesh.embed(
    "embeddinggemma-300m",
    listOf("How do I reset my password?", "Steps to change your password", "Opening hours"),
)
println(cosine(query, a) > cosine(query, b))   // true

fun cosine(x: FloatArray, y: FloatArray): Float {
    var dot = 0f; var nx = 0f; var ny = 0f
    for (i in x.indices) { dot += x[i] * y[i]; nx += x[i] * x[i]; ny += y[i] * y[i] }
    return dot / kotlin.math.sqrt(nx * ny)
}
```

One vector per input, in order. Batch inputs in one call rather than one call each.

## Images and sounds

Models that embed more than text (EmbeddingGemma 2) take parts, so text can find pictures and
recordings:

```kotlin
val vectors = mesh.embedParts(
    "embeddinggemma-2",
    listOf(
        Part.Text("a dog on a beach"),
        Part.Image(photoBytes, "image/jpeg"),
        Part.Audio(wavBytes),
    ),
)
```

A model that embeds text alone fails with `MESH-E-UNSUPPORTED` for an image or a sound.

Vectors from different models (or different versions of one) are not comparable: store the
model's `name@vN` (`EnsureEvent.Ready.model`) next to the vectors, and embed again when it
changes.
