package com.darkrockstudios.texteditor.input

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.text.TextRange
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.pointed
import kotlinx.cinterop.useContents
import platform.AppKit.NSEvent
import platform.AppKit.NSEventModifierFlagCommand
import platform.AppKit.NSEventModifierFlagControl
import platform.AppKit.NSTextInputClientProtocol
import platform.AppKit.NSView
import platform.AppKit.NSWindow
import platform.Foundation.NSAttributedString
import platform.Foundation.NSMakeRange
import platform.Foundation.NSMakeRect
import platform.Foundation.NSNotFound
import platform.Foundation.NSPoint
import platform.Foundation.NSRange
import platform.Foundation.NSRangePointer
import platform.Foundation.NSRect
import platform.Foundation.create
import platform.darwin.NSUInteger
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * The editor as AppKit's input methods see it: an invisible view, first responder in place
 * of Compose's while the editor takes input, whose edits go through [request].
 *
 * Keys keep reaching Compose's view, so key bindings and the host's key handlers see a
 * character before it is typed, as on Compose desktop; the ones nothing claims come back
 * through [type]. An input method that is composing, or showing its accent popup, sees the
 * keys it steers by first.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, ExperimentalComposeUiApi::class)
internal class TextInputView(
	private val request: PlatformTextInputMethodRequest,
) : NSView(NSMakeRect(0.0, 0.0, 0.0, 0.0)), NSTextInputClientProtocol {
	/** The view this one stands in for, which handles the keys no input method takes. */
	private val host: NSView? get() = superview

	/** The event [keyDown] has shown the input method, while [host] handles it. */
	private var declined: NSEvent? = null

	/** Whether the input method answered the event being interpreted with a key binding's command. */
	private var gotCommand = false

	/** Whether the input method holds a composition of its own. */
	private var composing = false

	/** Becomes [window]'s first responder, unless another text view is. */
	fun attachTo(window: NSWindow?) {
		if (window == null || window.firstResponder == this) return
		val responder = window.firstResponder
		val next = when (responder) {
			is TextInputView -> responder.host
			is NSTextInputClientProtocol -> null
			is NSView -> responder
			else -> window.contentView
		} ?: return
		if (superview != next) {
			leaveWindow()
			next.addSubview(this)
		}
		window.makeFirstResponder(this)
	}

	fun detach() {
		endComposition()
		leaveWindow()
	}

	/** Gives [host] its place back: removed as first responder, the view would leave the window without one. */
	private fun leaveWindow() {
		val window = window
		if (window?.firstResponder == this) window.makeFirstResponder(host)
		removeFromSuperview()
	}

	/** The editor's composition changed: one it ended itself, the input method must let go of. */
	fun compositionChanged(composition: TextRange?) {
		if (composition == null) endComposition()
	}

	private fun endComposition() {
		if (!composing) return
		composing = false
		inputContext?.discardMarkedText()
	}

	/** Types a key nothing else claimed. False when the input method has no use for it. */
	fun type(event: KeyEvent): Boolean {
		if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed) return false
		val native = event.appKitEvent ?: return false
		if (native == declined) return false
		attachTo(native.window)
		return interpret(native)
	}

	private fun interpret(event: NSEvent): Boolean {
		gotCommand = false
		return inputContext?.handleEvent(event) == true && !gotCommand
	}

	override fun acceptsFirstResponder(): Boolean = true

	/** The mouse belongs to Compose's view. */
	override fun hitTest(point: CValue<NSPoint>): NSView? = null

	/** A click makes Compose's view first responder; this takes its place again after it. */
	override fun resignFirstResponder(): Boolean {
		dispatch_async(dispatch_get_main_queue()) {
			val window = window
			if (host != null && window?.firstResponder == host) window?.makeFirstResponder(this)
		}
		return super.resignFirstResponder()
	}

	override fun keyDown(event: NSEvent) {
		val isChord = event.modifierFlags and (NSEventModifierFlagCommand or NSEventModifierFlagControl) != 0UL
		if (hasMarkedText() || !(isChord || event.typesText())) {
			if (interpret(event)) return
			declined = event
		}
		host?.keyDown(event)
		declined = null
	}

	override fun keyUp(event: NSEvent) {
		host?.keyUp(event)
	}

	override fun insertText(string: Any, replacementRange: CValue<NSRange>) {
		composing = false
		val text = plainText(string)
		request.editText {
			replacementRange.toTextRange()?.let { setComposingRegion(it.start, it.end) }
			commitText(text, 1)
		}
	}

	override fun setMarkedText(string: Any, selectedRange: CValue<NSRange>, replacementRange: CValue<NSRange>) {
		val text = plainText(string)
		val replaced = replacementRange.toTextRange()
		composing = text.isNotEmpty()
		// Setting nothing over no composition would delete the selection.
		if (text.isEmpty() && replaced == null && !hasMarkedText()) return
		request.editText {
			replaced?.let { setComposingRegion(it.start, it.end) }
			setComposingText(text, 1)
		}
		// Null when the editor's input filter refused it.
		val marked = request.state.composition ?: return endComposition()
		val offset = selectedRange.toTextRange()?.start ?: return
		val caret = (marked.min + offset).coerceAtMost(marked.max)
		if (caret != marked.max) request.editText { setSelection(caret, caret) }
	}

	override fun unmarkText() {
		composing = false
		request.editText { finishComposingText() }
	}

	/** A key the input method leaves to the application: [keyDown] and [type] hand it on. */
	override fun doCommandBySelector(selector: COpaquePointer?) {
		gotCommand = true
	}

	override fun hasMarkedText(): Boolean = request.state.composition != null

	override fun markedRange(): CValue<NSRange> = request.state.composition.toNSRange()

	override fun selectedRange(): CValue<NSRange> = request.state.selection.toNSRange()

	override fun attributedSubstringForProposedRange(
		range: CValue<NSRange>,
		actualRange: NSRangePointer?,
	): NSAttributedString? {
		val proposed = range.toTextRange() ?: return null
		val length = request.state.length
		if (proposed.start >= length) return null
		val end = proposed.end.coerceAtMost(length)
		actualRange?.pointed?.let {
			it.location = proposed.start.toULong()
			it.length = (end - proposed.start).toULong()
		}
		return NSAttributedString.create(string = request.state.subSequence(proposed.start, end).toString())
	}

	override fun validAttributesForMarkedText(): List<*> = emptyList<Any?>()

	/** The caret, on screen: where a candidate window or accent popup opens. */
	override fun firstRectForCharacterRange(range: CValue<NSRange>, actualRange: NSRangePointer?): CValue<NSRect> {
		val caret = request.focusedRectInRoot()
		val window = window
		val host = host
		if (caret == null || window == null || host == null) return NSMakeRect(0.0, 0.0, 0.0, 0.0)
		val scale = window.backingScaleFactor
		val top = caret.top / scale
		val bottom = caret.bottom / scale
		val y = if (host.isFlipped()) top else host.bounds.useContents { size.height } - bottom
		val inHost = NSMakeRect(caret.left / scale, y, caret.width / scale, bottom - top)
		return window.convertRectToScreen(host.convertRect(inHost, toView = null))
	}

	override fun characterIndexForPoint(point: CValue<NSPoint>): NSUInteger = NSNotFound.toULong()
}

/** Whether the key types a character or is a dead key, which has none until the next key. */
private fun NSEvent.typesText(): Boolean {
	val code = characters?.firstOrNull()?.code ?: return true
	return code >= ' '.code && code != 0x7F && code !in APPKIT_FUNCTION_KEYS
}

private fun plainText(string: Any): String = (string as? NSAttributedString)?.string ?: string.toString()

@OptIn(ExperimentalForeignApi::class)
private fun CValue<NSRange>.toTextRange(): TextRange? = useContents {
	if (location == NSNotFound.toULong()) null else TextRange(location.toInt(), (location + length).toInt())
}

@OptIn(ExperimentalForeignApi::class)
private fun TextRange?.toNSRange(): CValue<NSRange> =
	if (this == null) NSMakeRange(NSNotFound.toULong(), 0u) else NSMakeRange(min.toULong(), length.toULong())
