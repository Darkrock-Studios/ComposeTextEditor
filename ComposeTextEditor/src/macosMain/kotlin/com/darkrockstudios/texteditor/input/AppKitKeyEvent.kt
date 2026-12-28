package com.darkrockstudios.texteditor.input

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import platform.AppKit.NSApp
import platform.AppKit.NSEvent
import platform.AppKit.NSEventTypeKeyDown
import platform.AppKit.NSEventTypeKeyUp
import platform.AppKit.currentEvent

/**
 * The AppKit event behind this one, which Compose keeps to itself: the event the
 * application is dispatching. Null for an event no key press made, as a test's.
 */
internal val KeyEvent.appKitEvent: NSEvent?
	get() = NSApp?.currentEvent?.takeIf {
		(it.type == NSEventTypeKeyDown || it.type == NSEventTypeKeyUp) && it.keyCode.toLong() == key.keyCode
	}

/** AppKit reserves these for the arrow, function and navigation keys; the last is the Apple logo, a character. */
internal val APPKIT_FUNCTION_KEYS = 0xF700..0xF8FE
