package com.darkrockstudios.texteditor.input

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key

/**
 * The key's US QWERTY position: the native window names keys by scancode and says nothing
 * of the active layout, so on another layout a letter chord sits on the QWERTY key.
 */
actual val KeyEvent.layoutKey: Key
	get() = key
