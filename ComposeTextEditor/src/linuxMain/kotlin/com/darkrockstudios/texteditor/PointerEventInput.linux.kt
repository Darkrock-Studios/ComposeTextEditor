package com.darkrockstudios.texteditor

import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers

internal actual val PointerEvent.heldModifiers: PointerKeyboardModifiers get() = keyboardModifiers

internal actual val PointerEvent.heldButtons: PointerButtons get() = buttons
