package com.darkrockstudios.texteditor.input

import com.darkrockstudios.texteditor.state.TextEditorState

/**
 * Nothing to push: Compose's text input watches the shared request itself, and native
 * macOS's input view reads the text live.
 */
@Suppress("UNUSED_PARAMETER")
actual class ImeCursorSync actual constructor(
	state: TextEditorState
) {
	actual fun startSync() = Unit

	actual fun stopSync() = Unit
}
