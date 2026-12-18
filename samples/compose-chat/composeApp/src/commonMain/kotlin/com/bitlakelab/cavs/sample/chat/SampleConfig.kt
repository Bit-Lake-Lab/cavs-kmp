package com.bitlakelab.cavs.sample.chat

import com.bitlakelab.cavs.mesh.Device

/**
 * What the sample starts with. Each platform's entry point fills it in: the data directory is
 * the platform's, the rest can come from the command line, the environment or an intent.
 *
 * @property dataDir Where the mesh keeps the models it pulls.
 * @property source The model source to offer (a CAVS DB repository URL or path).
 * @property token The source's token, if it needs one.
 * @property model A model reference to offer (`gemma-3-1b-it`, `name@v2`…).
 * @property device Where to run the model.
 * @property threads CPU threads for the model; `null` lets the runtime choose.
 * @property maxTokens The longest answer, in tokens; `null` lets the model decide.
 * @property autoStart Connect to [source] at once, and load [model] when it is set, without
 *   waiting for a tap.
 * @property log Where the sample reports what happens (standard output on the desktop).
 */
data class SampleConfig(
    val dataDir: String,
    val source: String,
    val token: String? = null,
    val model: String = "",
    val device: Device = Device.Auto,
    val threads: Int? = null,
    val maxTokens: Int? = null,
    val autoStart: Boolean = false,
    val log: (String) -> Unit = {},
)
