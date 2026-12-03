package com.darkrockstudios.texteditor.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.TextInputContainer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeOptions
import androidx.compose.ui.text.input.TextEditingScope
import androidx.compose.ui.uikit.LocalTextInputContainer
import com.darkrockstudios.texteditor.state.TextEditorState
import kotlinx.coroutines.flow.filterNotNull

/**
 * Registers the editor's platform text input with the scene: the `UITextInput` view an
 * input session binds to, found by the request's `editorToken`. Without it a session
 * gets no view and the keyboard never comes up. The view covers the canvas, the frame
 * the request's rectangles are measured against.
 */
@OptIn(InternalComposeUiApi::class)
@Composable
actual fun CaptureViewForIme(state: TextEditorState, editorToken: Any) {
	val container = LocalTextInputContainer.current
	var holder by remember { mutableStateOf<TextInputContainer.Holder?>(null) }

	DisposableEffect(container, state, editorToken) {
		val delegate = EditorTextInputDelegate(state, editorToken)
		val created = container.createTextInput(delegate)
		holder = created
		onDispose {
			delegate.removed = true
			created.remove()
			if (holder === created) holder = null
		}
	}

	LaunchedEffect(holder) {
		val current = holder ?: return@LaunchedEffect
		snapshotFlow { state.canvasBoundsInRoot() }.filterNotNull().collect(current::setRect)
	}
}

/**
 * The editor as UIKit sees it while no session is bound to its view. Edits reach the
 * editor only while it takes input; a read-only or unfocused editor keeps its text.
 */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
private class EditorTextInputDelegate(
	private val state: TextEditorState,
	override val editorToken: Any,
) : TextInputContainer.Delegate {

	override val text: String get() = state.getAllPlainText()

	/** Set once the view is removed: a late callback from UIKit then edits nothing. */
	var removed = false

	override val isFocused: Boolean get() = state.isFocused

	override val selectionTextRange: TextRange get() = state.selectionAsTextRange()

	override val markedTextRange: TextRange? get() = state.composingAsTextRange()

	override val imeOptions: ImeOptions get() = state.skikoImeOptions()

	override fun insertText(text: String) = edit { commitText(text, 1) }

	override fun replaceRange(range: TextRange, text: String) = edit {
		setComposingRegion(range.start, range.end)
		setComposingText(text, 1)
		finishComposingText()
	}

	override fun deleteBackward() = edit {
		if (state.selectionAsTextRange().collapsed) deleteSurroundingTextInCodePoints(1, 0) else commitText("", 0)
	}

	override fun setSelectedText(range: TextRange?) = edit {
		val selection = range ?: TextRange(state.getTextLength())
		setSelection(selection.start, selection.end)
	}

	override fun setMarkedText(markedText: String?, selectedRange: TextRange) {
		if (markedText == null) unmarkText() else edit { setComposingText(markedText, 1) }
	}

	override fun unmarkText() = edit { finishComposingText() }

	private inline fun edit(crossinline block: TextEditingScope.() -> Unit) {
		// The token is the editor's own requester (BasicTextEditor): with two editors on one
		// state, only the one taking input edits.
		val takesInput = (editorToken as? TextInputRequester)?.takesInput ?: state.isFocused
		if (!removed && takesInput) state.platformEdit { block() }
	}
}
