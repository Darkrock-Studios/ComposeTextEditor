package com.darkrockstudios.texteditor.input

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import platform.AppKit.NSEventModifierFlagCommand
import platform.AppKit.NSEventModifierFlagNumericPad

/**
 * AppKit names a key by its position, so the key is what the active layout types on it,
 * with Cmd where that is held: a layout such as "Dvorak - QWERTY ⌘" types another then.
 */
actual val KeyEvent.layoutKey: Key
	get() {
		val event = appKitEvent ?: return key
		// The arrow keys carry the flag too.
		if (event.modifierFlags and NSEventModifierFlagNumericPad != 0UL) return key
		val typed = event.charactersByApplyingModifiers(event.modifierFlags and NSEventModifierFlagCommand)
		return if (typed == null) key else layoutKey(key, typed)
	}

/**
 * The key a chord on [position] is matched on when the layout [typed] this there: the rule
 * the web shares ([keyTyping]), with punctuation following the layout too, as AWT names it
 * on desktop. A letter key that types nothing is a dead key, no letter key.
 */
internal fun layoutKey(position: Key, typed: String): Key {
	val character = typed.firstOrNull() ?: return if (position.isLetterKey()) Key.Unknown else position
	return PUNCTUATION_KEYS[character] ?: keyTyping(character.code, position)
}

private val PUNCTUATION_KEYS = mapOf(
	'\\' to Key.Backslash,
	'/' to Key.Slash,
	',' to Key.Comma,
	'.' to Key.Period,
	';' to Key.Semicolon,
	'\'' to Key.Apostrophe,
	'[' to Key.LeftBracket,
	']' to Key.RightBracket,
	'-' to Key.Minus,
	'=' to Key.Equals,
	'`' to Key.Grave,
)
