package com.bitlakelab.cavs.sample.chat

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalTestApi::class)
class SampleTest {
    @Test
    fun theFirstScreenAsksForASource() = runComposeUiTest {
        setContent { App(SampleConfig(dataDir = "unused", source = "")) }
        onNodeWithTag("connect").assertIsNotEnabled()
        onNodeWithTag("source").performTextInput("http://127.0.0.1:8787")
        onNodeWithTag("connect").assertIsEnabled()
    }

    /**
     * The whole sample against a real model source, with the runtime's desktop binaries: the
     * model downloads and loads, a question is sent, the answer streams in. It runs when
     * `CAVS_SAMPLE_SOURCE` and `CAVS_SAMPLE_MODEL` are set (and `CAVS_SAMPLE_DATA_DIR`, where the
     * model goes; `CAVS_SAMPLE_DEVICE`, `CAVS_SAMPLE_THREADS` and `CAVS_SAMPLE_MAX_TOKENS` too).
     */
    @Test
    fun downloadsAModelAndChats() {
        val config = desktopConfig()
        assumeTrue("CAVS_SAMPLE_SOURCE and CAVS_SAMPLE_MODEL are not set", config.autoStart && config.model.isNotBlank())
        assumeTrue("CAVS_SAMPLE_DATA_DIR is not set", System.getenv("CAVS_SAMPLE_DATA_DIR") != null)
        runComposeUiTest(ComposeUiTestConfig(testTimeout = 30.minutes)) {
            setContent { App(config) }
            waitUntil(timeoutMillis = 20.minutes.inWholeMilliseconds) {
                onAllNodes(hasTestTag("ready-model")).fetchSemanticsNodes().isNotEmpty() ||
                    onAllNodes(hasTestTag("model-error")).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag("ready-model").assertExists("the model did not load")
            onNodeWithTag("input").performTextReplacement("What is the capital of France? Answer in one sentence.")
            onNodeWithTag("send").performClick()
            waitUntil(timeoutMillis = 10.minutes.inWholeMilliseconds) {
                onAllNodes(hasTestTag("answer-stats")).fetchSemanticsNodes().isNotEmpty() ||
                    onAllNodes(hasTestTag("answer-error")).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag("answer-stats").assertExists("the answer failed")
            val answer = onAllNodes(hasTestTag("answer"), useUnmergedTree = true).fetchSemanticsNodes().last()
            val text = answer.children.mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") }
            println("[sample] the answer, as shown: $text")
        }
    }
}
