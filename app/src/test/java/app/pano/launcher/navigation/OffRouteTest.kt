package app.pano.launcher.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OffRouteTest {
    @Test fun `yoldan uzak park edilen araç rotadan çıkmış sayılmaz`() {
        // Araçta görülen durum (02.01.2027): rota 128 m ötedeki yoldan başlıyordu.
        assertTrue(128.0 <= offRouteLimit(joined = false, startGapM = 128.0, accuracyM = 5f))
    }

    @Test fun `başka yöne gidilirse rota yine yenilenir`() {
        assertTrue(200.0 > offRouteLimit(joined = false, startGapM = 128.0, accuracyM = 5f))
    }

    @Test fun `rotaya girdikten sonra ve yol üstünde başlayınca sınır eskisi gibi`() {
        assertEquals(55.0, offRouteLimit(joined = true, startGapM = 128.0, accuracyM = 5f), 0.01)
        assertEquals(55.0, offRouteLimit(joined = false, startGapM = 3.0, accuracyM = 5f), 0.01)
    }

    @Test fun `başlangıç uzaklığı istenen konumdan ölçülür`() {
        val place = Place("x", "", 37.0, 27.0)
        fun route(origin: Pair<Double, Double>?) = Route(doubleArrayOf(37.0, 37.01), doubleArrayOf(27.0, 27.0), emptyList(), 1100.0, 60.0, place, origin = origin)
        assertEquals(111.0, route(37.001 to 27.0).startGapM, 2.0)
        assertEquals(0.0, route(null).startGapM, 0.0)
    }
}
