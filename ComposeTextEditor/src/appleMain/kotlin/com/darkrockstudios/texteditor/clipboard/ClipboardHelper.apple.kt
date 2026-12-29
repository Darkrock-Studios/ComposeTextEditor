package com.darkrockstudios.texteditor.clipboard

import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.text.AnnotatedString
import com.darkrockstudios.texteditor.html.DEFAULT_LINK_SCHEMES
import com.darkrockstudios.texteditor.html.HtmlDocument
import com.darkrockstudios.texteditor.html.toAnnotatedStringFromHtml
import com.darkrockstudios.texteditor.html.toHtml
import com.darkrockstudios.texteditor.RichTextStyles

/**
 * Copies put one pasteboard item holding the selection as `public.html` beside its
 * `public.utf8-plain-text`, which Notes, Mail and Safari paste styled, and the copy id in
 * a private type. Pastes prefer the markup another app or this editor offered and fall
 * back to the plain text; several items paste one per line, as on Android.
 */
actual object ClipboardHelper {
	actual suspend fun getText(
		clipboard: Clipboard,
		styles: RichTextStyles,
		allowedLinkSchemes: Set<String>,
	): AnnotatedString? = systemPasteboard.readStyled(styles, allowedLinkSchemes).text

	actual suspend fun getPlainText(clipboard: Clipboard): String? =
		systemPasteboard.readPlain()

	actual suspend fun setText(
		clipboard: Clipboard,
		text: AnnotatedString,
		styles: RichTextStyles,
		copyId: Long?,
		html: String?,
	): Boolean = systemPasteboard.writeStyled(text.text, html ?: text.toHtml(styles), copyId)

	actual suspend fun readCopyId(clipboard: Clipboard): Long? = systemPasteboard.readCopyId()

	actual val supportsCopyProvenance: Boolean get() = true
}

/** The `UIPasteboard` or `NSPasteboard` every app shares, which Compose's `Clipboard` stands for here. */
internal expect val systemPasteboard: NativeClipboard

internal const val HTML_TYPE = "public.html"
internal const val TEXT_TYPE = "public.utf8-plain-text"
internal const val COPY_ID_TYPE = "com.darkrockstudios.texteditor.copy-id"

/**
 * What a paste read: the text to insert, the markup it came from, the copy id this
 * editor attached to its own copy, and the markup as parsed where the text came from it.
 */
internal class PasteboardPaste(
	val text: AnnotatedString?,
	val html: String?,
	val copyId: Long?,
	val document: HtmlDocument? = null,
)

/**
 * The markup parsed with [styles] where there is some, else the plain text. This
 * editor's own copy must paste the characters it copied, which the in-editor span buffer
 * matches against, so its markup is used only where it re-parses to them. Several items
 * paste as their texts one per line.
 */
internal fun NativeClipboard.readStyled(
	styles: RichTextStyles,
	allowedLinkSchemes: Set<String> = DEFAULT_LINK_SCHEMES,
): PasteboardPaste {
	if (itemCount > 1) return PasteboardPaste(itemTextsByLine()?.let(::AnnotatedString), html = null, copyId = null)
	val plain = firstText()
	val copyId = readCopyId()
	val html = textOfType(HTML_TYPE)
	val document = html?.let { parsePasteHtml(it, styles, allowedLinkSchemes) }
		?.takeIf { copyId == null || it.text.text == plain }
	// Markup the text did not come from describes other text, so its blocks cannot apply.
	return PasteboardPaste(
		text = document?.text ?: plain?.let(::AnnotatedString),
		html = html?.takeIf { document != null },
		copyId = copyId,
		document = document,
	)
}

/** The copy id this editor attached to the pasteboard's content, or null. */
internal fun NativeClipboard.readCopyId(): Long? = textOfType(COPY_ID_TYPE)?.toLongOrNull()

/** The source's own plain text, or the text of its markup where it offered none. */
internal fun NativeClipboard.readPlain(): String? {
	if (itemCount > 1) return itemTextsByLine()
	return firstText()
		?: textOfType(HTML_TYPE)?.toAnnotatedStringFromHtml()?.text?.takeIf { it.isNotEmpty() }
}

/**
 * Replaces the pasteboard with one item holding [text], its [markup], and [copyId].
 * False when the pasteboard refused it.
 */
internal expect fun NativeClipboard.writeStyled(text: String, markup: String, copyId: Long? = null): Boolean

internal expect val NativeClipboard.itemCount: Int

/** The first item's plain text, or null when it has none or only an empty string. */
internal expect fun NativeClipboard.firstText(): String?

/** Each item's plain text, leaving out the items without any. */
internal expect fun NativeClipboard.itemTexts(): List<String>

/** The first item's text of [type], or null when it offers none or only an empty string. */
internal expect fun NativeClipboard.textOfType(type: String): String?

private fun NativeClipboard.itemTextsByLine(): String? =
	itemTexts().takeIf { it.isNotEmpty() }?.joinToString("\n")
