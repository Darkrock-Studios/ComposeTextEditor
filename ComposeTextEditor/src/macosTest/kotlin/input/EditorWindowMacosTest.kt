package com.darkrockstudios.texteditor.input

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import com.darkrockstudios.texteditor.BasicTextEditor
import com.darkrockstudios.texteditor.CharLineOffset
import com.darkrockstudios.texteditor.contextmenu.TextEditorContextMenuState
import com.darkrockstudios.texteditor.state.TextEditorState
import com.darkrockstudios.texteditor.state.rememberTextEditorState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.useContents
import platform.AppKit.NSApplication
import platform.AppKit.NSApplicationActivationPolicy
import platform.AppKit.NSEvent
import platform.AppKit.NSEventMaskAny
import platform.AppKit.NSEventModifierFlagCommand
import platform.AppKit.NSEventModifierFlagControl
import platform.AppKit.NSEventModifierFlagOption
import platform.AppKit.NSEventModifierFlagShift
import platform.AppKit.NSEventTypeKeyDown
import platform.AppKit.NSEventTypeKeyUp
import platform.AppKit.NSEventTypeLeftMouseDown
import platform.AppKit.NSEventTypeLeftMouseUp
import platform.AppKit.NSTextInputContext
import platform.AppKit.NSTextView
import platform.AppKit.NSWindow
import platform.AppKit.nextEventMatchingMask
import platform.AppKit.postEvent
import platform.AppKit.sendEvent
import platform.CoreFoundation.CFRelease
import platform.CoreGraphics.CGEventCreateKeyboardEvent
import platform.CoreGraphics.CGEventSetFlags
import platform.Foundation.NSDate
import platform.Foundation.NSDefaultRunLoopMode
import platform.Foundation.NSMakePoint
import platform.Foundation.NSMakeRange
import platform.Foundation.NSMakeRect
import platform.Foundation.NSNotFound
import platform.Foundation.NSRange
import platform.Foundation.dateWithTimeIntervalSinceNow
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The editor in a real Compose window, driven by AppKit events through the application's
 * own queue: the key, mouse and input method paths no Compose test harness reaches.
 */
@OptIn(ExperimentalForeignApi::class)
class EditorWindowMacosTest {
	private val app = NSApplication.sharedApplication
	private lateinit var window: NSWindow
	private lateinit var state: TextEditorState
	private val shown = mutableStateOf(true)
	private val menu = TextEditorContextMenuState()

	private val inputView: TextInputView get() = window.firstResponder as? TextInputView ?: fail("no input view; $focus")
	/** Where AppKit sends input, for a failure's message: a CI session may never activate the application. */
	private val focus: String
		get() = "active=${app.active} key=${window.keyWindow} responder=${window.firstResponder} " +
			"context=${NSTextInputContext.currentInputContext?.client} " +
			"source=${NSTextInputContext.currentInputContext?.selectedKeyboardInputSource}"
	private val text: String get() = state.getAllPlainText()

	private fun open(initial: String = "") {
		app.setActivationPolicy(NSApplicationActivationPolicy.NSApplicationActivationPolicyRegular)
		app.finishLaunching()
		Window(size = DpSize(400.dp, 300.dp)) {
			this@EditorWindowMacosTest.window = this.window
			state = rememberTextEditorState(AnnotatedString(initial))
			MaterialTheme {
				if (shown.value) {
					BasicTextEditor(state, Modifier.fillMaxSize(), autoFocus = true, contextMenuState = menu)
				}
			}
		}
		pumpUntil("the editor takes input") { state.hasInputSession && state.viewportSize.width > 1f }
		// Dead keys belong to the active application.
		app.activateIgnoringOtherApps(true)
		window.makeKeyAndOrderFront(null)
		repeat(20) { if (!app.active || !window.keyWindow) pump() }
	}

	@AfterTest
	fun closeEditor() {
		if (!::window.isInitialized) return
		// Closing a Compose window here disposes nothing.
		shown.value = false
		pump()
		window.orderOut(null)
	}

	private fun pump() {
		while (true) {
			val event = app.nextEventMatchingMask(
				NSEventMaskAny,
				untilDate = NSDate.dateWithTimeIntervalSinceNow(0.05),
				inMode = NSDefaultRunLoopMode,
				dequeue = true,
			) ?: return
			app.sendEvent(event)
		}
	}

	private fun pumpUntil(what: String, condition: () -> Boolean) {
		repeat(200) {
			if (condition()) return
			pump()
		}
		assertTrue(condition(), "timed out waiting until $what")
	}

	private fun key(code: Int, characters: String, plain: String = characters, flags: ULong = 0u) {
		for (type in listOf(NSEventTypeKeyDown, NSEventTypeKeyUp)) {
			val event = NSEvent.keyEventWithType(
				type, NSMakePoint(0.0, 0.0), flags, 0.0, window.windowNumber, null, characters, plain, false, code.toUShort(),
			)
			app.postEvent(event!!, atStart = false)
		}
		pump()
	}

	private fun click(at: CharLineOffset, flags: ULong = 0u) {
		val density = window.backingScaleFactor
		val caret = state.getPositionForOffset(at)
		val view = window.contentView!!
		val height = view.frame.useContents { size.height }
		val point = NSMakePoint(caret.position.x / density + 1, height - caret.position.y / density - 8)
		for (type in listOf(NSEventTypeLeftMouseDown, NSEventTypeLeftMouseUp)) {
			val event = NSEvent.mouseEventWithType(type, point, flags, 0.0, window.windowNumber, null, 0, 1, 1f)!!
			// Not through the window, which keeps an inactive application's clicks from its views.
			if (type == NSEventTypeLeftMouseDown) {
				window.makeFirstResponder(view)
				view.mouseDown(event)
			} else {
				view.mouseUp(event)
			}
		}
		pump()
	}

	private val unset = NSMakeRange(NSNotFound.toULong(), 0u)

	@Test
	fun typedKeysReachTheEditorThroughTheInputMethod() {
		open()
		key(4, "h")
		key(34, "i")

		assertEquals("hi", text)
		assertTrue(window.firstResponder is TextInputView)
	}

	/** A key as the window server sends it, whose characters the keyboard layout fills in. */
	private fun systemKey(code: Int, flags: ULong = 0u) {
		for (down in listOf(true, false)) app.postEvent(systemEvent(code, down, flags), atStart = false)
		pump()
	}

	private fun systemEvent(code: Int, down: Boolean, flags: ULong): NSEvent {
		val event = CGEventCreateKeyboardEvent(null, code.toUShort(), down)
		CGEventSetFlags(event, flags)
		return NSEvent.eventWithCGEvent(event)!!.also { CFRelease(event) }
	}

	/**
	 * What Option+e, e types here and in AppKit's own text view, by each way of building the
	 * two events: tells a fault of the editor's from one of the test's events.
	 */
	private fun deadKeyReport(): String {
		val dead = listOf<Pair<String, () -> Unit>>(
			"system" to { systemKey(14, NSEventModifierFlagOption) },
			"built" to { key(14, "", "e", NSEventModifierFlagOption) },
		)
		val letter = listOf<Pair<String, () -> Unit>>("system" to { systemKey(14) }, "built" to { key(14, "e") })
		val presses = dead.flatMap { (deadName, pressDead) ->
			letter.map { (letterName, pressLetter) -> "$deadName+$letterName" to { pressDead(); pressLetter() } }
		}
		val here = presses.joinToString { (name, press) ->
			val before = text
			press()
			"$name: '$before' to '$text'"
		}
		val appKit = NSTextView(NSMakeRect(0.0, 0.0, 200.0, 100.0))
		window.contentView!!.addSubview(appKit)
		window.makeFirstResponder(appKit)
		val there = presses.joinToString { (name, press) ->
			appKit.string = ""
			press()
			"$name: '${appKit.string}'"
		}
		appKit.removeFromSuperview()
		return "editor: $here; NSTextView: $there"
	}

	private fun assertAccentComposes(before: String) {
		systemKey(14, NSEventModifierFlagOption)
		if (state.composingRange == null) fail("no accent is composing: '$text'; $focus; ${deadKeyReport()}")
		systemKey(14)

		if (text != "${before}é") fail("typed '$text'; $focus; ${deadKeyReport()}")
		assertEquals(null, state.composingRange)
	}

	@Test
	fun theInputMethodIsReadyBeforeTheFirstKey() {
		open()

		assertTrue(window.firstResponder is TextInputView, focus)
	}

	@Test
	fun anOptionDeadKeyComposesWithTheNextLetter() {
		open()
		assertAccentComposes("")
	}

	@Test
	fun aDeadKeyAfterALetterComposesWithTheNextLetter() {
		open()
		key(7, "x")
		assertAccentComposes("x")
	}

	@Test
	fun arrowsReturnAndBackspaceStayTheEditors() {
		open("one two")
		key(119, "\uF72B")
		key(123, "\uF702", flags = NSEventModifierFlagOption)
		assertEquals(CharLineOffset(0, 4), state.cursorPosition)
		key(51, "\u007F")
		key(36, "\r")

		assertEquals("one\ntwo", text)
	}

	@Test
	fun commandChordsAreShortcuts() {
		open("one two")
		key(0, "a", flags = NSEventModifierFlagCommand)

		assertEquals("one two", state.selector.getSelectedText().text)
		assertEquals("one two", text)
	}

	@Test
	fun aShiftClickExtendsTheSelection() {
		open("one two three")
		click(CharLineOffset(0, 0))
		click(CharLineOffset(0, 7), NSEventModifierFlagShift)

		assertEquals("one two", state.selector.getSelectedText().text)
	}

	@Test
	fun aControlClickOpensTheContextMenu() {
		open("one two three")
		click(CharLineOffset(0, 5), NSEventModifierFlagControl)

		assertTrue(menu.isVisible)
	}

	@Test
	fun typingStaysWithTheInputMethodAfterAClick() {
		open("ab")
		key(8, "c")
		click(CharLineOffset(0, 0))

		assertTrue(window.firstResponder is TextInputView)
	}

	@Test
	fun markedTextIsReplacedAsTheInputMethodConverts() {
		open("x")
		key(119, "\uF72B")
		key(49, " ")
		inputView.setMarkedText("に", NSMakeRange(1u, 0u), unset)
		inputView.setMarkedText("にほん", NSMakeRange(3u, 0u), unset)

		assertEquals("x にほん", text)
		inputView.markedRange().useContents { assertEquals(2uL to 3uL, location to length) }

		inputView.insertText("日本", unset)
		assertEquals("x 日本", text)
		assertEquals(false, inputView.hasMarkedText())
	}

	@Test
	fun theCaretFollowsTheInputMethodIntoItsMarkedText() {
		open()
		key(7, "x")
		inputView.setMarkedText("にほん", NSMakeRange(1u, 0u), unset)

		assertEquals(CharLineOffset(0, 2), state.cursorPosition)
		inputView.markedRange().useContents { assertEquals(1uL to 3uL, location to length) }

		inputView.setMarkedText("にっほん", NSMakeRange(2u, 0u), unset)
		assertEquals("xにっほん", text)
	}

	@Test
	fun theClauseBeingConvertedIsSelectedUntilItIsUnmarked() {
		open()
		key(7, "x")
		inputView.setMarkedText("日本語", NSMakeRange(1u, 2u), unset)
		inputView.selectedRange().useContents { assertEquals(2uL to 2uL, location to length) }

		inputView.unmarkText()
		key(7, "x")
		assertEquals("x日本語x", text)
	}

	@Test
	fun anEmptyReplacementRangeInsertsWhereItIs() {
		open()
		key(7, "x")
		inputView.insertText("a", NSMakeRange(0u, 0u))

		assertEquals("ax", text)
	}

	@Test
	fun aRangesRectangleIsOnItsOwnRow() {
		open("one\ntwo")
		key(4, "h")
		memScoped {
			val covered = alloc<NSRange>()
			val first = inputView.firstRectForCharacterRange(NSMakeRange(0u, 2u), covered.ptr)
			assertEquals(0uL to 2uL, covered.location to covered.length)
			val second = inputView.firstRectForCharacterRange(NSMakeRange(5u, 1u), null)
			assertTrue(first.useContents { origin.y } > second.useContents { origin.y })
			assertTrue(first.useContents { size.width } > 0.0)

			inputView.firstRectForCharacterRange(NSMakeRange(1u, 6u), covered.ptr)
			assertEquals(1uL to 0uL, covered.location to covered.length)
		}
	}

	/** What the press-and-hold popup sends for the accent picked. */
	@Test
	fun anAccentPickedReplacesTheLetterHeld() {
		open()
		key(5, "g")
		key(14, "e")
		inputView.insertText("é", NSMakeRange(1u, 1u))

		assertEquals("gé", text)
		inputView.selectedRange().useContents { assertEquals(2uL to 0uL, location to length) }
	}

	@Test
	fun theCaretsPlaceOnScreenIsInsideTheWindow() {
		open("one\ntwo")
		key(4, "h")
		val caret = inputView.firstRectForCharacterRange(NSMakeRange(0u, 0u), null).useContents { origin.y + size.height }
		window.frame.useContents {
			assertTrue(caret > origin.y + size.height / 2 && caret < origin.y + size.height, "$caret is in the top half")
		}
	}
}
