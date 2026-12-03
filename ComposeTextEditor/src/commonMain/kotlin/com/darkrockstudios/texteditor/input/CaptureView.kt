package com.darkrockstudios.texteditor.input

import androidx.compose.runtime.Composable
import com.darkrockstudios.texteditor.state.TextEditorState

/**
 * Platform-specific composable that captures the current view for IME synchronization.
 * On Android, this stores the View in the state's platformExtensions for use by IME.
 * On iOS, this registers the text input a session binds to, under [editorToken].
 * On other platforms, this is a no-op.
 *
 * @param editorToken Names this editor to its input sessions: one per composed editor, so
 *   editors that share a state each get their own.
 */
@Composable
expect fun CaptureViewForIme(state: TextEditorState, editorToken: Any = state)
