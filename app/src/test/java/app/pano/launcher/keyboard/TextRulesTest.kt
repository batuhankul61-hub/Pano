package app.pano.launcher.keyboard

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextRulesTest {
    @Test fun `yazilan kelime`() {
        assertEquals("mer", TextRules.currentWord("selam mer", ""))
        assertEquals("", TextRules.currentWord("selam ", ""))
        assertEquals("", TextRules.currentWord("mer", "haba"))
        assertEquals("", TextRules.currentWord("İstanbul'a", ""))
        assertEquals("", TextRules.currentWord("www.goo", ""))
        assertEquals("ev", TextRules.currentWord("(ev", " "))
    }

    @Test fun `imlec bosluktan gezer`() {
        assertEquals(3, TextRules.cursorTarget("merhaba", 5, -2))
        assertEquals(0, TextRules.cursorTarget("merhaba", 5, -20))
        assertEquals(7, TextRules.cursorTarget("merhaba", 5, 20))
        assertEquals(3, TextRules.cursorTarget("a😀b", 1, 1))
        assertEquals(1, TextRules.cursorTarget("a😀b", 3, -1))
    }

    @Test fun `bosluk`() {
        assertFalse(TextRules.needsSpace(""))
        assertFalse(TextRules.needsSpace("a "))
        assertFalse(TextRules.needsSpace("("))
        assertTrue(TextRules.needsSpace("ev"))
        assertTrue(TextRules.needsSpace("ev,"))
        assertTrue(TextRules.hugsWord("?"))
        assertFalse(TextRules.hugsWord("("))
    }

    @Test fun `buyuk harf`() {
        assertEquals("İyi", TextRules.styled("iyi", Shift.Once))
        assertEquals("IŞIK", TextRules.styled("ışık", Shift.Lock))
        assertEquals("İzmir", TextRules.styled("İzmir", Shift.Off))
        assertEquals("Merhaba", TextRules.styledLike("merhaba", "M"))
        assertEquals("MERHABA", TextRules.styledLike("merhaba", "MER"))
    }

    @Test fun `parola alaninda kelime aranmaz`() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(TextRules.usesWords(text))
        assertTrue(TextRules.usesWords(text or InputType.TYPE_TEXT_VARIATION_URI))
        listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
            .forEach { assertFalse(TextRules.usesWords(text or it)) }
        assertFalse(TextRules.usesWords(InputType.TYPE_CLASS_NUMBER))
        assertTrue(TextRules.usesWords(text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS))
    }
}
