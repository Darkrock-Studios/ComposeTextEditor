package clipboard

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.darkrockstudios.texteditor.RichTextStyles
import com.darkrockstudios.texteditor.clipboard.readPlain
import com.darkrockstudios.texteditor.clipboard.readStyled
import com.darkrockstudios.texteditor.clipboard.writeStyled
import com.darkrockstudios.texteditor.html.toHtml
import platform.AppKit.NSPasteboard
import platform.AppKit.NSPasteboardItem
import platform.AppKit.NSPasteboardTypeHTML
import platform.AppKit.NSPasteboardTypeString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Reads and writes of a real `NSPasteboard`, a private one that leaves the user's alone. */
class ClipboardHelperMacosTest {
	private val pasteboard = NSPasteboard.pasteboardWithUniqueName()
	private val styles = RichTextStyles.DEFAULT

	private val bold = buildAnnotatedString {
		append("plain ")
		withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("bold") }
	}

	@AfterTest
	fun releasePasteboard() {
		pasteboard.releaseGlobally()
	}

	private fun item(html: String?, text: String?) = NSPasteboardItem().apply {
		text?.let { setString(it, forType = NSPasteboardTypeString) }
		html?.let { setString(it, forType = NSPasteboardTypeHTML) }
	}

	private fun offer(vararg items: NSPasteboardItem) {
		pasteboard.clearContents()
		assertTrue(pasteboard.writeObjects(items.toList()))
	}

	@Test
	fun aCopyOffersMarkupBesideItsTextInOneItem() {
		assertTrue(pasteboard.writeStyled(bold.text, bold.toHtml(styles)))

		assertEquals(1, pasteboard.pasteboardItems?.size)
		assertEquals("plain bold", pasteboard.stringForType(NSPasteboardTypeString))
		assertEquals(bold.toHtml(styles), pasteboard.stringForType(NSPasteboardTypeHTML))
	}

	@Test
	fun aCopyPastesBackBoldWithItsCopyId() {
		pasteboard.writeStyled(bold.text, bold.toHtml(styles), copyId = 42L)

		val paste = pasteboard.readStyled(styles)

		val text = assertNotNull(paste.text)
		assertEquals("plain bold", text.text)
		assertTrue(text.spanStyles.any { it.item.fontWeight == FontWeight.Bold && it.start == 6 && it.end == 10 })
		assertEquals(42L, paste.copyId)
	}

	@Test
	fun anotherAppsMarkupIsPreferredAndHasNoCopyId() {
		val markup = "<ul><li>one <b>two</b></li></ul>"
		offer(item(html = markup, text = "one two"))

		val paste = pasteboard.readStyled(styles)

		assertTrue(assertNotNull(paste.text).spanStyles.any { it.item.fontWeight == FontWeight.Bold })
		assertEquals(markup, paste.html)
		assertNull(paste.copyId)
	}

	@Test
	fun aPlainPasteTakesTheSourcesTextAndFallsBackToItsMarkup() {
		offer(item(html = "<p>Rendered <b>markup</b></p>", text = "the source's own text"))
		assertEquals("the source's own text", pasteboard.readPlain())

		offer(item(html = "<p>only <b>markup</b></p>", text = null))
		assertEquals("only markup", pasteboard.readPlain())
	}

	@Test
	fun severalItemsPasteOnePerLine() {
		offer(item(html = null, text = "first"), item(html = null, text = "second"))

		assertEquals("first\nsecond", pasteboard.readStyled(styles).text?.text)
		assertEquals("first\nsecond", pasteboard.readPlain())
	}

	@Test
	fun anEmptyPasteboardPastesNothing() {
		pasteboard.clearContents()

		assertNull(pasteboard.readStyled(styles).text)
		assertNull(pasteboard.readPlain())
	}
}
