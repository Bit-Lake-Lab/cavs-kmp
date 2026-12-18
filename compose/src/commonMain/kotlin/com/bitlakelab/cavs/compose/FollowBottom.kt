package com.bitlakelab.cavs.compose

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.launch

/**
 * Whether a chat list keeps its newest line in view while an answer streams in.
 *
 * It follows while the user is at the end. Scrolling back towards older messages (a finger, a
 * wheel, a fling) stops it and the list stays where the user put it; reaching the end again,
 * [following] set to true (a "scroll to the bottom" button), or a new message from the user
 * resumes it. Attach it to the list with [Modifier.followBottom]; create it with
 * [rememberFollowBottom].
 */
@Stable
class FollowBottomState internal constructor() {
    /** True while the list sticks to its end. */
    var following: Boolean by mutableStateOf(true)

    /** Notices the user's own scrolling, not the list's programmatic scrolls. */
    internal val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed.y > 0f) following = false // the list moved towards older messages
            return Offset.Zero
        }
    }
}

/** Lets [state] see the user's scrolling. Put it on the list (the `LazyColumn`). */
fun Modifier.followBottom(state: FollowBottomState): Modifier = nestedScroll(state.connection)

/**
 * Keeps [listState]'s end in view as its content grows, while [FollowBottomState.following].
 *
 * The list is moved without animation, at most once a frame, and never inside a layout pass: a
 * scroll per token, or one started while the list measures, makes a streaming answer jump and
 * flicker (and Compose rejects a scroll during measure). Pass the key of the newest message the
 * user sent as [newestUserMessage]: when it changes, the list follows again.
 */
@Composable
fun rememberFollowBottom(listState: LazyListState, newestUserMessage: Any? = null): FollowBottomState {
    val follow = remember(listState) { FollowBottomState() }
    LaunchedEffect(listState, newestUserMessage) {
        if (newestUserMessage != null) {
            follow.following = true
            listState.scrollToEnd()
        }
    }
    LaunchedEffect(listState, follow) {
        // Grew past the end while following: go to the new end, once per change.
        launch {
            snapshotFlow { follow.following && listState.canScrollForward }
                .collect { behind ->
                    if (behind && !listState.isScrollInProgress) {
                        listState.scrollToEnd { follow.following && !listState.isScrollInProgress }
                    }
                }
        }
        // The user scrolled back to the end: follow again.
        launch {
            snapshotFlow { listState.canScrollForward }.collect { more -> if (!more) follow.following = true }
        }
    }
    return follow
}

/**
 * Puts the end of the last item at the bottom of the viewport, at the next frame. A change seen
 * during a layout pass (the list grew) must not scroll inside that pass. [stillWanted] is asked
 * again after waiting for the frame; the scroll is skipped when it says no.
 */
suspend fun LazyListState.scrollToEnd(stillWanted: () -> Boolean = { true }) {
    withFrameNanos { }
    if (!stillWanted()) return
    val n = layoutInfo.totalItemsCount
    if (n == 0) return
    // An offset past the item's end: the list stops at its real end.
    scrollToItem(n - 1, scrollOffset = Int.MAX_VALUE / 4)
}
