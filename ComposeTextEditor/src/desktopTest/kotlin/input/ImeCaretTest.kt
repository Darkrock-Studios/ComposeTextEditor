@file:OptIn(ExperimentalTestApi::class)

package input

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.ImeOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrockstudios.texteditor.CharLineOffset
import com.darkrockstudios.texteditor.state.CaretAffinity
import com.darkrockstudios.texteditor.TextEditorRange
import com.darkrockstudios.texteditor.input.SkikoTextEditorInputMethodRequest
import com.darkrockstudios.texteditor.input.caretRectChanges
import com.darkrockstudios.texteditor.input.imeCaretInRoot
import com.darkrockstudios.texteditor.input.measureCursorMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import utils.editorUiTest

/**
 * The caret geometry Android's cursor anchor info reports: an IME asks for it as soon
 * as the caret moves, before the next frame draws the caret, and places
 * its windows in the view's coordinates, not the canvas's.
 */
class ImeCaretTest {

	@Test
	fun `the caret is measured at a caret move, before the next draw`() = editorUiTest(
		initialText = AnnotatedString("hello world"),
	) {
		test.runOnIdle { state.cursor.updatePosition(CharLineOffset(0, 0)) }
		waitForIdle()
		val atStart = assertNotNull(test.runOnIdle { state.measureCursorMetrics() })

		val (beforeDraw, drawn) = test.runOnIdle {
			state.cursor.updatePosition(CharLineOffset(0, 11))
			state.measureCursorMetrics() to state.lastCursorMetrics
		}
		waitForIdle()

		assertNotNull(beforeDraw)
		assertTrue(beforeDraw.position.x > atStart.position.x)
		assertNotEquals(drawn, beforeDraw, "the last drawn caret is still at the start")
		assertEquals(state.lastCursorMetrics, beforeDraw)
	}

	@Test
	fun `the caret is placed in the root with the content padding`() = editorUiTest(
		initialText = AnnotatedString("hello world"),
		contentPadding = PaddingValues(start = 24.dp, top = 16.dp),
	) {
		test.runOnIdle { state.cursor.updatePosition(CharLineOffset(0, 0)) }
		waitForIdle()

		val caret = assertNotNull(test.runOnIdle { state.imeCaretInRoot() })
		val metrics = assertNotNull(test.runOnIdle { state.measureCursorMetrics() })

		assertEquals(24f + metrics.position.x, caret.x)
		assertEquals(16f, caret.top)
		assertEquals(16f + metrics.lineBottom - metrics.lineTop, caret.bottom)
		assertTrue(caret.baseline in caret.top..caret.bottom)
		assertTrue(caret.topVisible && caret.bottomVisible)
	}

	@Test
	fun `a scroll moves the caret and one scrolled away is hidden`() = editorUiTest(
		initialText = AnnotatedString((1..60).joinToString("\n") { "line $it" }),
	) {
		test.runOnIdle { state.cursor.updatePosition(CharLineOffset(0, 0)) }
		waitForIdle()
		val top = assertNotNull(test.runOnIdle { state.imeCaretInRoot() })

		test.runOnIdle { state.scrollState.scrollTo(5) }
		waitForIdle()
		val nudged = assertNotNull(test.runOnIdle { state.imeCaretInRoot() })
		assertEquals(top.top - 5f, nudged.top)
		assertFalse(nudged.topVisible, "the row's top is above the viewport")
		assertTrue(nudged.bottomVisible)

		test.runOnIdle { state.scrollState.scrollTo(state.scrollState.maxValue) }
		waitForIdle()
		val away = assertNotNull(test.runOnIdle { state.imeCaretInRoot() })
		assertFalse(away.topVisible || away.bottomVisible)
	}

	@Test
	fun `a scroll and a reflow each report the caret's new rectangle`() = editorUiTest(
		initialText = AnnotatedString((1..60).joinToString("\n") { "line $it" }),
	) {
		test.runOnIdle { state.cursor.updatePosition(CharLineOffset(3, 0)) }
		waitForIdle()
		val rects = mutableListOf<Rect?>()
		val request = SkikoTextEditorInputMethodRequest(state, ImeOptions.Default)
		val watching = CoroutineScope(Dispatchers.Unconfined).launch { state.caretRectChanges(request).collect { rects += it } }
		val top = assertNotNull(rects.single()).top

		test.runOnIdle { state.scrollState.scrollTo(5) }
		waitForIdle()
		assertEquals(top - 5f, rects.last()?.top)

		test.runOnIdle {
			state.addStyleSpan(TextEditorRange(CharLineOffset(1, 0), CharLineOffset(1, 4)), SpanStyle(fontSize = 60.sp))
		}
		waitForIdle()
		watching.cancel()
		assertEquals(CharLineOffset(3, 0), state.cursorPosition)
		assertTrue(assertNotNull(rects.last()).top > top, "the taller line above pushed the caret down: $rects")
	}

	@Test
	fun `a caret that changes rows or sides at one offset reports its new rectangle`() = editorUiTest(
		initialText = AnnotatedString("word ".repeat(40) + "\nabc \u05D0\u05D1\u05D2"),
	) {
		val wrap = CharLineOffset(0, state.lineOffsets[1].wrapStartsAtIndex)
		val turn = CharLineOffset(1, 4)
		test.runOnIdle { state.cursor.updatePosition(wrap, CaretAffinity.Downstream) }
		waitForIdle()
		val rects = mutableListOf<Rect?>()
		val request = SkikoTextEditorInputMethodRequest(state, ImeOptions.Default)
		val watching = CoroutineScope(Dispatchers.Unconfined).launch { state.caretRectChanges(request).collect { rects += it } }
		val nextRow = assertNotNull(rects.single())

		test.runOnIdle { state.cursor.updatePosition(wrap, CaretAffinity.Upstream) }
		waitForIdle()
		assertTrue(assertNotNull(rects.last()).top < nextRow.top, "the caret went up to the row's end: $rects")

		test.runOnIdle { state.cursor.updatePosition(turn, CaretAffinity.Downstream, runSide = CaretAffinity.Upstream) }
		waitForIdle()
		val leftToRight = assertNotNull(rects.last())
		test.runOnIdle { state.cursor.updatePosition(turn, CaretAffinity.Downstream, runSide = CaretAffinity.Downstream) }
		waitForIdle()
		watching.cancel()
		assertTrue(assertNotNull(rects.last()).left > leftToRight.left, "the caret went to the Hebrew's right edge: $rects")
	}

	@Test
	fun `a caret under the soft keyboard is hidden`() = editorUiTest(
		initialText = AnnotatedString((1..60).joinToString("\n") { "line $it" }),
	) {
		test.runOnIdle { state.cursor.updatePosition(CharLineOffset(3, 0)) }
		waitForIdle()
		assertTrue(assertNotNull(test.runOnIdle { state.imeCaretInRoot() }).bottomVisible)

		val covered = test.runOnIdle {
			state.scrollManager.obscuredBottomPx = state.viewportSize.height.toInt() - 10
			state.imeCaretInRoot()
		}

		assertNotNull(covered)
		assertFalse(covered.topVisible || covered.bottomVisible)
	}

	/** A scrolling parent view clips the root itself, which Compose's bounds do not know. */
	@Test
	fun `a caret outside the part of the root the views around it show is hidden`() = editorUiTest(
		initialText = AnnotatedString("line 1\nline 2"),
	) {
		test.runOnIdle { state.cursor.updatePosition(CharLineOffset(1, 0)) }
		waitForIdle()
		val caret = assertNotNull(test.runOnIdle { state.imeCaretInRoot() })
		assertTrue(caret.topVisible && caret.bottomVisible)

		fun visibleIn(rect: Rect) = assertNotNull(test.runOnIdle { state.imeCaretInRoot(rect) })

		val all = visibleIn(Rect(0f, 0f, 400f, 300f))
		assertTrue(all.topVisible && all.bottomVisible)
		val scrolledOff = visibleIn(Rect(0f, 0f, 400f, caret.top - 1f))
		assertFalse(scrolledOff.topVisible || scrolledOff.bottomVisible)
		val half = visibleIn(Rect(0f, (caret.top + caret.bottom) / 2, 400f, 300f))
		assertFalse(half.topVisible)
		assertTrue(half.bottomVisible)
		val none = visibleIn(Rect.Zero)
		assertFalse(none.topVisible || none.bottomVisible)
		assertEquals(caret.copy(topVisible = false, bottomVisible = false), none, "only the flags change")
	}
}
