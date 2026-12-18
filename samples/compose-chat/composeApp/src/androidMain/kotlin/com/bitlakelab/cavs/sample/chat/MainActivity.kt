package com.bitlakelab.cavs.sample.chat

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.bitlakelab.cavs.mesh.Device

/**
 * The Android sample. Models are kept in the app's files directory. The source can be typed in,
 * or passed when starting the activity:
 *
 * ```
 * adb shell am start -n com.bitlakelab.cavs.sample.chat/.MainActivity \
 *     --es source http://10.0.2.2:8787 --es model gemma-3-1b-it
 * ```
 *
 * (`10.0.2.2` is the machine running the emulator.)
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val source = intent.getStringExtra("source")
        val config = SampleConfig(
            dataDir = filesDir.resolve("cavs").path,
            source = source ?: "http://10.0.2.2:8787",
            token = intent.getStringExtra("token"),
            model = intent.getStringExtra("model").orEmpty(),
            device = intent.getStringExtra("device")
                ?.let { d -> Device.entries.firstOrNull { it.name.equals(d, ignoreCase = true) } } ?: Device.Auto,
            autoStart = source != null,
            log = { Log.i("CavsSample", it) },
        )
        setContent { App(config) }
    }
}
