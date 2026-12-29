package com.darkrockstudios.texteditor.input

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextEditingScope
import com.darkrockstudios.texteditor.state.TextEditorState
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
	private val state: TextEditorState,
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

	/** Attaches to [window] if no window has this view yet and no other editor is taking input there. */
	fun attachIfWaiting(window: NSWindow?) {
		if (superview == null && window?.firstResponder !is TextInputView) attachTo(window)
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
			replacementRange.toTextRange()?.let { replaceNext(it) }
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
			replaced?.let { replaceNext(it) }
			setComposingText(text, 1)
		}
		// Null when the editor's input filter refused it.
		val marked = request.state.composition ?: return endComposition()
		val selected = selectedRange.toTextRange() ?: return
		val start = (marked.min + selected.min).coerceAtMost(marked.max)
		val end = (marked.min + selected.max).coerceAtMost(marked.max)
		if (start != marked.max) request.editText { setSelection(start, end) }
	}

	override fun unmarkText() {
		composing = false
		val marked = request.state.composition
		request.editText {
			finishComposingText()
			// The clause being converted was selected; the next key must not type over it.
			if (marked != null && !request.state.selection.collapsed) setSelection(marked.max, marked.max)
		}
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
		actualRange?.pointed?.set(proposed.start, end)
		return NSAttributedString.create(string = request.state.subSequence(proposed.start, end).toString())
	}

	override fun validAttributesForMarkedText(): List<*> = emptyList<Any?>()

	/** Where [range] starts, on screen: a candidate window or accent popup opens there. */
	override fun firstRectForCharacterRange(range: CValue<NSRange>, actualRange: NSRangePointer?): CValue<NSRect> {
		val rect = rectInRoot(range.toTextRange(), actualRange)
		val window = window
		val host = host
		if (rect == null || window == null || host == null) return NSMakeRect(0.0, 0.0, 0.0, 0.0)
		val scale = window.backingScaleFactor
		val top = rect.top / scale
		val bottom = rect.bottom / scale
		val y = if (host.isFlipped()) top else host.bounds.useContents { size.height } - bottom
		val inHost = NSMakeRect(rect.left / scale, y, rect.width / scale, bottom - top)
		return window.convertRectToScreen(host.convertRect(inHost, toView = null))
	}

	/**
	 * [range] in root coordinates, or only its start where it runs on to another row, with
	 * what the rectangle covers in [covered].
	 */
	private fun rectInRoot(range: TextRange?, covered: NSRangePointer?): Rect? {
		val caret = request.state.selection
		if (range == null || range.collapsed && caret.collapsed && range.start == caret.start) {
			covered?.pointed?.set(caret.end, caret.end)
			return request.focusedRectInRoot()
		}
		val canvas = state.canvasBoundsInRoot() ?: return null
		val length = request.state.length
		val from = range.min.coerceAtMost(length)
		val to = range.max.coerceAtMost(length)
		val start = state.getPositionForOffset(state.getOffsetAtCharacter(from))
		val end = state.getPositionForOffset(state.getOffsetAtCharacter(to))
		val oneRow = start.lineTop == end.lineTop
		covered?.pointed?.set(from, if (oneRow) to else from)
		val endX = if (oneRow) end.position.x else start.position.x
		return Rect(
			left = canvas.left + minOf(start.position.x, endX),
			top = canvas.top + start.lineTop,
			right = canvas.left + maxOf(start.position.x, endX),
			bottom = canvas.top + start.lineBottom,
		)
	}

	override fun characterIndexForPoint(point: CValue<NSPoint>): NSUInteger = NSNotFound.toULong()
}

/** Whether the key types a character or is a dead key, which has none until the next key. */
private fun NSEvent.typesText(): Boolean {
	val code = characters?.firstOrNull()?.code ?: return true
	return code >= ' '.code && code != 0x7F && code !in APPKIT_FUNCTION_KEYS
}

/** Has the next text replace [range], or go in at it when it is empty. */
@OptIn(ExperimentalComposeUiApi::class)
private fun TextEditingScope.replaceNext(range: TextRange) {
	if (range.collapsed) {
		finishComposingText()
		setSelection(range.start, range.start)
	} else {
		setComposingRegion(range.start, range.end)
	}
}

@OptIn(ExperimentalForeignApi::class)
private fun NSRange.set(start: Int, end: Int) {
	location = start.toULong()
	length = (end - start).toULong()
}

private fun plainText(string: Any): String = (string as? NSAttributedString)?.string ?: string.toString()

@OptIn(ExperimentalForeignApi::class)
private fun CValue<NSRange>.toTextRange(): TextRange? = useContents {
	if (location == NSNotFound.toULong()) null else TextRange(location.toInt(), (location + length).toInt())
}

@OptIn(ExperimentalForeignApi::class)
private fun TextRange?.toNSRange(): CValue<NSRange> =
	if (this == null) NSMakeRange(NSNotFound.toULong(), 0u) else NSMakeRange(min.toULong(), length.toULong())
