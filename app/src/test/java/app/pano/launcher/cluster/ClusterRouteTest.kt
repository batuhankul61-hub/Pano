package app.pano.launcher.cluster

import app.pano.launcher.cluster.ClusterMap.Phase
import app.pano.launcher.cluster.ClusterRoute.Action
import app.pano.launcher.cluster.ClusterRoute.Route
import app.pano.launcher.navigation.NavPhase
import org.junit.Assert.assertEquals
import org.junit.Test

class ClusterRouteTest {
    private val rule = ClusterRoute.Rule()
    private fun next(route: Route, map: Phase, on: Boolean = true, ours: Boolean = true) = rule.next(on, route, map, ours)

    @Test fun `rota başlayınca açar, bitince kapatır`() {
        assertEquals(Action.None, next(Route.None, Phase.Off))
        assertEquals(Action.None, next(Route.Choosing, Phase.Off))
        assertEquals(Action.Open, next(Route.Active, Phase.Off))
        for (p in listOf(Phase.Waiting, Phase.Connecting, Phase.Opening, Phase.Shown)) assertEquals(Action.None, next(Route.Active, p))
        assertEquals(Action.Close, next(Route.None, Phase.Shown))
        assertEquals("bir kez kapatır", Action.None, next(Route.None, Phase.Closing))
        assertEquals("sonraki rotada yine açar", Action.Open, next(Route.Active, Phase.Off))
    }

    @Test fun `kapatılan harita aynı rotada geri gelmez`() {
        next(Route.Active, Phase.Off)
        next(Route.Active, Phase.Shown)
        assertEquals(Action.None, next(Route.Active, Phase.Closing))
        assertEquals(Action.None, next(Route.Active, Phase.Off))
        assertEquals(Action.None, next(Route.None, Phase.Off))
    }

    @Test fun `elle açılan haritaya dokunmaz`() {
        assertEquals(Action.None, next(Route.Active, Phase.Shown, ours = false))
        assertEquals(Action.None, next(Route.None, Phase.Shown, ours = false))
    }

    @Test fun `yeniden denemede bir an kapalı görünse de rota bitince kapatır`() {
        assertEquals(Action.Open, next(Route.Active, Phase.Off))
        assertEquals(Action.None, next(Route.Active, Phase.Off))
        assertEquals(Action.None, next(Route.Active, Phase.Waiting))
        assertEquals(Action.Close, next(Route.None, Phase.Waiting))
    }

    @Test fun `yeni hedef seçerken harita kalır`() {
        next(Route.Active, Phase.Off)
        assertEquals(Action.None, next(Route.Choosing, Phase.Shown))
        assertEquals(Action.None, next(Route.Active, Phase.Shown))
        assertEquals(Action.Close, next(Route.None, Phase.Shown))
    }

    @Test fun `ayar kapalıyken açmaz, kapanış sürerken bekler`() {
        assertEquals(Action.None, next(Route.Active, Phase.Off, on = false))
        assertEquals("ayar rota sürerken açıldı", Action.None, next(Route.Active, Phase.Closing))
        assertEquals(Action.Open, next(Route.Active, Phase.Off))
    }

    @Test fun `varış ekranı rotadan sayılır`() {
        assertEquals(Route.Active, ClusterRoute.routeOf(NavPhase.Arrived))
        assertEquals(Route.Choosing, ClusterRoute.routeOf(NavPhase.Preview))
        assertEquals(Route.None, ClusterRoute.routeOf(null))
    }
}
