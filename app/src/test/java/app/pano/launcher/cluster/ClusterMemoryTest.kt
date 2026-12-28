package app.pano.launcher.cluster

import app.pano.launcher.cluster.ClusterMemory.Startup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterMemoryTest {
    @Test fun `araç kapandığı için giden harita geri gelir`() {
        assertEquals("kapanış görüldü", Startup.Resume, ClusterMemory.atStartup(open = true, carOff = true, awake = true))
        assertEquals("süreç araç uyurken başladı", Startup.Resume, ClusterMemory.atStartup(open = true, carOff = false, awake = false))
    }

    @Test fun `çökmede ve kapalıyken geri gelmez`() {
        assertEquals(Startup.Unexpected, ClusterMemory.atStartup(open = true, carOff = false, awake = true))
        for (off in listOf(true, false)) for (awake in listOf(true, false))
            assertEquals(Startup.Nothing, ClusterMemory.atStartup(open = false, carOff = off, awake = awake))
    }

    @Test fun `kullanıcı kapattıysa araç kapanırken bile geri gelmez`() {
        assertTrue(ClusterMemory.returnsAfter(byUser = false, carOff = true))
        assertFalse(ClusterMemory.returnsAfter(byUser = true, carOff = true))
        assertFalse(ClusterMemory.returnsAfter(byUser = false, carOff = false))
    }

    @Test fun `son kapanma nedeni ve saatiyle yazılır`() {
        val text = ClusterMemory.Closing("Araç uyarısı: Fren", 0L).text
        assertTrue(text, Regex("""Son kapanma \d\d\.\d\d \d\d:\d\d · Araç uyarısı: Fren""").matches(text))
    }
}
