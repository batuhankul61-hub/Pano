package app.pano.launcher.cluster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Elle yükleme aracının (`Sina.java`) sınamaları; aynı sahte gösterge. */
class PackageProtocolTest {
    private val sha = "64fb79aa".padEnd(64, '0')
    private val name = PackageProtocol.fileName(sha)
    private val oldPath = "/data/x/translate/" + PackageProtocol.fileName("8bde8231".padEnd(64, '0'))

    private inner class Fake : PackageProtocol.Channel {
        var selected = "default"; var file: String? = sha; var family = PackageProtocol.FAMILY
        var silent = false; var ackless = false; var chooseFails = false; var delay = 0
        private var waiting: String? = null; private var counter = -1
        val sent = mutableListOf<String>()
        private val q = ArrayDeque<ByteArray>()

        override fun send(message: ByteArray) {
            val r = PackageProtocol.decode(message)!!
            val kind = when {
                r.numbers[0] == 1 && r.numbers[1] == 4 -> "oku"
                r.numbers[0] == 5 && r.numbers[2] == 1 && r.texts[0].isEmpty() -> "don"
                r.numbers[0] == 5 && r.numbers[2] == 0 && r.texts[0] == name -> "sec"
                else -> "BEKLENMEYEN"
            }
            sent += kind
            if (silent) return
            if (kind == "oku") {
                if (counter > 0 && --counter == 0) selected = waiting!!
                q += byteArrayOf(1, 2, 3)
                q += PackageProtocol.encode(1001, 4, 1, family, "", selected, "", "default")
                return
            }
            if (!ackless) q += PackageProtocol.encode(1005, 0, 4, "")
            if (kind == "sec" && chooseFails) return
            val next = if (kind == "sec") "/data/x/translate/$name" else "default"
            if (kind == "don" || delay == 0) { selected = next; counter = -1 } else { waiting = next; counter = delay }
        }
        override fun await(ms: Long) = q.removeFirstOrNull()
        override fun clear() = q.clear()
        override fun sleep(ms: Long) {}
        override fun fileSha() = file
        override fun log(text: String) {}
    }

    private fun Fake.protocol() = PackageProtocol(this, name, sha)

    @Test fun `iletiler aracta calisan aracinkiyle ayni bayttir`() {
        // Referans: ozel-depo-boyut/gosterge-deneme/kaynak/Akis.java çıktısı.
        assertEquals(SORU, PackageProtocol.ask().hex())
        assertEquals(SEC, PackageProtocol.choose("Di3F_DynastyOceanTranslate_V0001_Translate_PanoTema_64fb79aa.rcc").hex())
        assertEquals(DON, PackageProtocol.reset().hex())
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    @Test fun `durum yalnizca okur`() {
        val f = Fake()
        assertEquals(PackageProtocol.DEFAULT, f.protocol().status())
        f.selected = oldPath; assertEquals(PackageProtocol.OTHER_PANO, f.protocol().status())
        f.selected = "/data/x/translate/$name"; assertEquals(PackageProtocol.TARGET, f.protocol().status())
        f.selected = "/data/x/translate/"; assertEquals(PackageProtocol.DEFAULT, f.protocol().status())
        assertEquals(setOf("oku"), f.sent.toSet())
    }

    @Test fun `secer ve geri okur`() {
        for (from in listOf("default", oldPath)) for (d in 0..2) {
            val f = Fake().apply { selected = from; delay = d; ackless = d == 1 }
            assertEquals(PackageProtocol.OK, f.protocol().select())
            assertTrue(f.selected.endsWith(name))
            assertFalse("don" in f.sent || "BEKLENMEYEN" in f.sent)
        }
    }

    @Test fun `supheli durumda secme gonderilmez`() {
        val cases = listOf(
            Fake().apply { silent = true } to PackageProtocol.NO_REPLY,
            Fake().apply { family = "Baska" } to PackageProtocol.NO_REPLY,
            Fake().apply { selected = "/data/x/baska.rcc" } to PackageProtocol.FOREIGN,
            Fake().apply { file = null } to PackageProtocol.FILE,
            Fake().apply { file = "bozuk"; selected = oldPath } to PackageProtocol.FILE,
        )
        for ((f, expected) in cases) {
            assertEquals(expected, f.protocol().select())
            assertFalse("sec" in f.sent)
        }
    }

    @Test fun `gecmeyen secim geri alinir, eski Pano paketine dokunulmaz`() {
        val fresh = Fake().apply { chooseFails = true }
        assertEquals(PackageProtocol.REVERTED, fresh.protocol().select())
        assertEquals("default", fresh.selected)
        val old = Fake().apply { chooseFails = true; selected = oldPath }
        assertEquals(PackageProtocol.OTHER_PANO, old.protocol().select())
        assertFalse("don" in old.sent)
    }

    private companion object {
        const val SORU = "240000001e003800040008000c001000140018001c002000240028002c003000000000002000000001000000040000000000000000000000000000000000000000000000180000001c0000002000000024000000280000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
        const val SEC = "240000001e003800040008000c001000140018001c002000240028002c003000000000002000000005000000000000000000000000000000000000000000000000000000180000005c0000006000000064000000680000000000000040000000446933465f44796e617374794f6365616e5472616e736c6174655f56303030315f5472616e736c6174655f50616e6f54656d615f36346662373961612e726363000000000000000000000000000000000000000000000000000000000000000000000000"
        const val DON = "240000001e003800040008000c001000140018001c002000240028002c003000000000002000000005000000000000000100000000000000000000000000000000000000180000001c0000002000000024000000280000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
    }
}
