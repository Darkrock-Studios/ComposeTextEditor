package com.darkrockstudios.texteditor.state

import kotlin.test.Test
import kotlin.test.assertEquals

/** Skia's ICU on Linux carries the CJK and Thai dictionaries, so words break as on Compose desktop. */
class WordBreaksLinuxTest {
	private fun words(text: String): List<String> =
		text.wordRuns().filter { it.isWord }.map { text.substring(it.start, it.end) }

	@Test
	fun cjkAndThaiBreakByDictionaryWord() {
		assertEquals(listOf("日本語", "を", "勉強", "し", "ます"), words("日本語を勉強します"))
		assertEquals(listOf("สวัสดี", "ครับ"), words("สวัสดีครับ"))
	}

	@Test
	fun latinWordsKeepTheirContractions() {
		assertEquals(listOf("don’t", "stop", "self", "aware"), words("don’t stop, self-aware"))
	}
}
