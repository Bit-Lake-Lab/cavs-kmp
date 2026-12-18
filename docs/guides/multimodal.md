# Images and sound in a chat

Models imported with their vision and audio parts (Gemma 4 E2B and E4B, for example) take
pictures and recordings as parts of a user message:

```kotlin
val question = ChatMessage(
    Role.User,
    listOf(
        Part.Image(jpegBytes, "image/jpeg", ImageDetail.Low),
        Part.Text("What is in this picture?"),
    ),
)
val r = mesh.chat("gemma-4-e2b-it", ChatRequest(listOf(question), session = "photo-1"))
println(r.text)
println(r.timings.imageMs)   // decoding and reading the image
```

- **Images**: PNG, JPEG or WebP bytes, with their MIME type. `ImageDetail` trades detail for
  speed: `Low` (about 70 image tokens on Gemma 4), `Auto` (280), `High` (560). Scale big photos
  down before sending; the model does not see more than its resolution.
- **Sound**: `Part.Audio(wavBytes)`, a WAV file of any sample rate, mono or stereo; it is
  resampled for the model. Record to WAV (16 kHz mono is plenty for speech).
- Put the parts before the question. Several images or recordings in one message work, at the
  cost of more tokens.
- A follow-up question in the same `session` does not read the image again
  (`timings.reusedTokens`).
- A model without the part's tower fails with `MESH-E-UNSUPPORTED`. The `models` catalog's
  `capabilities` (`image`, `audio`) tell an app which models to offer for it.

URLs are not fetched: pass the bytes.
