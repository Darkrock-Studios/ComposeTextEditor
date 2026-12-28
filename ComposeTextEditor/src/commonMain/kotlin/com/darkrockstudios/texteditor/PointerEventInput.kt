package com.darkrockstudios.texteditor

import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers

/**
 * The modifier keys held for this event. Compose's native macOS window leaves them out of
 * its pointer events, so there they come from the AppKit event.
 */
internal expect val PointerEvent.heldModifiers: PointerKeyboardModifiers

/**
 * The buttons pressed in this event. On macOS a Ctrl-click is a secondary click, which
 * Compose desktop reports as one and its native macOS window does not.
 */
internal expect val PointerEvent.heldButtons: PointerButtons
