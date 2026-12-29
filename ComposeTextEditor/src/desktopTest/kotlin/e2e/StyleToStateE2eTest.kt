@file:OptIn(ExperimentalTestApi::class)

package e2e

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.darkrockstudios.texteditor.BasicTextEditor
import com.darkrockstudios.texteditor.RichTextView
import com.darkrockstudios.texteditor.TextEditorStyle
import com.darkrockstudios.texteditor.state.TextEditorState
import com.darkrockstudios.texteditor.richstyle.CodeFenceSpanStyle
import com.darkrockstudios.texteditor.richstyle.TableCellSpanStyle
import com.darkrockstudios.texteditor.richstyle.applyDocumentBlocks
import com.darkrockstudios.texteditor.state.toggleOrderedList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StyleToStateE2eTest {
	private val views: Map<String, @Composable (TextEditorState, TextEditorStyle) -> Unit> = mapOf(
		"BasicTextEditor" to { state, style ->
			BasicTextEditor(state = state, modifier = Modifier.size(300.dp, 200.dp), style = style)
		},
		"RichTextView" to { state, style ->
			RichTextView(state = state, modifier = Modifier.size(300.dp, 200.dp), style = style)
		},
	)

	private fun styleWith(marker: Color) = TextEditorStyle(
		textColor = Color.Black,
		bulletColor = Color.Green,
		blockquoteBarColor = Color.Blue,
		blockquoteBackgroundColor = Color.Cyan,
		orderedListMarkerColor = marker,
		codeFenceBackgroundColor = Color.Magenta,
		codeFenceBorderColor = Color.Yellow,
		codeFenceCornerRadius = 8.dp,
		codeFenceBorderWidth = 0.dp,
		codeFenceVerticalSpacing = 6.dp,
		tableBorderColor = Color.Gray,
		tableBorderWidth = 2.dp,
		tableCornerRadius = 10.dp,
		tableHeaderBackgroundColor = Color.DarkGray,
		tableCellBackgroundColor = Color.LightGray,
		tableCellHorizontalPadding = 12.dp,
		tableCellVerticalPadding = 8.dp,
		tableVerticalSpacing = 6.dp,
	)

	@Test
	fun `each view hands the style's colors to its state, and follows a change`() {
		for ((name, view) in views) runSkikoComposeUiTest(density = Density(1f)) {
			val state = TextEditorState(AnnotatedString("one"))
			var style by mutableStateOf(styleWith(marker = Color.Red))
			setContent { view(state, style) }
			waitForIdle()
			assertEquals(Color.Black, state.textColor, name)
			assertEquals(Color.Green, state.bulletColor, name)
			assertEquals(Color.Blue, state.blockquoteBarColor, name)
			assertEquals(Color.Cyan, state.blockquoteBackgroundColor, name)
			assertEquals(Color.Red, state.orderedListMarkerColor, name)
			assertEquals(Color.Magenta, state.codeFenceBackgroundColor, name)
			assertEquals(Color.Yellow, state.codeFenceBorderColor, name)
			assertEquals(8.dp, state.codeFenceCornerRadius, name)
			assertEquals(0.dp, state.codeFenceBorderWidth, name)
			assertEquals(6.dp, state.codeFenceVerticalSpacing, name)
			assertEquals(Color.Gray, state.tableBorderColor, name)
			assertEquals(2.dp, state.tableBorderWidth, name)
			assertEquals(10.dp, state.tableCornerRadius, name)
			assertEquals(Color.DarkGray, state.tableHeaderBackgroundColor, name)
			assertEquals(Color.LightGray, state.tableCellBackgroundColor, name)
			assertEquals(12.dp, state.tableCellHorizontalPadding, name)
			assertEquals(8.dp, state.tableCellVerticalPadding, name)
			assertEquals(6.dp, state.tableVerticalSpacing, name)

			style = styleWith(marker = Color.White)
			waitForIdle()
			assertEquals(Color.White, state.orderedListMarkerColor, name)
		}
	}

	@Test
	fun `a read-only view draws the numeral in its marker color`() = runSkikoComposeUiTest(density = Density(1f)) {
		val pixels = drawOrderedList(TextEditorStyle(textColor = Color.White, orderedListMarkerColor = Color.Red))
		assertTrue(pixels.any { it.red > 0.8f && it.green < 0.3f && it.blue < 0.3f }, "a red numeral")
	}

	@Test
	fun `with no marker color the numeral takes the text color`() = runSkikoComposeUiTest(density = Density(1f)) {
		// On black, a numeral left at the measurer's default black adds no bright pixels.
		val bright = { pixels: List<Color> -> pixels.count { it.red > 0.5f } }
		val withList = bright(drawOrderedList(TextEditorStyle(textColor = Color.White)))
		val withoutList = bright(drawOrderedList(TextEditorStyle(textColor = Color.White), list = false))
		assertTrue(withList > withoutList, "the numeral draws in white")
	}

	@Test
	fun `rounded code fence clips its top corners and respects zero border width`() = runSkikoComposeUiTest(density = Density(1f)) {
		val state = TextEditorState(AnnotatedString("line one\nline two"))
		state.applyDocumentBlocks(blockLines = mapOf(CodeFenceSpanStyle to listOf(0, 1)))
		setContent {
			Box(Modifier.background(Color.Black)) {
				RichTextView(
					state = state,
					modifier = Modifier.size(200.dp, 120.dp),
					style = TextEditorStyle(
						textColor = Color.White,
						codeFenceBackgroundColor = Color.Blue,
						codeFenceBorderColor = Color.Red,
						codeFenceCornerRadius = 12.dp,
						codeFenceBorderWidth = 0.dp,
					),
				)
			}
		}
		waitForIdle()
		val map = onRoot().captureToImage().toPixelMap()
		// Top-left corner pixel should remain black (clipped by rounded corner), while center of top row is blue.
		assertTrue(map[0, 0].blue < 0.2f, "top-left corner should be clipped by corner radius")
		assertTrue(map[100, 4].blue > 0.8f, "top-center of code fence should be filled")
		// No red border pixels when codeFenceBorderWidth = 0.dp.
		var redCount = 0
		for (y in 0 until map.height) for (x in 0 until map.width) {
			val p = map[x, y]
			if (p.red > 0.8f && p.blue < 0.2f && p.green < 0.2f) redCount++
		}
		assertEquals(0, redCount, "zero border width should draw no border")
	}

	@Test
	fun `rounded table draws body cell background and clips outer corners`() = runSkikoComposeUiTest(density = Density(1f)) {
		val state = TextEditorState(AnnotatedString("h1\nh2\nc1\nc2"))
		state.applyDocumentBlocks(
			blockLines = mapOf(
				TableCellSpanStyle.of(0) to listOf(0, 2),
				TableCellSpanStyle.of(1) to listOf(1, 3),
			)
		)
		setContent {
			Box(Modifier.background(Color.Black)) {
				RichTextView(
					state = state,
					modifier = Modifier.size(200.dp, 120.dp),
					style = TextEditorStyle(
						textColor = Color.White,
						tableBorderColor = Color.Red,
						tableBorderWidth = 1.dp,
						tableCornerRadius = 10.dp,
						tableHeaderBackgroundColor = Color.Blue,
						tableCellBackgroundColor = Color.Green,
					),
				)
			}
		}
		waitForIdle()
		val map = onRoot().captureToImage().toPixelMap()
		assertTrue(map[0, 0].blue < 0.2f && map[0, 0].red < 0.2f, "outer top-left corner should be rounded")
		var hasHeaderBlue = false
		var hasBodyGreen = false
		for (y in 0 until map.height) for (x in 0 until map.width) {
			val p = map[x, y]
			if (p.blue > 0.8f && p.red < 0.2f && p.green < 0.2f) hasHeaderBlue = true
			if (p.green > 0.8f && p.red < 0.2f && p.blue < 0.2f) hasBodyGreen = true
		}
		assertTrue(hasHeaderBlue, "header fill should be drawn")
		assertTrue(hasBodyGreen, "body cell fill should be drawn")
	}

	private fun ComposeUiTest.drawOrderedList(
		style: TextEditorStyle,
		list: Boolean = true,
	): List<Color> {
		val state = TextEditorState(AnnotatedString("one"))
		if (list) state.toggleOrderedList(0..0)
		setContent {
			Box(Modifier.background(Color.Black)) {
				RichTextView(state = state, modifier = Modifier.size(200.dp, 60.dp), style = style)
			}
		}
		waitForIdle()
		val map = onRoot().captureToImage().toPixelMap()
		return buildList { for (y in 0 until map.height) for (x in 0 until map.width) add(map[x, y]) }
	}
}
