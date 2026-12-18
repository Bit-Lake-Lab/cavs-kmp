package com.bitlakelab.cavs.sample.chat

import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIViewController

/**
 * The iOS sample's screen, shown by the Swift app in `iosApp/`. Models are kept under the app's
 * Application Support directory. The source and model can be set in the Xcode scheme's
 * environment (`CAVS_SAMPLE_SOURCE`, `CAVS_SAMPLE_MODEL`) or typed in.
 */
@Suppress("FunctionName", "unused") // Called from Swift.
fun MainViewController(): UIViewController {
    val support = NSFileManager.defaultManager.URLsForDirectory(NSApplicationSupportDirectory, NSUserDomainMask)
        .firstOrNull()?.let { (it as platform.Foundation.NSURL).path } ?: error("no Application Support directory")
    val env = NSProcessInfo.processInfo.environment
    val source = (env["CAVS_SAMPLE_SOURCE"] as? String)?.takeIf { it.isNotBlank() }
    val config = SampleConfig(
        dataDir = "$support/cavs",
        source = source ?: "http://127.0.0.1:8787",
        token = env["CAVS_SAMPLE_TOKEN"] as? String,
        model = (env["CAVS_SAMPLE_MODEL"] as? String).orEmpty(),
        autoStart = source != null,
        log = { println("[sample] $it") },
    )
    return ComposeUIViewController { App(config) }
}
