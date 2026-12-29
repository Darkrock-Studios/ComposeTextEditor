package com.darkrockstudios.texteditor.input

import androidx.compose.runtime.Composable
import com.darkrockstudios.texteditor.state.TextEditorState

/** Nothing to capture: an input session finds its window when it starts ([AppKitInputSession]). */
@Suppress("UNUSED_PARAMETER")
@Composable
actual fun CaptureViewForIme(state: TextEditorState, editorToken: Any) = Unit
