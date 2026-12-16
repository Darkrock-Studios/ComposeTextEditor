package com.darkrockstudios.texteditor.richstyle

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.darkrockstudios.texteditor.CodeFenceBoundary
import com.darkrockstudios.texteditor.LineWrap
import com.darkrockstudios.texteditor.state.TextEditorState

/**
 * Decorative rich span that paints the "card" visuals for a markdown fenced code
 * block — a tinted background fill behind every line in the run plus a hairline
 * border that closes the top edge on the run's first line, the bottom edge on
 * the last, and the sides on every line. The actual monospace text style is
 * baked into the line's [androidx.compose.ui.text.SpanStyle] at apply time
 * (see [LineBlockStyle.textStyle]); this span is purely decorative.
 *
 * The visual indent is provided by [CODE_FENCE_PARAGRAPH_STYLE] so text doesn't
 * hug the left border. Multi-line scope: each line in the run carries its own
 * span, and [LineWrap.codeFenceBoundary] (filled in by `updateBookKeeping`)
 * tells the span which edges it owns.
 */
data object CodeFenceSpanStyle : RichSpanStyle {
	override val stickyAtStart: Boolean = true

	/**
	 * Painted before `drawText` so the fill can be fully opaque without obscuring
	 * the code text on top. Borders stay in [drawCustomStyle] (the foreground
	 * pass) so they overlay the text edges cleanly.
	 */
	override fun DrawScope.drawBackground(
		layoutResult: TextLayoutResult,
		lineWrap: LineWrap,
		textRange: TextRange,
		state: TextEditorState,
	) {
		val boundary = lineWrap.codeFenceBoundary ?: return
		val lineHeight = layoutResult.multiParagraph.getLineHeight(lineWrap.virtualLineIndex)
		val fillColor = if (state.codeFenceBackgroundColor.isSpecified) {
			state.codeFenceBackgroundColor
		} else {
			Color.Gray.copy(alpha = 0.18f)
		}
		val isTopEdge = (boundary == CodeFenceBoundary.First || boundary == CodeFenceBoundary.Only) &&
			lineWrap.virtualLineIndex == 0
		val isBottomEdge = (boundary == CodeFenceBoundary.Last || boundary == CodeFenceBoundary.Only) &&
			lineWrap.virtualLineIndex == layoutResult.multiParagraph.lineCount - 1
		val radiusPx = state.codeFenceCornerRadius.toPx().coerceAtLeast(0f)
		val topR = if (isTopEdge) radiusPx else 0f
		val bottomR = if (isBottomEdge) radiusPx else 0f

		if (topR <= 0f && bottomR <= 0f) {
			// Background fill across the full editor width on every virtual line so
			// wrapped sub-lines also sit on the card.
			drawRect(
				color = fillColor,
				topLeft = Offset.Zero,
				size = Size(size.width, lineHeight),
			)
		} else {
			val maxR = minOf(size.width / 2f, if (topR > 0f && bottomR > 0f) lineHeight / 2f else lineHeight)
			val clampedTop = minOf(topR, maxR)
			val clampedBottom = minOf(bottomR, maxR)
			val path = Path().apply {
				addRoundRect(
					RoundRect(
						rect = Rect(0f, 0f, size.width, lineHeight),
						topLeft = CornerRadius(clampedTop),
						topRight = CornerRadius(clampedTop),
						bottomRight = CornerRadius(clampedBottom),
						bottomLeft = CornerRadius(clampedBottom),
					)
				)
			}
			drawPath(path = path, color = fillColor)
		}
	}

	override fun DrawScope.drawCustomStyle(
		layoutResult: TextLayoutResult,
		lineWrap: LineWrap,
		textRange: TextRange,
		state: TextEditorState,
	) {
		val boundary = lineWrap.codeFenceBoundary ?: return
		val border = state.codeFenceBorderWidth.toPx()
		if (border <= 0f) return
		val lineHeight = layoutResult.multiParagraph.getLineHeight(lineWrap.virtualLineIndex)
		val borderColor = if (state.codeFenceBorderColor.isSpecified) {
			state.codeFenceBorderColor
		} else {
			Color.Gray.copy(alpha = 0.55f)
		}
		if (borderColor.alpha <= 0f) return

		val isTopBoundary = boundary == CodeFenceBoundary.First ||
			boundary == CodeFenceBoundary.Only
		val isBottomBoundary = boundary == CodeFenceBoundary.Last ||
			boundary == CodeFenceBoundary.Only
		val isTopEdge = isTopBoundary && lineWrap.virtualLineIndex == 0
		val isLastVirtual = lineWrap.virtualLineIndex == layoutResult.multiParagraph.lineCount - 1
		val isBottomEdge = isBottomBoundary && isLastVirtual
		val radiusPx = state.codeFenceCornerRadius.toPx().coerceAtLeast(0f)
		val topR = if (isTopEdge) radiusPx else 0f
		val bottomR = if (isBottomEdge) radiusPx else 0f

		if (topR <= 0f && bottomR <= 0f) {
			// Side borders on every virtual line — these stack into one continuous
			// vertical edge across the run.
			drawRect(
				color = borderColor,
				topLeft = Offset.Zero,
				size = Size(border, lineHeight),
			)
			drawRect(
				color = borderColor,
				topLeft = Offset(size.width - border, 0f),
				size = Size(border, lineHeight),
			)

			// Top border closes the run on virtualLineIndex 0 of First/Only.
			if (isTopEdge) {
				drawRect(
					color = borderColor,
					topLeft = Offset.Zero,
					size = Size(size.width, border),
				)
			}

			// Bottom border closes the run on the last virtual line of Last/Only.
			if (isBottomEdge) {
				drawRect(
					color = borderColor,
					topLeft = Offset(0f, lineHeight - border),
					size = Size(size.width, border),
				)
			}
		} else {
			val half = border / 2f
			val left = half
			val right = (size.width - half).coerceAtLeast(left)
			val top = if (isTopEdge) half else 0f
			val bottom = if (isBottomEdge) (lineHeight - half).coerceAtLeast(top) else lineHeight
			val maxR = minOf((right - left) / 2f, if (topR > 0f && bottomR > 0f) (bottom - top) / 2f else (bottom - top))
			val rTop = minOf((topR - half).coerceAtLeast(0f), maxR)
			val rBottom = minOf((bottomR - half).coerceAtLeast(0f), maxR)
			val strokeStyle = Stroke(width = border)
			if (isTopEdge && isBottomEdge) {
				val path = Path().apply {
					addRoundRect(
						RoundRect(
							rect = Rect(left, top, right, bottom),
							topLeft = CornerRadius(rTop),
							topRight = CornerRadius(rTop),
							bottomRight = CornerRadius(rBottom),
							bottomLeft = CornerRadius(rBottom),
						)
					)
				}
				drawPath(path = path, color = borderColor, style = strokeStyle)
			} else if (isTopEdge) {
				val path = Path().apply {
					moveTo(left, bottom)
					lineTo(left, top + rTop)
					if (rTop > 0f) {
						arcTo(Rect(left, top, left + 2f * rTop, top + 2f * rTop), 180f, 90f, false)
					}
					lineTo(right - rTop, top)
					if (rTop > 0f) {
						arcTo(Rect(right - 2f * rTop, top, right, top + 2f * rTop), 270f, 90f, false)
					}
					lineTo(right, bottom)
				}
				drawPath(path = path, color = borderColor, style = strokeStyle)
			} else {
				val path = Path().apply {
					moveTo(left, top)
					lineTo(left, bottom - rBottom)
					if (rBottom > 0f) {
						arcTo(Rect(left, bottom - 2f * rBottom, left + 2f * rBottom, bottom), 180f, -90f, false)
					}
					lineTo(right - rBottom, bottom)
					if (rBottom > 0f) {
						arcTo(Rect(right - 2f * rBottom, bottom - 2f * rBottom, right, bottom), 90f, -90f, false)
					}
					lineTo(right, top)
				}
				drawPath(path = path, color = borderColor, style = strokeStyle)
			}
		}
	}
}

/**
 * Visual indent applied to fenced code lines so the text breathes from the
 * left border. Same first-line and rest-line indent — code blocks don't have a
 * hanging indent.
 *
 * The taller [ParagraphStyle.lineHeight] (relative to the font's natural ~1.2em
 * line height) plus [LineHeightStyle.Trim.None] keeps the extra space at the
 * top of the first line and the bottom of the last line, giving the text a
 * little breathing room from the top and bottom borders. Centered alignment
 * splits the extra equally so multi-line fences look symmetric. Middle lines
 * pick up a small amount of inter-line spacing as a side effect, which reads as
 * looser line-spacing — typical for code blocks.
 */
val CODE_FENCE_PARAGRAPH_STYLE: ParagraphStyle = ParagraphStyle(
	textIndent = TextIndent(firstLine = 12.sp, restLine = 12.sp),
	lineHeight = 1.5.em,
	lineHeightStyle = LineHeightStyle(
		alignment = LineHeightStyle.Alignment.Center,
		trim = LineHeightStyle.Trim.None,
	),
)
