package com.darkrockstudios.texteditor.input

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint

internal actual fun KeyEvent.isCharacterInputCandidate(): Boolean =
	type == KeyEventType.KeyDown && utf16CodePoint !in APPKIT_FUNCTION_KEYS
