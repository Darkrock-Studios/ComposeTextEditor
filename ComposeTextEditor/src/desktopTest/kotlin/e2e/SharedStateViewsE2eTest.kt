@file:OptIn(ExperimentalTestApi::class)

package e2e

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrockstudios.texteditor.RichTextView
import com.darkrockstudios.texteditor.TextEditorStyle
import com.darkrockstudios.texteditor.state.TextEditorState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Several read-only views on one state share its single layout, so they must agree to stop. */
class SharedStateViewsE2eTest {
	private val text = "The quick brown fox jumps over the lazy dog. ".repeat(6).trim()

	@Test
	fun `views at the same pixel width with different densities settle`() = runSkikoComposeUiTest(density = Density(1f)) {
		val state = TextEditorState(AnnotatedString(text))
		setContent {
			Column {
				RichTextView(state, Modifier.width(300.dp).failOnLayoutLoop())
				CompositionLocalProvider(LocalDensity provides Density(2f)) {
					RichTextView(state, Modifier.width(150.dp).failOnLayoutLoop())
				}
			}
		}
		waitForIdle()
		assertEquals(300f, state.viewportSize.width)
		assertEquals(2f, state.density?.density)
	}

	@Test
	fun `views of different widths settle on one layout`() = runSkikoComposeUiTest(density = Density(1f)) {
		val state = TextEditorState(AnnotatedString(text))
		setContent {
			Column {
				RichTextView(state, Modifier.width(200.dp).failOnLayoutLoop())
				RichTextView(state, Modifier.width(300.dp).failOnLayoutLoop())
			}
		}
		waitForIdle()
		assertEquals(300f, state.viewportSize.width, "the last view laid out wins")
	}

	@Test
	fun `views of different text styles settle on one layout`() = runSkikoComposeUiTest(density = Density(1f)) {
		val state = TextEditorState(AnnotatedString(text))
		setContent {
			Column {
				RichTextView(state, Modifier.width(300.dp).failOnLayoutLoop(), style = TextEditorStyle(textStyle = TextStyle(fontSize = 14.sp)))
				RichTextView(state, Modifier.width(300.dp).failOnLayoutLoop(), style = TextEditorStyle(textStyle = TextStyle(fontSize = 24.sp)))
			}
		}
		waitForIdle()
		assertEquals(24.sp, state.textStyle.fontSize, "the last view laid out wins")
	}

	@Test
	fun `a shared state still follows an edit and a view's new width`() = runSkikoComposeUiTest(density = Density(1f)) {
		val state = TextEditorState(AnnotatedString(text))
		var firstWidth by mutableStateOf(200.dp)
		setContent {
			Column {
				RichTextView(state, Modifier.width(firstWidth).failOnLayoutLoop())
				RichTextView(state, Modifier.width(300.dp).failOnLayoutLoop())
			}
		}

		state.insertStringAtCursor("New first line\n")
		waitForIdle()
		assertEquals(1, state.lineOffsets.last().line)

		firstWidth = 150.dp
		waitForIdle()
		assertEquals(150f, state.viewportSize.width)
		assertTrue(state.lineOffsets.size > 6, "rows wrapped at the new width")
	}

	/** Throws out of a layout loop, which would otherwise hang the test: it never goes idle. */
	private fun Modifier.failOnLayoutLoop(): Modifier {
		var passes = 0
		return layout { measurable, constraints ->
			check(++passes < 100) { "the views keep laying each other out" }
			val placeable = measurable.measure(constraints)
			layout(placeable.width, placeable.height) { placeable.place(0, 0) }
		}
	}
}
