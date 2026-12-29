package com.darkrockstudios.texteditor.clipboard

import androidx.compose.ui.platform.NativeClipboard
import platform.AppKit.NSPasteboard
import platform.AppKit.NSPasteboardItem

internal actual val systemPasteboard: NativeClipboard get() = NSPasteboard.generalPasteboard

internal actual fun NativeClipboard.writeStyled(text: String, markup: String, copyId: Long?): Boolean {
	val item = NSPasteboardItem().apply {
		setString(text, forType = TEXT_TYPE)
		setString(markup, forType = HTML_TYPE)
		copyId?.let { setString(it.toString(), forType = COPY_ID_TYPE) }
	}
	clearContents()
	return writeObjects(listOf(item))
}

internal actual val NativeClipboard.itemCount: Int get() = pasteboardItems?.size ?: 0

internal actual fun NativeClipboard.firstText(): String? = textOfType(TEXT_TYPE)

internal actual fun NativeClipboard.itemTexts(): List<String> =
	pasteboardItems.orEmpty().mapNotNull { item ->
		(item as? NSPasteboardItem)?.stringForType(TEXT_TYPE)?.takeIf { it.isNotEmpty() }
	}

internal actual fun NativeClipboard.textOfType(type: String): String? =
	stringForType(type)?.takeIf { it.isNotEmpty() }
