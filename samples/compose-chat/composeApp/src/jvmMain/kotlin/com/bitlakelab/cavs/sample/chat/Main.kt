package com.bitlakelab.cavs.sample.chat

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.bitlakelab.cavs.mesh.Device
import java.io.File

/**
 * The desktop sample. Settings, each a system property (`-Dcavs.sample.source=…`) or an
 * environment variable (`CAVS_SAMPLE_SOURCE=…`):
 *
 * - `source`: the model source; with it set the sample connects at once;
 * - `token`: the source's token, if it needs one;
 * - `model`: a model to load at once (`gemma-3-1b-it`, `name@v2`…);
 * - `device`: `Cpu`, `Gpu` or `Auto` (the default);
 * - `threads`: CPU threads for the model (by default the runtime chooses);
 * - `maxTokens`: the longest answer, in tokens;
 * - `dataDir`: where models are kept (by default `~/.cavs-compose-chat`).
 */
fun main() {
    val config = desktopConfig()
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "CAVS chat sample",
            state = rememberWindowState(width = 900.dp, height = 760.dp),
        ) {
            App(config)
        }
    }
}

/** The sample's settings from system properties and the environment. */
fun desktopConfig(): SampleConfig {
    fun setting(name: String): String? =
        System.getProperty("cavs.sample.$name")?.takeIf { it.isNotBlank() }
            ?: System.getenv("CAVS_SAMPLE_" + name.replace(Regex("([a-z])([A-Z])"), "$1_$2").uppercase())?.takeIf { it.isNotBlank() }
    val source = setting("source")
    return SampleConfig(
        dataDir = setting("dataDir") ?: File(System.getProperty("user.home"), ".cavs-compose-chat").path,
        source = source ?: "",
        token = setting("token"),
        model = setting("model") ?: "",
        device = setting("device")?.let { d -> Device.entries.first { it.name.equals(d, ignoreCase = true) } } ?: Device.Auto,
        threads = setting("threads")?.toInt(),
        maxTokens = setting("maxTokens")?.toInt(),
        autoStart = source != null,
        log = { println("[sample] $it") },
    )
}
