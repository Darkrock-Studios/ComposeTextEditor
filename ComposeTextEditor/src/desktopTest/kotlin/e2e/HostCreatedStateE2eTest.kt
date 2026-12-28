@file:OptIn(ExperimentalTestApi::class)

package e2e

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrockstudios.texteditor.BasicTextEditor
import com.darkrockstudios.texteditor.CharLineOffset
import com.darkrockstudios.texteditor.RichTextView
import com.darkrockstudios.texteditor.TextEditorRange
import com.darkrockstudios.texteditor.TextEditorStyle
import com.darkrockstudios.texteditor.bandBottom
import com.darkrockstudios.texteditor.state.TextEditorState
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import utils.typeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A host (a view model) creates and loads a state outside composition,
 * and the editor that shows it lends it the scope and measurer it needs.
 */
class HostCreatedStateE2eTest {
	private val doc = (0 until 80).joinToString("\n") { "Line $it" }

	@Test
	fun `read-only layout at the editor width drops the old scroll range without reshaping`() =
		runSkikoComposeUiTest(density = Density(1f)) {
			val state = TextEditorState(AnnotatedString("paragraph\n".repeat(80)))
			val style = TextEditorStyle()
			setContent { BasicTextEditor(state, modifier = Modifier.size(240.dp, 100.dp), style = style) }
			runOnIdle {
				state.scrollState.scrollTo(400)
				assertTrue(state.scrollState.value > 0)
				val first = state.lineOffsets.first().textLayoutResult
				state.layoutForReadOnly(style, Density(1f), state.viewportSize.width)
				assertEquals(0, state.scrollState.maxValue)
				assertEquals(0, state.scrollState.value)
				assertTrue(first === state.lineOffsets.first().textLayoutResult)
			}
		}

	@Test
	fun `read-only layout finishes a pending reshape at the same width synchronously`() =
		runSkikoComposeUiTest(density = Density(1f)) {
			val text = AnnotatedString(List(400) { "wrapping paragraph number $it ".repeat(3) }.joinToString("\n"))
			val state = TextEditorState(text)
			val reference = TextEditorState(text)
			val style = TextEditorStyle()
			lateinit var measurer: androidx.compose.ui.text.TextMeasurer
			setContent { measurer = rememberTextMeasurer() }
			runOnIdle {
				state.layoutForReadOnly(style, Density(1f), 600f, measurer)
				state.onViewportSizeChange(Size(180f, 100f))
				reference.layoutForReadOnly(style, Density(1f), 180f, measurer)
				assertTrue(state.lineOffsets.size < reference.lineOffsets.size)
				state.layoutForReadOnly(style, Density(1f), 180f, measurer)
				assertEquals(reference.lineOffsets.size, state.lineOffsets.size)
				assertEquals(reference.lineOffsets.last().bandBottom, state.lineOffsets.last().bandBottom)
			}
		}

	@Test
	fun `a state made outside composition takes edits before it is shown`() {
		val state = TextEditorState(AnnotatedString("hello"))

		state.replace(TextEditorRange(CharLineOffset(0, 5), CharLineOffset(0, 5)), " world")
		assertEquals("hello world", state.getAllText().text)
		state.undo()
		assertEquals("hello", state.getAllText().text)
		state.setText("one\ntwo")
		assertEquals(2, state.textLines.size)
		assertFalse(state.scope.isActive, "no editor has lent it a scope yet")
		// A scroll with nothing showing the state is dropped, not an error.
		state.scrollManager.scrollToBottom()
	}

	@Test
	fun `the editor showing it lends its scope and measurer, again after a new one shows it`() =
		runSkikoComposeUiTest(density = Density(1f)) {
			val state = TextEditorState(AnnotatedString(doc))
			var shown by mutableStateOf(true)
			setContent {
				if (shown) {
					BasicTextEditor(state = state, modifier = Modifier.size(300.dp, 200.dp), autoFocus = true)
				}
			}
			waitForIdle()
			waitUntil(timeoutMillis = 5_000) { state.isFocused }
			assertTrue(state.scope.isActive)
			assertTrue(state.lineOffsets.isNotEmpty(), "laid out with the editor's measurer")

			typeText("A")
			waitForIdle()
			assertEquals("ALine 0", state.textLines[0].text)

			runOnIdle { state.scrollManager.scrollToBottom() }
			waitForIdle()
			assertTrue(state.scrollState.value > 0, "an animated scroll runs on the lent scope")

			shown = false
			waitForIdle()
			assertFalse(state.scope.isActive, "the scope left with its editor")
			runOnIdle { state.setText("kept") }

			shown = true
			waitForIdle()
			assertTrue(state.scope.isActive)
			runOnIdle { state.scrollManager.scrollToTop() }
			waitForIdle()
			assertEquals(0, state.scrollState.value)
			assertEquals("kept", state.getAllText().text)
		}

	@Test
	fun `with two showing it, the one that stays keeps lending when the other leaves`() =
		runSkikoComposeUiTest(density = Density(1f)) {
			val state = TextEditorState(AnnotatedString(doc))
			var previewShown by mutableStateOf(true)
			setContent {
				Column {
					BasicTextEditor(state = state, modifier = Modifier.size(300.dp, 200.dp))
					if (previewShown) RichTextView(state = state, modifier = Modifier.size(300.dp, 100.dp))
				}
			}
			waitForIdle()

			previewShown = false
			waitForIdle()

			assertTrue(state.scope.isActive, "the editor still lends its scope")
			var ran = false
			runOnIdle { state.scope.launch { ran = true } }
			waitForIdle()
			assertTrue(ran)
			assertTrue(state.lineOffsets.isNotEmpty())
		}

	@Test
	fun `a read-only view lends them too`() = runSkikoComposeUiTest(density = Density(1f)) {
		val state = TextEditorState(AnnotatedString("hello"))
		setContent { RichTextView(state = state, modifier = Modifier.size(300.dp, 200.dp)) }
		waitForIdle()
		assertTrue(state.scope.isActive)
		assertTrue(state.lineOffsets.isNotEmpty())
	}

	@Test
	fun `a read-only view measures its full content height on the first layout pass`() =
		runSkikoComposeUiTest(density = Density(1f)) {
			val state = TextEditorState(AnnotatedString("Line 1\nLine 2\nLine 3\nLine 4"))
			val observedHeights = mutableListOf<Int>()
			setContent {
				RichTextView(
					state = state,
					modifier = Modifier
						.width(240.dp)
						.onSizeChanged { observedHeights += it.height },
				)
			}
			waitForIdle()
			assertTrue(observedHeights.isNotEmpty(), "expected at least one layout measurement")
			assertTrue(
				observedHeights.first() > 0,
				"first layout pass should already measure non-zero height, observed=$observedHeights",
			)
			assertEquals(
				observedHeights.first(),
				observedHeights.last(),
				"height should not jump after the first frame, observed=$observedHeights",
			)
		}

	@Test
	fun `layoutForReadOnly invalidates stale rows even when called at a collapsed width`() =
		runSkikoComposeUiTest(density = Density(1f)) {
			val state = TextEditorState(AnnotatedString("Line 1\nLine 2\nLine 3"))
			val smallStyle = TextEditorStyle(textStyle = TextStyle(fontSize = 12.sp))
			val largeStyle = TextEditorStyle(textStyle = TextStyle(fontSize = 28.sp))
			setContent { RichTextView(state = state, style = smallStyle, modifier = Modifier.width(240.dp)) }
			waitForIdle()
			val smallBottom = state.lineOffsets.last().let { it.offset.y + it.textLayoutResult.size.height }

			// Style changes while width is collapsed (<= 1f): shaping is deferred, but rows must be invalidated.
			state.layoutForReadOnly(style = largeStyle, density = Density(1f), contentWidthPx = 1f)
			// Subsequent layout at the original width with the new style must reshape instead of reusing smallStyle rows.
			state.layoutForReadOnly(style = largeStyle, density = Density(1f), contentWidthPx = 240f)
			val largeBottom = state.lineOffsets.last().let { it.offset.y + it.textLayoutResult.size.height }

			assertTrue(
				largeBottom > smallBottom,
				"expected larger font style to reshape after collapsed-width update (small=$smallBottom, large=$largeBottom)",
			)
		}

	@Test
	fun `a borrowing editor reshapes when layout direction changes at the same size`() =
		runSkikoComposeUiTest(density = Density(1f)) {
			val state = TextEditorState(AnnotatedString("hello"))
			var direction by mutableStateOf(LayoutDirection.Ltr)
			setContent {
				CompositionLocalProvider(LocalLayoutDirection provides direction) {
					BasicTextEditor(state = state, modifier = Modifier.size(240.dp, 120.dp))
				}
			}
			waitForIdle()
			assertEquals(LayoutDirection.Ltr, state.lineOffsets.first().textLayoutResult.layoutInput.layoutDirection)

			direction = LayoutDirection.Rtl
			waitForIdle()
			assertEquals(LayoutDirection.Rtl, state.lineOffsets.first().textLayoutResult.layoutInput.layoutDirection)
		}
}
