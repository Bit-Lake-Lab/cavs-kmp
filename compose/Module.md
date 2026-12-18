# Module compose

Compose Multiplatform helpers for the CAVS Mesh runtime, on Android, iOS and the desktop:

- `rememberCavsMesh`: the mesh, opened for as long as it stays in the composition;
- `ModelStateHolder` (`rememberModelState`): a model's download, load, ready and failure as
  Compose state;
- `ChatState` (`rememberChatState`): a conversation, the answer streaming into snapshot state,
  with stop and errors;
- `ChatMessageList` and `rememberFollowBottom`: a chat list that keeps the newest text in view
  without jumping or flickering, and lets the user scroll back.

# Package com.bitlakelab.cavs.compose

The state holders and composables.
