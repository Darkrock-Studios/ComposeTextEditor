package e2e

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.LayoutDirection
import com.darkrockstudios.texteditor.state.LocalImeInsets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.darkrockstudios.texteditor.richstyle.IMAGE_PLACEHOLDER
import com.darkrockstudios.texteditor.richstyle.ImageBlockSpanStyle
import com.darkrockstudios.texteditor.richstyle.InMemoryImageProvider
import com.darkrockstudios.texteditor.richstyle.ParagraphFormatSpanStyle
import com.darkrockstudios.texteditor.state.setParagraphFormat
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.darkrockstudios.texteditor.BasicTextEditor
import com.darkrockstudios.texteditor.CharLineOffset
import com.darkrockstudios.texteditor.EditorLineLimits
import com.darkrockstudios.texteditor.state.TextEditorState
import com.darkrockstudios.texteditor.MAX_FIXED_PX
import com.darkrockstudios.texteditor.editorLineLimits
import com.darkrockstudios.texteditor.state.rememberTextEditorState
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Sizing to the text: minimum and maximum lines, and auto-grow. */
@OptIn(ExperimentalTestApi::class)
class LineLimitsE2eTest {

	private fun ComposeUiTest.editor(
		text: String,
		limits: EditorLineLimits,
		padding: Int = 0,
	): TextEditorState {
		lateinit var state: TextEditorState
		setContent {
			state = rememberTextEditorState(AnnotatedString(text))
			Column {
				BasicTextEditor(
					state = state,
					modifier = Modifier.width(300.dp).testTag("editor"),
					contentPadding = PaddingValues(vertical = padding.dp),
					lineLimits = limits,
				)
			}
		}
		waitForIdle()
		return state
	}

	private fun ComposeUiTest.height(): Int = with(Density(density.density)) {
		onNodeWithTag("editor").getBoundsInRoot().let { (it.bottom - it.top).toPx().roundToInt() }
	}

	/**
	 * The height of one row of plain text, measured as the editor measures its line-limit
	 * unit. Not the first row's own height: an empty line measures without a font, and on
	 * macOS that is half a pixel taller than any row with text.
	 */
	private fun TextEditorState.rowHeight(): Float =
		textMeasurer.measure(" ", textStyle.copy(textIndent = TextIndent.None)).multiParagraph.getLineHeight(0)

	private fun Float.rows(count: Int): Int = ceil(this * count).toInt()

	/** Row heights are fractional and summed, so a pixel either way is rounding. */
	private fun ComposeUiTest.assertHeight(expected: Int, message: String? = null) {
		val actual = height()
		assertTrue(kotlin.math.abs(actual - expected) <= 1, "${message.orEmpty()}: expected $expected, was $actual")
	}

	@Test
	fun `an editor grows with its lines`() = runComposeUiTest {
		val state = editor("one", EditorLineLimits.MultiLine())
		val row = state.rowHeight()
		assertHeight(row.rows(1), "one line tall")

		runOnIdle { state.setText("one\ntwo\nthree") }
		waitForIdle()
		assertHeight(row.rows(3), "three lines tall")

		runOnIdle { state.setText("one") }
		waitForIdle()
		assertHeight(row.rows(1), "and shrinks back")
	}

	/** As `BasicTextField`'s single line: one row however long, following the caret sideways. */
	@Test
	fun `a single line stays one row and scrolls sideways to the caret`() = runComposeUiTest {
		val state = editor("short", EditorLineLimits.SingleLine)
		val row = state.rowHeight()
		assertHeight(row.rows(1), "one row tall")

		val long = "word ".repeat(80).trimEnd()
		runOnIdle { state.setText(long) }
		waitForIdle()
		assertHeight(row.rows(1), "still one row")
		assertEquals(1, state.lineOffsets.size)

		runOnIdle { state.cursor.updatePosition(CharLineOffset(0, long.length)) }
		waitForIdle()
		val scrolled = state.horizontalScrollState.value
		assertTrue(scrolled > 0, "scrolled sideways to the caret")
		val caretX = state.getPositionForOffset(state.cursorPosition).position.x
		assertTrue(caretX in 0f..state.viewportSize.width, "the caret at $caretX is in view")
		assertEquals(0, state.scrollManager.scrollbarBottomPx, "no scrollbar over a single line")
	}

	@Test
	fun `leaving single line wraps again, and a shared editor wraps with it`() = runComposeUiTest {
		lateinit var state: TextEditorState
		var limits by mutableStateOf<EditorLineLimits>(EditorLineLimits.SingleLine)
		setContent {
			state = rememberTextEditorState(AnnotatedString("word ".repeat(80).trimEnd()))
			Column {
				BasicTextEditor(state = state, modifier = Modifier.width(300.dp), lineLimits = limits)
				BasicTextEditor(state = state, modifier = Modifier.width(300.dp).height(100.dp))
			}
		}
		waitForIdle()
		assertEquals(1, state.lineOffsets.size, "unwrapped for both while one is a single line")

		limits = EditorLineLimits.Fill
		waitForIdle()
		state.settleLayout()
		assertTrue(state.lineOffsets.size > 1, "wrapped again")
		assertEquals(0, state.horizontalScrollState.maxValue)
	}

	@Test
	fun `it is never shorter than its minimum lines`() = runComposeUiTest {
		val state = editor("", EditorLineLimits.MultiLine(minLines = 4))
		assertHeight(state.rowHeight().rows(4))
	}

	@Test
	fun `a line typed at the end grows the editor without scrolling it`() = runComposeUiTest {
		val state = editor("one\ntwo\nthree", EditorLineLimits.MultiLine())
		val row = state.rowHeight()
		runOnIdle { state.cursor.updatePosition(com.darkrockstudios.texteditor.CharLineOffset(2, 5)) }
		runOnIdle { state.insertNewlineAtCursor() }
		waitForIdle()
		assertHeight(row.rows(4))
		assertEquals(state.scrollState.minValue, state.scrollState.value, "the first line is still at the top")
	}

	@Test
	fun `past its maximum lines it stops growing and scrolls`() = runComposeUiTest {
		val state = editor((1..10).joinToString("\n") { "line $it" }, EditorLineLimits.MultiLine(maxLines = 3))
		assertHeight(state.rowHeight().rows(3))
		assertTrue(state.scrollState.maxValue > 0, "the rest scrolls")
	}

	@Test
	fun `the vertical content padding is added to the lines`() = runComposeUiTest {
		val state = editor("one\ntwo", EditorLineLimits.MultiLine(), padding = 10)
		val padding = with(Density(density.density)) { 10.dp.toPx().roundToInt() }
		assertHeight(state.rowHeight().rows(2) + padding * 2)
	}

	@Test
	fun `an unbounded multiline editor inside verticalScroll has no internal scroll under keyboard and brings caret into view on newline`() =
		runComposeUiTest {
			val initialLines = (1..30).joinToString("\n") { "line $it" }
			lateinit var state: TextEditorState
			lateinit var outerScroll: ScrollState
			val focusRequester = FocusRequester()
			var imeBottom by mutableStateOf(0)
			val fakeIme = object : WindowInsets {
				override fun getLeft(density: Density, layoutDirection: LayoutDirection) = 0
				override fun getTop(density: Density) = 0
				override fun getRight(density: Density, layoutDirection: LayoutDirection) = 0
				override fun getBottom(density: Density) = imeBottom
			}

			setContent {
				state = rememberTextEditorState(AnnotatedString(initialLines))
				outerScroll = rememberScrollState()
				CompositionLocalProvider(LocalImeInsets provides fakeIme) {
					Box(modifier = Modifier.width(300.dp).height(180.dp)) {
						Column(modifier = Modifier.verticalScroll(outerScroll)) {
							BasicTextEditor(
								state = state,
								modifier = Modifier
									.width(300.dp)
									.focusRequester(focusRequester)
									.testTag("editor"),
								contentPadding = PaddingValues(16.dp),
								lineLimits = EditorLineLimits.MultiLine(),
							)
						}
					}
				}
			}
			waitForIdle()

			// Simulate soft keyboard rising while editor is focused inside an outer verticalScroll.
			runOnIdle {
				focusRequester.requestFocus()
				imeBottom = 200
			}
			waitForIdle()
			assertEquals(0, state.scrollManager.obscuredBottomPx, "outer scroll container owns vertical scroll")
			assertEquals(
				0,
				state.scrollState.maxValue - state.scrollState.minValue,
				"editor should not create an internal vertical scroll range",
			)

			// Move cursor to the end and press Enter: outer scroll should follow the new line into view.
			runOnIdle {
				val lastLine = state.textLines.lastIndex
				state.cursor.updatePosition(CharLineOffset(lastLine, state.textLines[lastLine].length))
			}
			waitForIdle()
			val scrollBeforeNewline = outerScroll.value
			assertTrue(scrollBeforeNewline > 0, "moving cursor to end should bring it into outer viewport")

			runOnIdle { state.insertNewlineAtCursor() }
			waitForIdle()
			assertTrue(
				outerScroll.value > scrollBeforeNewline,
				"inserting a newline at the end should advance outerScroll (before=$scrollBeforeNewline, after=${outerScroll.value}, max=${outerScroll.maxValue})",
			)
			assertEquals(
				outerScroll.maxValue,
				outerScroll.value,
				"inserting a newline at the end should scroll outer container to the bottom",
			)
		}

	@Test
	fun `switching from bounded MultiLine to unbounded MultiLine keeps focus`() = runComposeUiTest {
		lateinit var state: TextEditorState
		val focusRequester = FocusRequester()
		var limits by mutableStateOf<EditorLineLimits>(EditorLineLimits.MultiLine(maxLines = 3))
		setContent {
			state = rememberTextEditorState(AnnotatedString("one\ntwo\nthree\nfour\nfive"))
			val outerScroll = rememberScrollState()
			Box(modifier = Modifier.width(300.dp).height(180.dp)) {
				Column(modifier = Modifier.verticalScroll(outerScroll)) {
					BasicTextEditor(
						state = state,
						modifier = Modifier
							.width(300.dp)
							.focusRequester(focusRequester),
						lineLimits = limits,
					)
				}
			}
		}
		waitForIdle()
		runOnIdle { focusRequester.requestFocus() }
		waitForIdle()
		assertTrue(state.hasFocus, "editor should be focused before switching lineLimits")

		limits = EditorLineLimits.MultiLine()
		waitForIdle()
		assertTrue(state.hasFocus, "switching to unbounded MultiLine should keep focus mounted")
	}

	@Test
	fun `stacked editors sharing one state only bring the focused editor's caret into view`() = runComposeUiTest {
		lateinit var state: TextEditorState
		lateinit var outerScroll: ScrollState
		val topFocus = FocusRequester()
		val bottomFocus = FocusRequester()
		setContent {
			state = rememberTextEditorState(AnnotatedString((1..12).joinToString("\n") { "line $it" }))
			outerScroll = rememberScrollState()
			Box(modifier = Modifier.width(300.dp).height(160.dp)) {
				Column(modifier = Modifier.verticalScroll(outerScroll)) {
					BasicTextEditor(
						state = state,
						modifier = Modifier
							.width(300.dp)
							.focusRequester(topFocus)
							.testTag("top"),
						lineLimits = EditorLineLimits.MultiLine(),
					)
					BasicTextEditor(
						state = state,
						modifier = Modifier
							.width(300.dp)
							.focusRequester(bottomFocus)
							.testTag("bottom"),
						lineLimits = EditorLineLimits.MultiLine(),
					)
				}
			}
		}
		waitForIdle()
		runOnIdle {
			topFocus.requestFocus()
			state.cursor.updatePosition(CharLineOffset(0, 0))
		}
		waitForIdle()
		runOnIdle { state.insertStringAtCursor("x") }
		waitForIdle()
		assertEquals(
			0,
			outerScroll.value,
			"editing the focused top editor must not scroll down to the unfocused bottom editor",
		)
	}

	@Test
	fun `an unbounded softWrap-off MultiLine editor does not leak internal vertical scroll from the horizontal scrollbar`() =
		runComposeUiTest {
			lateinit var state: TextEditorState
			val focusRequester = FocusRequester()
			val wide = "word ".repeat(80).trimEnd()
			setContent {
				state = rememberTextEditorState(AnnotatedString("$wide\n$wide"))
				val outerScroll = rememberScrollState()
				Box(modifier = Modifier.width(240.dp).height(180.dp)) {
					Column(modifier = Modifier.verticalScroll(outerScroll)) {
						BasicTextEditor(
							state = state,
							modifier = Modifier
								.width(240.dp)
								.focusRequester(focusRequester),
							softWrap = false,
							lineLimits = EditorLineLimits.MultiLine(),
						)
					}
				}
			}
			waitForIdle()
			runOnIdle {
				focusRequester.requestFocus()
				state.cursor.updatePosition(CharLineOffset(1, 0))
			}
			waitForIdle()
			assertTrue(state.horizontalScrollState.maxValue > 0, "wide unwrapped text should have horizontal scroll")
			assertEquals(
				0,
				state.scrollState.maxValue - state.scrollState.minValue,
				"horizontal scrollbar should not leave an internal vertical scroll range in external-scroll mode",
			)
			assertEquals(
				state.scrollState.minValue,
				state.scrollState.value,
				"internal vertical scroll offset must remain at minValue",
			)
		}

	@Test
	fun `editorLineLimits does not oscillate scroll mode near the height cap when externalExtraBottomPx is present`() =
		runComposeUiTest {
			val extraBottom = 16
			// Content height sits within extraBottom of MAX_FIXED_PX: fits without extraBottom, exceeds with it.
			val nearCapContentHeight = MAX_FIXED_PX - extraBottom / 2
			val reportedModes = mutableListOf<Boolean>()
			setContent {
				val outerScroll = rememberScrollState()
				Box(modifier = Modifier.width(200.dp).height(100.dp)) {
					Column(modifier = Modifier.verticalScroll(outerScroll)) {
						Box(
							modifier = Modifier
								.width(200.dp)
								.editorLineLimits(
									limits = EditorLineLimits.MultiLine(),
									verticalPaddingPx = 0,
									rowHeightPx = 20f,
									contentHeightPx = { nearCapContentHeight },
									externalExtraBottomPx = extraBottom,
									onExternalVerticalScrollChange = { reportedModes += it },
								)
						)
					}
				}
			}
			waitForIdle()
			assertTrue(reportedModes.isNotEmpty(), "expected layout pass to report scroll mode")
			assertTrue(
				reportedModes.all { !it },
				"near-cap height with externalExtraBottomPx should settle cleanly to internal scroll without oscillating, reported=$reportedModes",
			)
		}

	@Test
	fun `decorations and image loading do not pull a reader back to the caret`() = runComposeUiTest {
		val focus = FocusRequester()
		val outer = ScrollState(0)
		val provider = InMemoryImageProvider().apply { loading("image") }
		val state = TextEditorState(AnnotatedString(IMAGE_PLACEHOLDER + "\nparagraph".repeat(50)))
		state.addRichSpan(CharLineOffset(0, 0), CharLineOffset(0, 1), ImageBlockSpanStyle("image", provider = provider))
		setContent {
			Column(Modifier.height(220.dp).verticalScroll(outer)) {
				BasicTextEditor(state, Modifier.width(260.dp).focusRequester(focus), lineLimits = EditorLineLimits.MultiLine())
			}
		}
		runOnIdle {
			focus.requestFocus()
			state.cursor.updatePosition(CharLineOffset(48, 1))
		}
		waitForIdle()
		assertTrue(outer.value > 0)
		runOnIdle { outer.dispatchRawDelta(-outer.value.toFloat()) }
		runOnIdle { state.setParagraphFormat(49..49, ParagraphFormatSpanStyle(spaceAfter = 4.dp)) }
		waitForIdle()
		val afterDecoration = outer.value
		runOnIdle { outer.dispatchRawDelta(-outer.value.toFloat()) }
		runOnIdle { provider.put("image", ImageBitmap(100, 50)) }
		waitForIdle()
		assertEquals(0, outer.value, "image loaded above the caret")
		assertEquals(0, afterDecoration, "only rich spans changed")
		runOnIdle { state.insertStringAtCursor("x") }
		waitForIdle()
		assertTrue(outer.value > 0)
	}

	@Test
	fun `external caret requests do not drive the inner horizontal scroll past the caret`() = runComposeUiTest {
		val focus = FocusRequester()
		val state = TextEditorState(AnnotatedString("word ".repeat(150)))
		setContent {
			Column(Modifier.verticalScroll(rememberScrollState())) {
				BasicTextEditor(state, Modifier.width(200.dp).focusRequester(focus), lineLimits = EditorLineLimits.SingleLine)
			}
		}
		runOnIdle { focus.requestFocus() }
		runOnIdle {
			state.cursor.updatePosition(CharLineOffset(0, 120))
			state.scrollManager.ensureCursorVisible()
		}
		waitForIdle()
		mainClock.advanceTimeBy(1000)
		val x = state.getPositionForOffset(state.cursorPosition).position.x
		assertTrue(state.horizontalScrollState.value > 0)
		assertTrue(x in 0f..state.viewportSize.width, "caret x=$x, scroll=${state.horizontalScrollState.value}")
	}

	@Test
	fun `external scroll reserves only the part of the viewport covered by the keyboard`() {
		for (reserved in listOf(0, 40, 100)) runSkikoComposeUiTest(density = Density(1f)) {
			val focus = FocusRequester()
			val outer = ScrollState(0)
			val state = TextEditorState(AnnotatedString("line\n".repeat(40)))
			var keyboard by mutableStateOf(0)
			setContent {
				CompositionLocalProvider(LocalImeInsets provides WindowInsets(bottom = keyboard)) {
					Column(Modifier.height((300 - minOf(keyboard, reserved)).dp).verticalScroll(outer)) {
						BasicTextEditor(state, Modifier.width(240.dp).focusRequester(focus), lineLimits = EditorLineLimits.MultiLine())
					}
				}
			}
			runOnIdle {
				state.windowBottomInRoot = { 300f }
				focus.requestFocus()
				state.cursor.updatePosition(CharLineOffset(40, 0))
			}
			waitForIdle()
			val initial = outer.maxValue
			runOnIdle { keyboard = 100 }
			waitForIdle()
			assertEquals(initial + 100, outer.maxValue, "host already reserved $reserved")
			assertEquals(outer.maxValue, outer.value)
			assertEquals(state.scrollState.minValue, state.scrollState.maxValue)
			runOnIdle { outer.dispatchRawDelta(-outer.value.toFloat()) }
			runOnIdle { keyboard = 50 }
			waitForIdle()
			assertEquals(0, outer.value, "dismissing the keyboard must leave the reader alone")
			runOnIdle { keyboard = 0 }
			waitForIdle()
			assertEquals(initial, outer.maxValue)
		}
	}
}
