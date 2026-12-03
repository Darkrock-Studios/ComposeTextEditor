package com.darkrockstudios.texteditor.input

import androidx.compose.runtime.Composable
import com.darkrockstudios.texteditor.state.TextEditorState

/**
 * Desktop implementation - no-op since there's no Android View to capture.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
actual fun CaptureViewForIme(state: TextEditorState, editorToken: Any) {
	// No-op on desktop
}
