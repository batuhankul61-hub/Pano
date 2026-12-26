package app.pano.launcher.navigation

import app.pano.launcher.settings.StyleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ClusterNavTest {
    private val place = Place("Hedef", "", 41.0, 29.0)
    private fun route(type: Int) = Route(
        doubleArrayOf(41.0, 41.01), doubleArrayOf(29.0, 29.01),
        listOf(RouteManeuver(type, "Sağa dönün", null, null, "Atatürk Caddesi", 0)), 1400.0, 300.0, place,
    )
    private fun note(maneuver: String, distance: String?) = NavInstruction(maneuver, distance, "Moda Cd.", null, null, "com.waze", 0)

    @Test fun `varsayılan kapalı`() = assertFalse(StyleSettings().clusterGuidance)

    @Test fun `yalnızca süren rota gönderilir`() {
        val s = NavSession(place, NavPhase.Active, route(10), progress = NavProgress(0, 300.0, 1400.0, 290.0))
        val e = ClusterNav.extras(ClusterNav.fromSession(s)!!)
        assertEquals(0, e["TYPE"])
        assertEquals(3, e["NEW_ICON"])
        assertEquals(300, e["SEG_REMAIN_DIS"])
        assertEquals("Atatürk Caddesi", e["NEXT_ROAD_NAME"])
        assertEquals("5 dk", e["ROUTE_REMAIN_TIME_AUTO"])
        assertNull(ClusterNav.fromSession(s.copy(phase = NavPhase.Preview)))
        assertNull(ClusterNav.fromSession(s.copy(phase = NavPhase.Arrived)))
    }

    @Test fun `bildirimden yön`() {
        assertEquals(3, ClusterNav.iconOf("Sağa dönün"))
        assertEquals(2, ClusterNav.iconOf("Turn left"))
        assertEquals(5, ClusterNav.iconOf("Hafif sağa dönün"))
        assertEquals(8, ClusterNav.iconOf("U dönüşü yapın"))
        assertEquals(11, ClusterNav.iconOf("Dönel kavşaktan 2. çıkış"))
        assertEquals("anlaşılmayan yön ok göstermez", 0, ClusterNav.iconOf("Moda Caddesi"))
        assertNull("mesafesiz bildirim gönderilmez", ClusterNav.fromNotification(note("Sağa dönün", null)))
        val e = ClusterNav.extras(ClusterNav.fromNotification(note("Sağa dönün", "1,2 km"))!!)
        assertEquals(1200, e["SEG_REMAIN_DIS"])
        assertFalse("bilinmeyen kalan yol uydurulmaz", "ROUTE_REMAIN_DIS_AUTO" in e)
    }
}
