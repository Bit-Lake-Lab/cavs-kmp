# Speech

## Speech to text

```kotlin
mesh.ensure("parakeet-tdt-0.6b-v3").collect { }
val t = mesh.transcribe("parakeet-tdt-0.6b-v3", wavBytes, timestamps = true)
println(t.text)
t.segments.forEach { println("${it.startMs}–${it.endMs} ms: ${it.text}") }   // sentences
t.words.forEach { println("${it.startMs} ${it.text}") }                         // with timestamps
```

- The input is a WAV file's bytes: any sample rate, mono or stereo.
- Parakeet TDT v3 understands 25 European languages and tells them apart itself; `language`
  is an optional hint.
- Recording is the app's job (and its microphone permission); the SDK never records.

## Text to speech

```kotlin
mesh.ensure("kokoro-82m").collect { }
val speech = mesh.speak("kokoro-82m", "Hello from the device.", voice = "af_heart", speed = 1.1f)
play(speech.wav)                // a WAV file's bytes, at speech.sampleRate
println(speech.voices)          // the voices the model has
```

| Model family | Voices | Speed |
| --- | --- | --- |
| Kokoro 82M | 54, chosen by name | adjustable |
| Pocket TTS | one model per language (7 languages), each with its voices | 1 only |
| Phonon 31M | `default` | 1 only |

A speed other than 1 on a model that cannot change it fails with `MESH-E-INVALID` or
`MESH-E-UNSUPPORTED`. With `voice = null` the model's default voice speaks; `speech.voices`
lists the others.
