package com.darkrockstudios.texteditor.scrollbar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.darkrockstudios.texteditor.state.TextEditorScrollState

@Composable
actual fun TextEditorScrollbar(
	modifier: Modifier,
	scrollState: TextEditorScrollState,
	content: @Composable (modifier: Modifier) -> Unit
) = EditorWithVerticalScrollbar(modifier, scrollState, showScrollbar = true, content)

@Composable
internal actual fun EditorVerticalScrollbarContainer(
	modifier: Modifier,
	scrollState: TextEditorScrollState,
	showScrollbar: Boolean,
	content: @Composable (modifier: Modifier) -> Unit,
) = EditorWithVerticalScrollbar(modifier, scrollState, showScrollbar = showScrollbar, content)

@Composable
internal actual fun EditorHorizontalScrollbar(scrollState: TextEditorScrollState, modifier: Modifier) =
	EditorHorizontalScrollbarBar(scrollState, modifier)
