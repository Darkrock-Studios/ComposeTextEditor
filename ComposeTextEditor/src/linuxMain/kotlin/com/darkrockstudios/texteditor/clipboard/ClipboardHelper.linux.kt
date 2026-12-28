@file:OptIn(ExperimentalComposeUiApi::class)

package com.darkrockstudios.texteditor.clipboard

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.text.AnnotatedString
import com.darkrockstudios.texteditor.RichTextStyles
import kotlin.coroutines.cancellation.CancellationException

/**
 * The native clipboard carries plain text only, so formatting reaches other applications in
 * neither direction. The last copy made in this process is kept beside it, and stands for
 * the clipboard's content for as long as that is still the same text.
 */
actual object ClipboardHelper {
	private var lastCopy: ClipboardPaste? = null

	internal suspend fun read(clipboard: Clipboard): ClipboardPaste? {
		val text = clipboard.getClipEntry()?.getPlainText()?.takeIf { it.isNotEmpty() } ?: return null
		return lastCopy?.takeIf { it.text.text == text } ?: ClipboardPaste(AnnotatedString(text), null, null)
	}

	actual suspend fun getText(
		clipboard: Clipboard,
		styles: RichTextStyles,
		allowedLinkSchemes: Set<String>,
	): AnnotatedString? = read(clipboard)?.text

	actual suspend fun getPlainText(clipboard: Clipboard): String? = read(clipboard)?.text?.text

	actual suspend fun setText(
		clipboard: Clipboard,
		text: AnnotatedString,
		styles: RichTextStyles,
		copyId: Long?,
		html: String?,
	): Boolean = try {
		clipboard.setClipEntry(ClipEntry.withPlainText(text.text))
		lastCopy = ClipboardPaste(text, html, copyId)
		true
	} catch (e: CancellationException) {
		throw e
	} catch (e: IllegalStateException) {
		// How the native window reports a write the system refused.
		println("ComposeTextEditor: could not write the clipboard: $e")
		false
	}

	actual suspend fun readCopyId(clipboard: Clipboard): Long? = read(clipboard)?.copyId

	actual val supportsCopyProvenance: Boolean get() = true
}

internal actual suspend fun readClipboardPaste(
	clipboard: Clipboard,
	styles: RichTextStyles,
	allowedLinkSchemes: Set<String>,
): ClipboardPaste? = ClipboardHelper.read(clipboard)
