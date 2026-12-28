package com.darkrockstudios.texteditor.input

import androidx.compose.ui.platform.PlatformTextInputSession
import androidx.compose.ui.text.input.ImeOptions
import com.darkrockstudios.texteditor.state.TextEditorState

actual class TextEditorTextInputService actual constructor(
	private val state: TextEditorState,
	private val editorToken: Any,
) {
	actual suspend fun startInput(session: PlatformTextInputSession): Nothing =
		state.startSkikoInputSession(session, { ImeOptions.Default }, editorToken = editorToken)
}

internal actual val startsInputQuietly: Boolean = true
