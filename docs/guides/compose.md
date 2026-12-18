# Compose

`com.bitlakelab.cavs:compose` is a small layer for Compose Multiplatform apps (Android, iOS,
desktop). It needs Compose Multiplatform 1.13 or later; on Android the app compiles against
API 37.1. A complete app using it: [samples/compose-chat](../../samples/compose-chat).

```kotlin
commonMain.dependencies {
    implementation("com.bitlakelab.cavs:compose:0.1.8")
}
```

## The mesh

```kotlin
@Composable
fun App(dataDir: String, source: String) {
    val mesh = rememberCavsMesh(MeshConfig(dataDir, source))
    CompositionLocalProvider(LocalCavsMesh provides mesh) {
        Screens()
    }
}
```

`rememberCavsMesh` opens the mesh once for its configuration and closes it when it leaves the
composition (or the configuration changes). Most apps keep one mesh outside the UI (in an
application object or a dependency container) and pass it in; use `rememberCavsMesh` when the
UI owns it. `LocalCavsMesh` passes it down without threading it through every function.

## A model's state

```kotlin
val model = rememberModelState(mesh)

when (val s = model.state) {
    ModelState.Idle -> Button(onClick = { model.load("gemma-3-1b-it") }) { Text("Download") }
    is ModelState.Downloading -> LinearProgressIndicator(progress = { s.fraction ?: 0f })
    is ModelState.Loading -> Text("${s.phase}…")
    is ModelState.Ready -> Text("Ready on ${s.ready.device}")
    is ModelState.Failed -> Text("Failed (${s.code}): ${s.error.message}")
}
```

- `load(reference, options)` starts (or restarts) making the model ready; a new `load` replaces
  the one in progress. The state goes `Loading("resolve")` → `Downloading` → `Loading(verify,
  materialize, load)` → `Ready`, or `Failed` with the error and its `code`.
- `cancel()` stops it and returns to `Idle` (unless it was ready); what was downloaded stays.
- `requested` is the reference last asked for.
- `ModelState.Ready.reference` is the reference to chat with; `model` is the exact `name@vN`.

`ModelStateHolder(scope, ensure)` can be built outside composition (a ViewModel) with
`mesh::ensure`.

## A chat

```kotlin
val chat = rememberChatState(mesh)
val ready = model.state as? ModelState.Ready ?: return

ChatMessageList(chat.messages, Modifier.weight(1f)) { entry ->
    Text(entry.text)          // your bubble; entry.isStreaming, entry.error, entry.response…
}
if (chat.isStreaming) {
    Button(onClick = chat::stop) { Text("Stop") }
} else {
    Button(onClick = { chat.send(ready.reference, input) }) { Text("Send") }
}
```

`ChatState` holds the conversation as snapshot state:

- `send(reference, text, attachments)` adds the user's message and streams the answer into a new
  entry; it returns `false` while another answer is being written.
- The answer's text reaches the snapshot at most every 33 ms (`textUpdateMs`): Compose redraws
  a few dozen times a second, not on every piece.
- `stop()` ends the answer; the entry keeps its text and `stopped = true`.
- A failure ends the entry with `error` (and sets `chat.error`); the next `send` clears
  `chat.error`, and failed answers are not sent back to the model.
- `settings` (`ChatSettings`: system prompt, temperature, top-k, top-p, max tokens, reasoning)
  apply to the next `send`.
- Each conversation has a `session`, so follow-ups do not recompute the conversation; `clear()`
  starts a new one and releases the old one in the runtime.

Like the model holder, `ChatState(scope, mesh::chatStream, mesh::resetSession)` works outside
composition.

## The chat list

`ChatMessageList` is a `LazyColumn` that behaves like a chat:

- while an answer streams, the newest text stays in view;
- when the user scrolls back, it stays where they put it; reaching the end again, a new user
  message, or the `scrollToBottom` control (a slot you fill) follows again;
- it follows at the next frame, without animation, and never scrolls inside a layout pass, so
  the text neither jumps nor flickers.

```kotlin
ChatMessageList(
    chat.messages,
    scrollToBottom = { onClick ->
        SmallFloatingActionButton(onClick, Modifier.align(Alignment.BottomCenter)) { Text("↓") }
    },
) { entry -> Bubble(entry) }
```

For a list of your own, the same behaviour is `rememberFollowBottom(listState, newestUserMessage)`
plus `Modifier.followBottom(state)` on the `LazyColumn`; `LazyListState.scrollToEnd()` scrolls
to the very end of the last item.

Keep message ids stable (`ChatEntry.id`) and avoid animating item placement while an answer
streams: both make long answers jump.
