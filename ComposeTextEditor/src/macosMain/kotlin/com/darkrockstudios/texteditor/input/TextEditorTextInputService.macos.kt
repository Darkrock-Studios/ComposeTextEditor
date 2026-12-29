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
import platform.AppKit.NSWindow
import platform.AppKit.NSWindowDidBecomeKeyNotification
import platform.Foundation.NSNotificationCenter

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
		// Not the current event's window: that can be the one this editor's was opened from.
		view.attachTo(NSApp?.keyWindow)
		// An editor focused as its window opens can have no key window yet. The first key would
		// attach the view too, but a dead key is lost to an input method activated under it.
		val center = NSNotificationCenter.defaultCenter
		val keyWindowObserver = center.addObserverForName(NSWindowDidBecomeKeyNotification, null, null) {
			view.attachIfWaiting(it?.`object` as? NSWindow)
		}
		launch { snapshotFlow { request.state.composition }.collect(view::compositionChanged) }
		launch {
			state.caretRectChanges(request).collect { view.inputContext?.invalidateCharacterCoordinates() }
		}
		try {
			session.startInputMethod(request)
		} finally {
			center.removeObserver(keyWindowObserver)
			if (editor?.typeThroughInputMethod === type) editor?.typeThroughInputMethod = null
			view.detach()
		}
	}
}
