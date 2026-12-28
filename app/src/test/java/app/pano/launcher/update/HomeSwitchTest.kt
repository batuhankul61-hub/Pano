package app.pano.launcher.update

import app.pano.launcher.update.HomeSwitch.Return
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSwitchTest {
    @Test fun `güncelleme kurulmadan ana ekran sorulmaz`() {
        assertEquals(Return.Wait, HomeSwitch.returnAction(158, 158, panoHome = false))
        assertEquals(Return.Wait, HomeSwitch.returnAction(158, 158, panoHome = true))
    }

    @Test fun `güncellemeden sonra yalnızca Pano ana ekran değilse sorulur`() {
        assertEquals(Return.Ask, HomeSwitch.returnAction(158, 159, panoHome = false))
        assertEquals(Return.Done, HomeSwitch.returnAction(158, 159, panoHome = true))
    }
}
