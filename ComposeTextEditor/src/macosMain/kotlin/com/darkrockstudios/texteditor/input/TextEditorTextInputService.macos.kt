package com.darkrockstudios.texteditor.input

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputSession
import androidx.compose.ui.text.input.ImeOptions
import com.darkrockstudios.texteditor.state.TextEditorState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import platform.AppKit.NSApp
import platform.AppKit.currentEvent

/**
 * macOS: the shared skiko session, with the input method driven from here. Compose's
 * native macOS window hands the editor bare key events and never asks AppKit's input
 * methods about them, so on its own it has no dead keys, press-and-hold accents, CJK
 * input or emoji picker. A [TextInputView] in the window supplies them.
 */
actual class TextEditorTextInputService actual constructor(
	private val state: TextEditorState,
	private val editorToken: Any,
) {
	actual suspend fun startInput(session: PlatformTextInputSession): Nothing =
		state.startSkikoInputSession(
			AppKitInputSession(state, editorToken as? TextInputRequester, session),
			{ ImeOptions.Default },
			editorToken = editorToken,
		)
}

internal actual val startsInputQuietly: Boolean = true

/** Keeps a [TextInputView] serving the request for as long as Compose's own [session] runs it. */
@OptIn(ExperimentalComposeUiApi::class)
private class AppKitInputSession(
	private val state: TextEditorState,
	private val editor: TextInputRequester?,
	private val session: PlatformTextInputSession,
) : PlatformTextInputSession {
	override suspend fun startInputMethod(request: PlatformTextInputMethodRequest): Nothing = coroutineScope {
		val view = TextInputView(state, request)
		val type = view::type
		editor?.typeThroughInputMethod = type
		// The click that focused the editor names its window. Without one yet, or with
		// another window's, the first key typed does.
		view.attachTo(NSApp?.currentEvent?.window ?: NSApp?.keyWindow)
		launch { snapshotFlow { request.state.composition }.collect(view::compositionChanged) }
		launch {
			snapshotFlow {
				// The rectangle follows the scroll without observing it.
				state.scrollState.value
				state.scrollX
				request.focusedRectInRoot()
			}.collect { view.inputContext?.invalidateCharacterCoordinates() }
		}
		try {
			session.startInputMethod(request)
		} finally {
			if (editor?.typeThroughInputMethod === type) editor?.typeThroughInputMethod = null
			view.detach()
		}
	}
}
