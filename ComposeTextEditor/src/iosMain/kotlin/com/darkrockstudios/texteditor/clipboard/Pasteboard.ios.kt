package com.darkrockstudios.texteditor.clipboard

import androidx.compose.ui.platform.NativeClipboard
import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.UIKit.UIPasteboard

internal actual val systemPasteboard: NativeClipboard get() = UIPasteboard.generalPasteboard

internal actual fun NativeClipboard.writeStyled(text: String, markup: String, copyId: Long?): Boolean {
	val item = buildMap<Any?, Any?> {
		put(TEXT_TYPE, text)
		markup.toUtf8Data()?.let { put(HTML_TYPE, it) }
		copyId?.toString()?.toUtf8Data()?.let { put(COPY_ID_TYPE, it) }
	}
	setItems(listOf(item))
	return true
}

internal actual val NativeClipboard.itemCount: Int get() = numberOfItems.toInt()

internal actual fun NativeClipboard.firstText(): String? = string?.takeIf { it.isNotEmpty() }

internal actual fun NativeClipboard.itemTexts(): List<String> =
	strings.orEmpty().mapNotNull { (it as? String)?.takeIf(String::isNotEmpty) }

@OptIn(BetaInteropApi::class)
internal actual fun NativeClipboard.textOfType(type: String): String? {
	val data = dataForPasteboardType(type) ?: return null
	return NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()?.takeIf { it.isNotEmpty() }
}

@Suppress("CAST_NEVER_SUCCEEDS")
private fun String.toUtf8Data() = (this as NSString).dataUsingEncoding(NSUTF8StringEncoding)
