@file:OptIn(ExperimentalComposeUiApi::class)

package clipboard

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.darkrockstudios.texteditor.clipboard.ClipboardHelper
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClipboardHelperLinuxTest {
	private val clipboard = object : Clipboard {
		var entry: ClipEntry? = null
		var refusesWrites = false
		override suspend fun getClipEntry(): ClipEntry? = entry
		override suspend fun setClipEntry(clipEntry: ClipEntry?) {
			check(!refusesWrites)
			entry = clipEntry
		}

		override val nativeClipboard: NativeClipboard get() = error("not used")
	}

	private val bold = buildAnnotatedString {
		append("plain ")
		withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("bold") }
	}

	@Test
	fun aCopyPastesBackStyledWithItsCopyId() = runTest {
		assertTrue(ClipboardHelper.setText(clipboard, bold, copyId = 42L))

		assertEquals("plain bold", clipboard.entry?.getPlainText())
		assertEquals(bold, ClipboardHelper.getText(clipboard))
		assertEquals(42L, ClipboardHelper.readCopyId(clipboard))
	}

	@Test
	fun anotherAppsTextReplacesTheCopy() = runTest {
		ClipboardHelper.setText(clipboard, bold, copyId = 42L)
		clipboard.entry = ClipEntry.withPlainText("from elsewhere")

		assertEquals("from elsewhere", ClipboardHelper.getText(clipboard)?.text)
		assertNull(ClipboardHelper.readCopyId(clipboard))
	}

	@Test
	fun aRefusedCopyIsReportedAndLeavesTheLastOne() = runTest {
		ClipboardHelper.setText(clipboard, bold, copyId = 42L)
		clipboard.refusesWrites = true

		assertFalse(ClipboardHelper.setText(clipboard, AnnotatedString("other"), copyId = 43L))
		assertEquals(42L, ClipboardHelper.readCopyId(clipboard))
	}

	@Test
	fun anEmptyClipboardPastesNothing() = runTest {
		clipboard.entry = null

		assertNull(ClipboardHelper.getText(clipboard))
		assertNull(ClipboardHelper.getPlainText(clipboard))
	}
}
