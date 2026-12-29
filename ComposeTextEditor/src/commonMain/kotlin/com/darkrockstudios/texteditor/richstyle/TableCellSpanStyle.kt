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
import androidx.compose.ui.text.style.TextAlign
import com.darkrockstudios.texteditor.LineWrap
import com.darkrockstudios.texteditor.LineBox
import com.darkrockstudios.texteditor.TableCellPlace
import com.darkrockstudios.texteditor.state.TextEditorState

/** The most columns a table can have. */
const val MAX_TABLE_COLUMNS: Int = 16

/** How a table column's cells align their text, as a GFM delimiter row writes it. */
enum class TableAlignment {
	/** `---`: the reading direction's start. */
	NONE,

	/** `:--` */
	LEFT,

	/** `:-:` */
	CENTER,

	/** `--:` */
	RIGHT,
}

/**
 * Marks a line as one cell of a table: the cell in [column] of its table row, its text
 * aligned by [alignment]. A table is a run of consecutive cell lines in row-major
 * order: a cell starts a table row when the line before it is no cell or holds a cell
 * of the same or a later column, and continues the row otherwise. The row's cells sit
 * side by side, and the table's first row is its header. Which table row a cell is in,
 * whether it is the header, and how many columns its table has are derived when the
 * document is laid out, as list numerals are, never stored; see `docs/design/tables.md`.
 *
 * Instances are per column and alignment singletons ([of]); block detection compares
 * span styles by identity.
 */
class TableCellSpanStyle private constructor(
	val column: Int,
	val alignment: TableAlignment,
) : RichSpanStyle {
	override val stickyAtStart: Boolean get() = true

	override val inlineOnly: Boolean get() = true

	/** The cell's background fill, behind the text, from the cell's first row over its whole box. */
	override fun DrawScope.drawBackground(
		layoutResult: TextLayoutResult,
		lineWrap: LineWrap,
		textRange: TextRange,
		state: TextEditorState,
	) {
		val box = lineWrap.box ?: return
		val cell = lineWrap.tableCell ?: return
		if (lineWrap.virtualLineIndex != 0) return
		val fill = if (cell.isHeader) {
			if (state.tableHeaderBackgroundColor.isSpecified) state.tableHeaderBackgroundColor else Color.Gray.copy(alpha = 0.18f)
		} else {
			if (state.tableCellBackgroundColor.isSpecified) state.tableCellBackgroundColor else return
		}
		if (fill.alpha <= 0f) return
		val origin = box.topLeftIn(lineWrap)
		val stroke = if (state.tableBorderColor.isSpecified && state.tableBorderColor.alpha <= 0f) {
			0f
		} else state.tableBorderWidth.toPx()
		val radiusPx = box.tableOuterRadius(cell, state.tableCornerRadius.toPx(), stroke)
		val topLeftR = if (cell.isHeader && box.startsBand) radiusPx else 0f
		val topRightR = if (cell.isHeader && box.endsBand) radiusPx else 0f
		val bottomRightR = if (cell.isLastRow && box.endsBand) radiusPx else 0f
		val bottomLeftR = if (cell.isLastRow && box.startsBand) radiusPx else 0f
		if (topLeftR <= 0f && topRightR <= 0f && bottomRightR <= 0f && bottomLeftR <= 0f) {
			drawRect(fill, topLeft = origin, size = Size(box.width, box.height))
		} else {
			val path = Path().apply {
				addRoundRect(
					RoundRect(
						rect = Rect(origin.x, origin.y, origin.x + box.width, origin.y + box.height),
						topLeft = CornerRadius(topLeftR),
						topRight = CornerRadius(topRightR),
						bottomRight = CornerRadius(bottomRightR),
						bottomLeft = CornerRadius(bottomLeftR),
					)
				)
			}
			drawPath(path = path, color = fill)
		}
	}

	/**
	 * The cell's borders, from its first row: its top and left edges, its right edge when
	 * it ends its row and its bottom edge in the table's last row, so each line is drawn once.
	 */
	override fun DrawScope.drawCustomStyle(
		layoutResult: TextLayoutResult,
		lineWrap: LineWrap,
		textRange: TextRange,
		state: TextEditorState,
	) {
		val box = lineWrap.box ?: return
		val cell = lineWrap.tableCell ?: return
		if (lineWrap.virtualLineIndex != 0) return
		val stroke = state.tableBorderWidth.toPx()
		if (stroke <= 0f) return
		val color = if (state.tableBorderColor.isSpecified) state.tableBorderColor else Color.Gray.copy(alpha = 0.55f)
		if (color.alpha <= 0f) return
		val origin = box.topLeftIn(lineWrap)
		val radiusPx = box.tableOuterRadius(cell, state.tableCornerRadius.toPx(), stroke)
		val topLeftR = if (cell.isHeader && box.startsBand) radiusPx else 0f
		val topRightR = if (cell.isHeader && box.endsBand) radiusPx else 0f
		val bottomRightR = if (cell.isLastRow && box.endsBand) radiusPx else 0f
		val bottomLeftR = if (cell.isLastRow && box.startsBand) radiusPx else 0f

		if (topLeftR <= 0f && topRightR <= 0f && bottomRightR <= 0f && bottomLeftR <= 0f) {
			drawRect(color, origin, Size(box.width, stroke))
			drawRect(color, origin, Size(stroke, box.height))
			if (box.endsBand) drawRect(color, Offset(origin.x + box.width - stroke, origin.y), Size(stroke, box.height))
			if (cell.isLastRow) drawRect(color, Offset(origin.x, origin.y + box.height - stroke), Size(box.width, stroke))
		} else {
			val half = stroke / 2f
			val left = origin.x
			val top = origin.y
			val right = origin.x + box.width
			val bottom = origin.y + box.height
			val rTL = (topLeftR - half).coerceAtLeast(0f)
			val rTR = (topRightR - half).coerceAtLeast(0f)
			val rBR = (bottomRightR - half).coerceAtLeast(0f)
			val rBL = (bottomLeftR - half).coerceAtLeast(0f)
			val strokeStyle = Stroke(width = stroke)

			// Top edge
			val topStart = left + if (rTL > 0f) half + rTL else 0f
			val topEnd = right - if (rTR > 0f) half + rTR else 0f
			if (topEnd > topStart) {
				drawRect(color, Offset(topStart, top), Size(topEnd - topStart, stroke))
			}
			// Left edge
			val leftStart = top + if (rTL > 0f) half + rTL else 0f
			val leftEnd = bottom - if (rBL > 0f) half + rBL else 0f
			if (leftEnd > leftStart) {
				drawRect(color, Offset(left, leftStart), Size(stroke, leftEnd - leftStart))
			}
			// Right edge (only on last column)
			if (box.endsBand) {
				val rightStart = top + if (rTR > 0f) half + rTR else 0f
				val rightEnd = bottom - if (rBR > 0f) half + rBR else 0f
				if (rightEnd > rightStart) {
					drawRect(color, Offset(right - stroke, rightStart), Size(stroke, rightEnd - rightStart))
				}
			}
			// Bottom edge (only on last row)
			if (cell.isLastRow) {
				val bottomStart = left + if (rBL > 0f) half + rBL else 0f
				val bottomEnd = right - if (rBR > 0f) half + rBR else 0f
				if (bottomEnd > bottomStart) {
					drawRect(color, Offset(bottomStart, bottom - stroke), Size(bottomEnd - bottomStart, stroke))
				}
			}

			// Outer corner arcs
			if (rTL > 0f) {
				val cx = left + half
				val cy = top + half
				drawPath(
					Path().apply { arcTo(Rect(cx, cy, cx + 2f * rTL, cy + 2f * rTL), 180f, 90f, true) },
					color = color,
					style = strokeStyle,
				)
			}
			if (rTR > 0f) {
				val cx = right - half - 2f * rTR
				val cy = top + half
				drawPath(
					Path().apply { arcTo(Rect(cx, cy, cx + 2f * rTR, cy + 2f * rTR), 270f, 90f, true) },
					color = color,
					style = strokeStyle,
				)
			}
			if (rBR > 0f) {
				val cx = right - half - 2f * rBR
				val cy = bottom - half - 2f * rBR
				drawPath(
					Path().apply { arcTo(Rect(cx, cy, cx + 2f * rBR, cy + 2f * rBR), 0f, 90f, true) },
					color = color,
					style = strokeStyle,
				)
			}
			if (rBL > 0f) {
				val cx = left + half
				val cy = bottom - half - 2f * rBL
				drawPath(
					Path().apply { arcTo(Rect(cx, cy, cx + 2f * rBL, cy + 2f * rBL), 90f, 90f, true) },
					color = color,
					style = strokeStyle,
				)
			}
		}
	}

	override fun toString(): String = "TableCellSpanStyle(column=$column, alignment=$alignment)"

	companion object {
		private val CELLS: List<List<TableCellSpanStyle>> = List(MAX_TABLE_COLUMNS) { column ->
			TableAlignment.entries.map { TableCellSpanStyle(column, it) }
		}

		/** The singleton for [column], 0 until [MAX_TABLE_COLUMNS], and [alignment]. */
		fun of(column: Int, alignment: TableAlignment = TableAlignment.NONE): TableCellSpanStyle {
			require(column in 0 until MAX_TABLE_COLUMNS) { "A cell's column is 0 until $MAX_TABLE_COLUMNS, was $column" }
			return CELLS[column][alignment.ordinal]
		}

		/** Every cell style, column by column. */
		internal val ALL: List<TableCellSpanStyle> = CELLS.flatten()
	}
}

/** The box's top left in the coordinates [row]'s spans draw in, which start at the row's offset. */
private fun LineBox.topLeftIn(row: LineWrap): Offset = Offset(left - row.offset.x, top - row.offset.y)

/** The paragraph style a cell aligned by [alignment] carries: the alignment and nothing else. */
fun tableCellParagraphStyle(alignment: TableAlignment): ParagraphStyle = TABLE_CELL_PARAGRAPH_STYLES[alignment.ordinal]

private val TABLE_CELL_PARAGRAPH_STYLES: List<ParagraphStyle> = TableAlignment.entries.map {
	ParagraphStyle(
		textAlign = when (it) {
			TableAlignment.NONE -> TextAlign.Start
			TableAlignment.LEFT -> TextAlign.Left
			TableAlignment.CENTER -> TextAlign.Center
			TableAlignment.RIGHT -> TextAlign.Right
		}
	)
}

/** Keep the fill and the inset stroke concentric even when a single corner spans an edge. */
internal fun LineBox.tableOuterRadius(cell: TableCellPlace, requested: Float, stroke: Float): Float {
	val half = stroke.coerceAtLeast(0f) / 2f
	val limitX = if (startsBand && endsBand) width / 2f else width - half
	val limitY = if (cell.isHeader && cell.isLastRow) height / 2f else height - half
	return minOf(requested, limitX, limitY).coerceAtLeast(0f)
}
