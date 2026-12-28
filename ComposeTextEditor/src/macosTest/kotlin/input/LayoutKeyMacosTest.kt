package com.darkrockstudios.texteditor.input

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class LayoutKeyMacosTest {
	@Test
	fun aLatinLetterIsThatLettersKeyWhereverTheLayoutPutsIt() {
		assertEquals(Key.Z, layoutKey(Key.Y, "z"))
		assertEquals(Key.S, layoutKey(Key.Semicolon, "s"))
		assertEquals(Key.C, layoutKey(Key.C, "C"))
	}

	@Test
	fun anotherScriptsLetterKeepsTheQwertyName() {
		assertEquals(Key.C, layoutKey(Key.C, "с"))
		assertEquals(Key.V, layoutKey(Key.V, "ω"))
		assertEquals(Key.Semicolon, layoutKey(Key.Semicolon, "ж"))
	}

	@Test
	fun aLetterKeyTypingAnythingElseIsNoLetterKey() {
		assertNotEquals(Key.Z, layoutKey(Key.Z, "à"))
		assertEquals(Key.Semicolon, layoutKey(Key.Z, ";"))
		assertEquals(Key.Unknown, layoutKey(Key.Y, ""))
	}

	@Test
	fun punctuationFollowsTheLayoutAndDigitsStay() {
		assertEquals(Key.Backslash, layoutKey(Key.RightBracket, "\\"))
		assertEquals(Key.One, layoutKey(Key.One, "&"))
	}

	@Test
	fun aKeyThatTypesNothingPrintableKeepsItsName() {
		assertEquals(Key.Backspace, layoutKey(Key.Backspace, "\u007F"))
		assertEquals(Key.Enter, layoutKey(Key.Enter, "\r"))
		assertEquals(Key.F5, layoutKey(Key.F5, "\uF708"))
	}
}
