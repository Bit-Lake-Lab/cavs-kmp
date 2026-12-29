# Chat and streaming

## One answer

```kotlin
mesh.ensure("gemma-3-1b-it").collect { }       // once, before chatting

val response = mesh.chat(
    "gemma-3-1b-it",
    ChatRequest(listOf(ChatMessage.user("What is the capital of France?"))),
)
println(response.text)
```

Call `chat` with the same reference that was passed to `ensure`.

`ChatResponse` carries the text, the reasoning (when asked for), tool calls, `finishReason`
(`stop`, `length`, `tool_calls` or `cancelled`), token counts, `timings`, and the device it ran
on.

## Streaming

`chatStream` emits the answer as it is written: `ChatEvent.Delta` pieces, then one
`ChatEvent.Done` with the whole response.

```kotlin
val text = StringBuilder()
mesh.chatStream(model, request).collect { e ->
    when (e) {
        is ChatEvent.Delta -> { text.append(e.text); show(text) }
        is ChatEvent.Done -> showStats(e.response.timings)
    }
}
```

To stop an answer, cancel the coroutine that collects it: the runtime stops writing at once.

Pieces can arrive faster than a screen refreshes. Updating the UI on every piece makes it
flicker and costs battery; batch them (the `compose` module's `ChatState` shows the text at
most every 33 ms) — see [Compose](compose.md).

## A conversation

The model sees the messages in the request, nothing else. Send the whole conversation each
time, oldest first, with a system message first if any:

```kotlin
val history = mutableListOf(ChatMessage.system("Answer briefly."))
history += ChatMessage.user("Name a planet.")
val first = mesh.chat(model, ChatRequest(history, session = "chat-42"))
history += ChatMessage.assistant(first.text)
history += ChatMessage.user("Another one?")
val second = mesh.chat(model, ChatRequest(history, session = "chat-42"))
println(second.timings.reusedTokens)   // what was not computed again
```

`session` lets the runtime keep the conversation's context between requests and compute only
what is new. Use one id per conversation, and `mesh.resetSession(id)` when it is deleted or
started over. A few sessions are kept at once (`named_sessions`, 4 by default); the oldest is
dropped when a new one needs room, which only costs recomputing it.

## Sampling

```kotlin
ChatRequest(messages, temperature = 0.7f, topK = 64, topP = 0.95f, maxTokens = 512, seed = 7)
```

`temperature = 0f` always picks the most likely token (repeatable answers). `maxTokens` bounds
the answer; `finishReason == "length"` says it was cut there. `stop` ends the answer at any of
the given strings.

## Thinking

Models whose template has a thinking mode (Gemma 4) think before answering with
`reasoning = true`; the thoughts come back in `ChatResponse.reasoning`, the answer in `text`.

## Tools (function calling)

Describe functions as JSON Schema; the model may answer with calls instead of text:

```kotlin
val weather = ToolSpec(
    name = "get_weather",
    description = "The current weather in a city",
    parametersJson = """{"type":"object","properties":{"city":{"type":"string"}},"required":["city"]}""",
)
val messages = mutableListOf(ChatMessage.user("Is it raining in Lisbon?"))
val r = mesh.chat(model, ChatRequest(messages, tools = listOf(weather)))
if (r.toolCalls.isNotEmpty()) {
    messages += ChatMessage(Role.Assistant, listOf(Part.Text(r.text)), toolCalls = r.toolCalls)
    for (call in r.toolCalls) {
        messages += ChatMessage.tool(call.id, runTool(call.name, call.argumentsJson))
    }
    val answer = mesh.chat(model, ChatRequest(messages, tools = listOf(weather)))
    println(answer.text)
}
```

The model's own chat template renders the tools (Gemma 4, FunctionGemma); models without tool
support ignore them or answer in text.

## Answers in JSON

`responseFormat` holds the answer to a JSON Schema, a token at a time:

```kotlin
val reply = mesh.chat(
    "qwen3-4b",
    ChatRequest(
        messages = listOf(ChatMessage.user("Ana is 34 and lives in Madrid.")),
        responseFormat = ResponseFormat.JsonSchema(
            """{"type":"object","properties":{"name":{"type":"string"},"age":{"type":"integer"}},
                "required":["name","age"],"additionalProperties":false}""",
        ),
    ),
)
```

The text is whole JSON unless `maxTokens` or the context ends first. `ResponseFormat.JsonObject`
takes any object. A schema with a keyword that cannot be held (`pattern`, `uniqueItems`…) is
refused; with `strict = false` that keyword is left to the model.

`ToolSpec(strict = true)` does the same for the arguments of a call, on the models that write
their calls as JSON after a marker (Qwen, Hermes, Mistral).

## Decisions

`decide` asks typed questions and generates no text: every option gets a probability.

```kotlin
val d = mesh.decide(
    "qwen3-4b",
    state = "I was charged twice.",
    questions = mapOf("team" to Question.Choice("billing", "shipping"), "angry" to Question.YesNo()),
)
val team = d.answers["team"] as Answer.Choice   // team.choice, team.probabilities
```
