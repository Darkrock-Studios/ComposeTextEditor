package com.darkrockstudios.texteditor.input

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/** The native window sends text with no input session as key downs with no key. */
internal actual fun KeyEvent.isCharacterInputCandidate(): Boolean =
	type == KeyEventType.KeyDown && key == Key.Unknown
