package com.darkrockstudios.texteditor.scrollbar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.darkrockstudios.texteditor.state.TextEditorScrollState

/**
 * Wraps editor [content] with a platform-appropriate vertical scrollbar driven by
 * [scrollState]. The platform implementation draws a scrollbar where the host
 * conventionally expects one (e.g. desktop) and passes a [Modifier] to [content]
 * so it can reserve room for it.
 *
 * @param modifier Applied to the scrollbar container.
 * @param scrollState Scroll position the scrollbar reflects and controls.
 * @param content The editor, receiving a [Modifier] to apply to its root.
 */
@Composable
expect fun TextEditorScrollbar(
    modifier: Modifier = Modifier,
    scrollState: TextEditorScrollState,
    content: @Composable (modifier: Modifier) -> Unit,
)
/**
 * Internal wrapper keeping [content] at a single composition slot while toggling whether
 * the vertical scrollbar is shown (so transitioning between bounded and unbounded scroll
 * modes does not detach the editor's focus/input nodes).
 */
@Composable
internal expect fun EditorVerticalScrollbarContainer(
	modifier: Modifier = Modifier,
	scrollState: TextEditorScrollState,
	showScrollbar: Boolean = true,
	content: @Composable (modifier: Modifier) -> Unit,
)

/**
 * The platform's sideways scrollbar for [scrollState], laid over the bottom edge of
 * the text: Compose's own on desktop, native macOS and the web, a display-only thumb that
 * takes no room on Android and iOS ([HorizontalScrollIndicator]).
 */
@Composable
internal expect fun EditorHorizontalScrollbar(scrollState: TextEditorScrollState, modifier: Modifier)
