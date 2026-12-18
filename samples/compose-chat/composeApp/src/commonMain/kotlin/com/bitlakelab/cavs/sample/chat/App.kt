package com.bitlakelab.cavs.sample.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bitlakelab.cavs.compose.ChatEntry
import com.bitlakelab.cavs.compose.ChatMessageList
import com.bitlakelab.cavs.compose.ChatSettings
import com.bitlakelab.cavs.compose.ChatState
import com.bitlakelab.cavs.compose.ModelState
import com.bitlakelab.cavs.compose.ModelStateHolder
import com.bitlakelab.cavs.compose.rememberCavsMesh
import com.bitlakelab.cavs.compose.rememberChatState
import com.bitlakelab.cavs.compose.rememberModelState
import com.bitlakelab.cavs.mesh.CavsMesh
import com.bitlakelab.cavs.mesh.Device
import com.bitlakelab.cavs.mesh.EnsureOptions
import com.bitlakelab.cavs.mesh.MeshConfig
import com.bitlakelab.cavs.mesh.RemoteModel
import com.bitlakelab.cavs.mesh.Role

/**
 * The sample: connect to a model source, pick a model, watch it download and load, and chat
 * with it, the answer streaming in.
 */
@Composable
fun App(config: SampleConfig) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                var source by remember { mutableStateOf(if (config.autoStart) config.source else null) }
                val connected = source
                if (connected == null) {
                    ConnectScreen(config) { source = it }
                } else {
                    // One mesh for the whole app, closed when this leaves the composition.
                    val mesh = rememberCavsMesh(MeshConfig(config.dataDir, connected, config.token))
                    ModelAndChat(mesh, config, onDisconnect = { source = null })
                }
            }
        }
    }
}

@Composable
private fun ConnectScreen(config: SampleConfig, onConnect: (String) -> Unit) {
    var source by remember { mutableStateOf(config.source) }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("CAVS chat sample", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Models come from a CAVS DB repository: its URL, or a local path.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            source, { source = it },
            label = { Text("Model source") },
            singleLine = true,
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().testTag("source"),
        )
        Button(onClick = { onConnect(source.trim()) }, enabled = source.isNotBlank(), modifier = Modifier.testTag("connect")) {
            Text("Connect")
        }
    }
}

@Composable
private fun ModelAndChat(mesh: CavsMesh, config: SampleConfig, onDisconnect: () -> Unit) {
    val model = rememberModelState(mesh)
    val chat = rememberChatState(mesh)
    var picking by remember { mutableStateOf(true) }
    LaunchedEffect(model) {
        chat.settings = ChatSettings(maxTokens = config.maxTokens)
        if (config.autoStart && config.model.isNotBlank()) {
            model.load(config.model, EnsureOptions(device = config.device, threads = config.threads))
        }
    }
    val state = model.state
    LaunchedEffect(state.label()) { config.log("model: ${state.label()}") }
    LaunchedEffect(state) { if (state is ModelState.Ready) picking = false }
    when {
        state is ModelState.Downloading || state is ModelState.Loading -> ProgressScreen(state, model)
        state is ModelState.Ready && !picking -> ChatScreen(
            chat, state, config,
            onChangeModel = { chat.clear(); picking = true },
        )
        else -> PickerScreen(mesh, config, model, onDisconnect)
    }
}

@Composable
private fun PickerScreen(mesh: CavsMesh, config: SampleConfig, holder: ModelStateHolder, onDisconnect: () -> Unit) {
    var reference by remember { mutableStateOf(holder.requested ?: config.model) }
    var device by remember { mutableStateOf(config.device) }
    var offered by remember { mutableStateOf<List<RemoteModel>?>(null) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(mesh) {
        runCatching { mesh.catalog() }
            .onSuccess { offered = it.sortedBy { m -> m.bytes } }
            .onFailure { catalogError = it.message ?: it.toString() }
    }
    val load = { holder.load(reference.trim(), EnsureOptions(device = device, threads = config.threads)) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pick a model", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onDisconnect) { Text("Change source") }
        }
        (holder.state as? ModelState.Failed)?.let { f ->
            Text(
                "Could not load ${holder.requested}: ${f.code ?: ""} ${f.error.message ?: f.error}",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("model-error"),
            )
        }
        OutlinedTextField(
            reference, { reference = it },
            label = { Text("Model (name, or name@vN)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("model"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Device.entries.forEach { d ->
                FilterChip(selected = device == d, onClick = { device = d }, label = { Text(d.name) })
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = load, enabled = reference.isNotBlank(), modifier = Modifier.testTag("load")) { Text("Download and load") }
        }
        HorizontalDivider()
        when {
            catalogError != null -> Text("The source's catalog could not be read: $catalogError", color = MaterialTheme.colorScheme.error)
            offered == null -> CircularProgressIndicator()
            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(offered.orEmpty(), key = { it.reference }) { m ->
                    Column(
                        Modifier.fillMaxWidth().clickable { reference = m.name }.padding(vertical = 8.dp),
                    ) {
                        Text(m.name, fontWeight = if (m.name == reference) FontWeight.Bold else FontWeight.Normal)
                        Text(
                            "${m.version} · ${megabytes(m.bytes)} · ${m.format}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressScreen(state: ModelState, holder: ModelStateHolder) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(holder.requested.orEmpty(), style = MaterialTheme.typography.titleMedium)
        val fraction = when (state) {
            is ModelState.Downloading -> state.fraction
            is ModelState.Loading -> state.fraction
            else -> null
        }
        if (fraction != null) {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().testTag("progress"))
        } else {
            LinearProgressIndicator(Modifier.widthIn(max = 420.dp).fillMaxWidth().testTag("progress"))
        }
        Text(state.label(), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = holder::cancel) { Text("Cancel") }
    }
}

@Composable
private fun ChatScreen(chat: ChatState, ready: ModelState.Ready, config: SampleConfig, onChangeModel: () -> Unit) {
    var input by remember { mutableStateOf("") }
    val last = chat.messages.lastOrNull()
    LaunchedEffect(last?.id, last?.isStreaming) {
        val r = last?.response
        if (last != null && last.role == Role.Assistant && !last.isStreaming) {
            config.log(
                if (r != null) "answer: ${r.completionTokens} tokens, ${r.timings.decodeTps.oneDecimal()} tokens/s on ${r.device}: ${last.text.take(80)}"
                else "answer ended: ${last.error?.message ?: "stopped"}",
            )
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ready.model, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("ready-model"))
                Text(
                    "on ${ready.ready.device.ifBlank { "?" }} · loaded in ${ready.ready.loadMs} ms" +
                        if (ready.ready.offline) " · offline" else "",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = { chat.clear() }, enabled = chat.messages.isNotEmpty()) { Text("New chat") }
            TextButton(onClick = onChangeModel) { Text("Change model") }
        }
        HorizontalDivider()
        ChatMessageList(
            chat.messages,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            scrollToBottom = { onClick ->
                SmallFloatingActionButton(onClick = onClick, modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)) { Text("↓") }
            },
        ) { entry -> Message(entry) }
        chat.error?.let { e ->
            Text(
                "The answer failed: ${e.message ?: e}",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                input, { input = it },
                placeholder = { Text("Message") },
                modifier = Modifier.weight(1f).testTag("input"),
                maxLines = 5,
            )
            Spacer(Modifier.padding(4.dp))
            if (chat.isStreaming) {
                Button(onClick = chat::stop, modifier = Modifier.testTag("stop")) { Text("Stop") }
            } else {
                Button(
                    onClick = { if (chat.send(ready.reference, input.trim())) input = "" },
                    enabled = input.isNotBlank(),
                    modifier = Modifier.testTag("send"),
                ) { Text("Send") }
            }
        }
    }
}

@Composable
private fun Message(entry: ChatEntry) {
    val mine = entry.role == Role.User
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .background(
                    if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(12.dp),
                )
                .padding(12.dp)
                .testTag(if (mine) "user-message" else "answer"),
        ) {
            Text(entry.text.ifEmpty { if (entry.isStreaming) "…" else "" })
            val r = entry.response
            when {
                entry.error != null -> Text(
                    "Failed: ${entry.error?.message}",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("answer-error"),
                )
                entry.stopped -> Text("Stopped", style = MaterialTheme.typography.bodySmall)
                r != null -> {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${r.completionTokens} tokens · ${r.timings.decodeTps.oneDecimal()} tokens/s · ${r.device}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("answer-stats"),
                    )
                }
            }
        }
    }
}

/** A short description of a model state, for the screen and the log. */
private fun ModelState.label(): String = when (this) {
    ModelState.Idle -> "idle"
    is ModelState.Downloading -> "downloading ${megabytes(bytesDone)} of ${if (bytesTotal > 0) megabytes(bytesTotal) else "?"}"
    is ModelState.Loading -> when (phase) {
        "resolve" -> "finding the model"
        "verify" -> "verifying"
        "materialize" -> "preparing"
        "load" -> "loading into memory"
        else -> phase
    }
    is ModelState.Ready -> "ready: $model on ${ready.device} (loaded in ${ready.loadMs} ms)"
    is ModelState.Failed -> "failed: ${code ?: ""} ${error.message ?: error}"
}

private fun megabytes(bytes: Long): String = "${(bytes + 500_000) / 1_000_000} MB"

private fun Double.oneDecimal(): String {
    val tenths = kotlin.math.round(this * 10).toLong()
    return "${tenths / 10}.${tenths % 10}"
}
