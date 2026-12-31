package app.pano.launcher.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardModelTest {
    @Test fun `her sayfa ayni olcude`() = KeyPage.entries.forEach { p ->
        assertEquals(p.name, listOf(12, 11, 9), KeyboardModel.rows(p).map { it.length })
    }

    @Test fun `turkce alfabe ve q w x tam, tekrar yok`() {
        val all = KeyboardModel.rows(KeyPage.Letters).joinToString("")
        assertEquals("abcçdefgğhıijklmnoöpqrsştuüvwxyz".toSet(), all.toSet())
        KeyPage.entries.map { KeyboardModel.rows(it).joinToString("") }.forEach { assertEquals(it.length, it.toSet().size) }
    }

    @Test fun `buyuk harf turkce`() {
        assertEquals("İ", KeyboardModel.shown('i', Shift.Once))
        assertEquals("I", KeyboardModel.shown('ı', Shift.Lock))
        assertEquals("ğ", KeyboardModel.shown('ğ', Shift.Off))
    }

    @Test fun `iki hizli dokunma kilitler`() {
        assertEquals(Shift.Once, KeyboardModel.nextShift(Shift.Off, false))
        assertEquals(Shift.Lock, KeyboardModel.nextShift(Shift.Once, true))
        assertEquals(Shift.Off, KeyboardModel.nextShift(Shift.Once, false))
        assertEquals(Shift.Off, KeyboardModel.nextShift(Shift.Lock, true))
    }

    @Test fun `alana gore tuslar`() {
        assertEquals(KeyPage.Symbols, KeyboardModel.firstPage(InputType.TYPE_CLASS_NUMBER))
        assertEquals(KeyPage.Letters, KeyboardModel.firstPage(InputType.TYPE_CLASS_TEXT))
        assertEquals('@', KeyboardModel.leftOfSpace(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertEquals('/', KeyboardModel.leftOfSpace(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI))
        assertEquals(',', KeyboardModel.leftOfSpace(InputType.TYPE_CLASS_NUMBER))
        assertTrue(KeyboardModel.rows(KeyPage.Symbols).any { '@' in it })
    }

    @Test fun `onay tusu`() {
        assertEquals(EnterKind.Search, KeyboardModel.enter(EditorInfo.IME_ACTION_SEARCH))
        assertEquals(EnterKind.NewLine, KeyboardModel.enter(EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_ENTER_ACTION))
        assertEquals(EnterKind.NewLine, KeyboardModel.enter(EditorInfo.IME_ACTION_UNSPECIFIED))
    }
}
