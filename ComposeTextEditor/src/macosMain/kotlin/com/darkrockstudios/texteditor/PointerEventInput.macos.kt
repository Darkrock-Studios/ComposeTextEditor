package com.darkrockstudios.texteditor

import androidx.compose.ui.appkit.appkitEventOrNull
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import platform.AppKit.NSEventModifierFlagCommand
import platform.AppKit.NSEventModifierFlagControl
import platform.AppKit.NSEventModifierFlagOption
import platform.AppKit.NSEventModifierFlagShift

internal actual val PointerEvent.heldModifiers: PointerKeyboardModifiers
	get() {
		// A synthetic event (a move after layout, a test's) carries no AppKit one.
		val flags = appkitEventOrNull?.modifierFlags ?: return keyboardModifiers
		return PointerKeyboardModifiers(
			isCtrlPressed = flags and NSEventModifierFlagControl != 0UL,
			isMetaPressed = flags and NSEventModifierFlagCommand != 0UL,
			isAltPressed = flags and NSEventModifierFlagOption != 0UL,
			isShiftPressed = flags and NSEventModifierFlagShift != 0UL,
		)
	}

internal actual val PointerEvent.heldButtons: PointerButtons
	get() = if (buttons.isPrimaryPressed && heldModifiers.isCtrlPressed) PointerButtons(isSecondaryPressed = true) else buttons
