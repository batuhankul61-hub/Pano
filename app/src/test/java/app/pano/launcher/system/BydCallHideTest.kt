package app.pano.launcher.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BydCallHideTest {
    @Test fun `ayar varsayılan kapalı`() = assertFalse(app.pano.launcher.settings.StyleSettings().hideBydCall)

    @Test fun `yalnız BYD arama uygulamasının tek izni değişir`() {
        val c = BydCallHide.hide("abc", 42)
        assertEquals(2, Regex("appops set").findAll(c).count())
        assertEquals(2, Regex("appops set com\\.byd\\.bluetoothcall SYSTEM_ALERT_WINDOW (ignore|default)").findAll(c).count())
    }

    @Test fun `bekçi ayakta değilse gizlenmez`() {
        val c = BydCallHide.hide("abc", 42)
        assertTrue(c.indexOf("setsid") < c.indexOf("ignore"))
        assertTrue("echo bekci=var && cmd appops set com.byd.bluetoothcall SYSTEM_ALERT_WINDOW ignore" in c)
    }

    @Test fun `bekçi gövdesinde tek tırnak yok`() = assertEquals(2, BydCallHide.hide("abc", 42).count { it == '\'' })

    @Test fun `gizlendiği çıktıdan anlaşılır`() {
        assertTrue(BydCallHide.hiddenIn("bekci=var\nSYSTEM_ALERT_WINDOW: ignore; time=+5s ago"))
        assertFalse(BydCallHide.hiddenIn("bekci=var\nSYSTEM_ALERT_WINDOW: default; time=+5s ago"))
        assertFalse(BydCallHide.hiddenIn(""))
    }
}
