package com.darkrockstudios.texteditor.input

import androidx.compose.ui.platform.PlatformTextInputSession
import com.darkrockstudios.texteditor.state.TextEditorState

/**
 * Platform-specific text input service that handles IME integration.
 * On Android, this creates a PlatformTextInputMethodRequest with an InputConnection.
 * Desktop, iOS, native macOS and Linux, and WASM start the skiko request shared in `skikoMain`
 * (composed input, marked text, autocorrect, and on web and iOS plain typing too).
 *
 * @param editorToken The token [CaptureViewForIme] registered this editor under.
 */
expect class TextEditorTextInputService(state: TextEditorState, editorToken: Any = state) {
	/**
	 * Starts the platform-specific input method.
	 * On Android: opens the soft keyboard and establishes an InputConnection.
	 * On Desktop, iOS, native macOS and Linux, and WASM: starts the platform's input-method session.
	 *
	 * This function never returns normally: it suspends until cancelled.
	 */
	suspend fun startInput(session: PlatformTextInputSession): Nothing
}

/**
 * Whether a session may start with the soft keyboard asked to stay down, for input turned
 * back on under focus. On Android the request to hide cancels the session's own request
 * to show before either reaches the keyboard; desktop has none, JVM or native. On iOS and the
 * web the keyboard is tied to the session's first responder or focused field.
 */
internal expect val startsInputQuietly: Boolean
