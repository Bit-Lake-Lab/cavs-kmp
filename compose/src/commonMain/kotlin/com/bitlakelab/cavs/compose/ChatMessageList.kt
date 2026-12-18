package com.bitlakelab.cavs.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.bitlakelab.cavs.mesh.Role
import kotlinx.coroutines.launch

/**
 * A chat's messages in a `LazyColumn` that keeps the newest text in view as an answer streams,
 * the way [rememberFollowBottom] describes. It draws nothing itself: [message] draws each
 * [ChatEntry] (a bubble, Markdown, an error), and [scrollToBottom] draws the control that brings
 * a user who scrolled back to the end, when there is more below (it gets the action to call).
 *
 * Items are keyed by [ChatEntry.id], so a streaming answer updates in place.
 *
 * @param messages The conversation, oldest first ([ChatState.messages]).
 * @param modifier For the list's box.
 * @param listState The list's state, to read or drive it from outside.
 * @param contentPadding Padding around the messages.
 * @param verticalArrangement Space between messages.
 * @param scrollToBottom Shown over the list while the user is away from the end; it is in a
 *   `Box`, so `Modifier.align(Alignment.BottomCenter)` places it.
 * @param message One message.
 */
@Composable
fun ChatMessageList(
    messages: List<ChatEntry>,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(vertical = 12.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    scrollToBottom: @Composable BoxScope.(onClick: () -> Unit) -> Unit = {},
    message: @Composable LazyItemScope.(ChatEntry) -> Unit,
) {
    val newestUser = messages.lastOrNull { it.role == Role.User }?.id
    val follow = rememberFollowBottom(listState, newestUser)
    val scope = rememberCoroutineScope()
    Box(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.followBottom(follow).testTag(ChatMessageListTestTag),
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
        ) {
            items(messages, key = { it.id }) { entry -> message(entry) }
        }
        if (!follow.following && listState.canScrollForward) {
            scrollToBottom {
                follow.following = true
                scope.launch { listState.scrollToEnd() }
            }
        }
    }
}

/** The test tag of [ChatMessageList]'s `LazyColumn`. */
const val ChatMessageListTestTag: String = "cavs-chat-messages"
