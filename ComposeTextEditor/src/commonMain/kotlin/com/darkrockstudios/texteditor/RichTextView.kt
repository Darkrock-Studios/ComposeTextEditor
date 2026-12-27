package com.darkrockstudios.texteditor

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.textSelectionRange
import androidx.compose.ui.unit.dp
import com.darkrockstudios.texteditor.clipboard.ClipboardEventsEffect
import com.darkrockstudios.texteditor.clipboard.PrimarySelectionEffect
import com.darkrockstudios.texteditor.contextmenu.ContextMenuActions
import com.darkrockstudios.texteditor.contextmenu.ContextMenuOpener
import com.darkrockstudios.texteditor.contextmenu.ContextMenuPlacement
import com.darkrockstudios.texteditor.contextmenu.ContextMenuStrings
import com.darkrockstudios.texteditor.contextmenu.TextEditorContextMenuProvider
import com.darkrockstudios.texteditor.contextmenu.TextEditorContextMenuState
import com.darkrockstudios.texteditor.input.LocalKeyBindings
import com.darkrockstudios.texteditor.input.TextEditorInputModifierElement
import com.darkrockstudios.texteditor.input.selectionAsTextRange
import com.darkrockstudios.texteditor.state.LendComposition
import com.darkrockstudios.texteditor.state.TextEditorState

/**
 * Read-only view of a [TextEditorState]'s content using the editor's full rendering pipeline
 * (text, span styles, rich spans). No surface, scrollbar, focus border, IME, gestures, or
 * cursor — height wraps to content. Useful for showing rich content in detail screens or list
 * cards without the editor chrome.
 *
 * When [isSelectable] is true, users can select text (mouse drag / double-click word /
 * triple-click line / long-press on touch), copy to the clipboard, select all, and open a
 * right-click "Copy / Select All" context menu. The copy and select-all shortcuts follow the
 * host platform: Ctrl+C / Ctrl+A on Windows and Linux, Cmd+C / Cmd+A on macOS and iOS. The
 * text cursor caret is still never drawn, only selection.
 *
 * The caller owns the [TextEditorState] and is responsible for seeding it with content
 * (e.g. via `rememberTextEditorState(initialText)` or `withMarkdown(...)`).
 *
 * @param onLinkClick Opens a [com.darkrockstudios.texteditor.richstyle.LinkSpanStyle]'s
 *   URL on a click or tap that lands and lifts on the link. Dragging a selection
 *   across a link does not open it. Pass `LocalUriHandler.current::openUri` to open
 *   links in the browser.
 * @param contextMenuStrings Localized labels for the context menu of a selectable view.
 */
@Composable
fun RichTextView(
	state: TextEditorState,
	modifier: Modifier = Modifier,
	contentPadding: PaddingValues = PaddingValues(0.dp),
	style: TextEditorStyle = rememberTextEditorStyle(),
	isSelectable: Boolean = false,
	onLinkClick: ((url: String) -> Unit)? = null,
	contextMenuStrings: ContextMenuStrings = ContextMenuStrings.Default,
) {
	LendComposition(state)
	PlatformAccessibilityBridge()
	val hasLinkClick = onLinkClick != null
	val currentOnLinkClick by rememberUpdatedState(onLinkClick)
	val linkClicks = if (isSelectable || hasLinkClick) {
		remember { LinkClicks.forReadOnly { currentOnLinkClick } }
	} else {
		null
	}
	val canvasPlacement = remember { CanvasPlacement() }
	val document = remember(state, hasLinkClick) {
		SemanticsDocument(state, canvasPlacement, if (hasLinkClick) { url -> currentOnLinkClick?.invoke(url) } else null)
	}

	// Sync density before RelayoutBlocksOnHeightChange starts (and keep observing it
	// snapshot-reactively), while only launching the block watcher when block spans exist.
	val hasBlockSpans = remember(state, state.revision) {
		state.richSpanManager.getAllRichSpans().any { it.style is com.darkrockstudios.texteditor.richstyle.BlockSpanStyle }
	}
	if (hasBlockSpans) {
		val density = LocalDensity.current
		DisposableEffect(state, density) {
			state.density = density
			onDispose {}
		}
		RelayoutBlocksOnHeightChange(state)
	}

	if (isSelectable) {
		val clipboard = LocalClipboard.current
		val focusRequester = remember { FocusRequester() }
		val interactionSource = remember { MutableInteractionSource() }
		val contextMenuState = remember { TextEditorContextMenuState() }
		val keyBindings = LocalKeyBindings.current
		val inputModifierElement = remember(state, clipboard, keyBindings) {
			TextEditorInputModifierElement(state, clipboard, enabled = false, keyBindings, inputRequester = null, singleLine = null)
		}
		val contextMenuActions = remember(state, clipboard) {
			ContextMenuActions(state, clipboard, state.scope, enabled = false)
		}
		val menuPlacement = remember(state, contextMenuState) { ContextMenuPlacement(state, contextMenuState) }
		ContextMenuOpener(state, menuPlacement)
		ClipboardEventsEffect(state)
		PrimarySelectionEffect(state)
		val textToolbar = LocalTextToolbar.current
		val nativeTextToolbar = LocalNativeTextToolbar.current
		val handles by rememberUpdatedState(style.handleShape.look)
		val touchToolbar = remember(state, textToolbar, nativeTextToolbar, contextMenuActions, menuPlacement) {
			TouchToolbar(
				state,
				textToolbar.takeIf { nativeTextToolbar },
				contextMenuActions,
				menuPlacement::showAtContent,
				handles = { handles },
			)
		}
		LaunchedEffect(touchToolbar) { touchToolbar.watch() }
		DisposableEffect(touchToolbar) { onDispose { touchToolbar.hide() } }

		TextEditorContextMenuProvider(
			menuState = contextMenuState,
			actions = contextMenuActions,
			strings = contextMenuStrings,
			enabled = false,
		) {
			val semantics = remember(document, contextMenuActions, focusRequester) {
				Modifier.viewSemantics(document) {
					textSelectionRange = state.selectionAsTextRange()
					selectionSemantics(state)
					clipboardActions(contextMenuActions)
					longPressOpensMenu(focusRequester, contextMenuActions)
					onClick { focusRequester.requestFocus(); true }
				}
			}
			RichTextViewBody(
				state = state,
				modifier = menuPlacement.modifier
					.then(modifier)
					.focusRequester(focusRequester)
					// A read-only view never raises a soft keyboard, and its focus exists
					// only to route copy/select-all shortcuts, so no tap ever suppresses it.
					.requestFocusOnPress(state, focusRequester, popupIsShowing = { false })
					.then(inputModifierElement)
					.focusable(enabled = true, interactionSource = interactionSource)
					.then(semantics),
				canvasPlacement = canvasPlacement,
				contentPadding = contentPadding,
				style = style,
				isSelectable = true,
				onContextMenuRequest = menuPlacement::showAtContent,
				linkClicks = linkClicks,
				touchToolbar = touchToolbar,
			)
		}
	} else {
		RichTextViewBody(
			state = state,
			modifier = modifier.then(remember(document) { Modifier.viewSemantics(document) {} }),
			canvasPlacement = canvasPlacement,
			contentPadding = contentPadding,
			style = style,
			isSelectable = false,
			onContextMenuRequest = null,
			linkClicks = linkClicks,
			touchToolbar = null,
		)
	}
}

@Composable
private fun RichTextViewBody(
	state: TextEditorState,
	modifier: Modifier,
	canvasPlacement: CanvasPlacement?,
	contentPadding: PaddingValues,
	style: TextEditorStyle,
	isSelectable: Boolean,
	onContextMenuRequest: ((Offset) -> Unit)?,
	linkClicks: LinkClicks?,
	touchToolbar: TouchToolbar?,
) {
	val density = LocalDensity.current
	val layoutDirection = LocalLayoutDirection.current
	val startPx = with(density) { contentPadding.calculateStartPadding(layoutDirection).toPx() }
	val endPx = with(density) { contentPadding.calculateEndPadding(layoutDirection).toPx() }
	val topPx = with(density) { contentPadding.calculateTopPadding().toPx() }
	val bottomPx = with(density) { contentPadding.calculateBottomPadding().toPx() }

	// The padding goes below the pointer input so presses in it still reach the text.
	val contentOrigin by rememberUpdatedState(
		with(density) {
			Offset(
				contentPadding.calculateLeftPadding(layoutDirection).roundToPx().toFloat(),
				contentPadding.calculateTopPadding().roundToPx().toFloat(),
			)
		}
	)
	val pointerModifier = if (isSelectable && linkClicks != null) {
		Modifier
			.textEditorPointerIcon(state, linkClicks, contentOrigin = { contentOrigin })
			.textEditorPointerInputHandling(
				state = state,
				onContextMenuRequest = onContextMenuRequest,
				hasCaret = false,
				tasks = null,
				links = linkClicks,
				contentOrigin = { contentOrigin },
				touchToolbar = touchToolbar,
				handles = style.handleShape.look,
			)
			.padding(contentPadding)
			.textMagnifier(state, style)
	} else if (linkClicks != null) {
		Modifier
			.textEditorPointerIcon(state, linkClicks, default = null, contentOrigin = { contentOrigin })
			.linkClickHandling(state, linkClicks, contentOrigin = { contentOrigin })
			.padding(contentPadding)
	} else {
		Modifier.padding(contentPadding)
	}

	val readOnlyLayout = remember(state) { ReadOnlyLayout(state) }
	Layout(
		modifier = modifier,
		content = {
			// The canvas: a box, so the handles' popups are placed from its content.
			Box(
				modifier = pointerModifier
					.let { base ->
						if (canvasPlacement != null || isSelectable) {
							base.onGloballyPositioned {
								canvasPlacement?.coordinates = it
								// The touch toolbar is placed in root coordinates, from the canvas's.
								if (isSelectable) state.canvasLayoutCoordinates = it
							}
						} else {
							base
						}
					}
					.fillMaxSize()
					.graphicsLayer { clip = false }
					.drawBehind {
						try {
							DrawEditorText(state, style, decorateLine = null)
						} catch (_: IllegalArgumentException) {
							// Mid-resize layout race; the next frame will recover, mirrors BasicTextEditor.
						}
						if (isSelectable) DrawSelection(state, style.selectionColorFor(state.hasFocus))
					}
			) {
				if (isSelectable) TouchHandlePopups(state, style.handleShape.look, style.effectiveHandleColor, touchToolbar)
			}
		},
	) { measurables, constraints ->
		val availableWidthPx = if (constraints.hasBoundedWidth) {
			constraints.maxWidth.toFloat()
		} else {
			constraints.minWidth.toFloat()
		}
		val contentWidthPx = (availableWidthPx - startPx - endPx).coerceAtLeast(0f)
		if (contentWidthPx > 0f) {
			readOnlyLayout.prepare(style, density, contentWidthPx)
		}
		val contentHeightPx = state.lineOffsets.lastOrNull()?.bandBottom ?: 0f
		val desiredHeight = kotlin.math.ceil(contentHeightPx + topPx + bottomPx).toInt().coerceAtLeast(0)
		val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
		val height = desiredHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
		val placeable = measurables.first().measure(Constraints.fixed(width, height))
		layout(width, height) {
			placeable.placeRelative(0, 0)
		}
	}
}

/**
 * One view's hold on the layout of [state], which every view showing it shares. A view
 * lays out only when its own inputs change or the rows are stale: one that answered
 * another view's layout with its own would have the two relayout each other forever.
 */
private class ReadOnlyLayout(private val state: TextEditorState) {
	private data class Inputs(val style: TextEditorStyle, val density: Density, val contentWidthPx: Float)

	private var applied: Inputs? = null

	fun prepare(style: TextEditorStyle, density: Density, contentWidthPx: Float) {
		val inputs = Inputs(style, density, contentWidthPx)
		if (inputs == applied && state.rowsAreCurrent) return
		applied = inputs
		state.prepareReadOnlyLayout(style, density, contentWidthPx)
	}
}

/**
 * A read-only view's text as a text view publishes it: the text, with its links, and
 * its layout. [more] adds what a selectable view offers.
 */
private fun Modifier.viewSemantics(
	document: SemanticsDocument,
	more: SemanticsPropertyReceiver.() -> Unit,
): Modifier = semantics {
	text = document.text()
	getTextLayoutResult { results -> document.addLayoutTo(results) }
	this[CharacterBoundsKey] = document
	more()
}
