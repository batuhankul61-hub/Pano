package app.pano.launcher.cluster

import app.pano.launcher.vehicle.Gear
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Kabuk komutları gerçek `sh` ile geçici klasörde çalışır; yalnız `getprop`, `app_process` ve `sha256sum` taklit edilir. */
class ClusterInstallTest {
    private lateinit var dir: File
    private val translate get() = File(dir, "cluster/translate")
    private val retired get() = File(dir, "cluster/retired")
    private val old = PackageProtocol.fileName("0".repeat(64))
    private var selected = old
    private var refuse = false
    private var blockAfter = Int.MAX_VALUE
    private var asked = 0
    private var build = "eng.build.1"
    private var clock = 0L
    private var damageCopy = false
    private lateinit var source: File
    private lateinit var m: ClusterInstall.Manifest

    @Before fun setUp() {
        dir = Files.createTempDirectory("pano").toFile()
        translate.mkdirs()
        File(translate, old).writeText("eski")
        val lib = File(dir, "lib").apply { mkdirs() }
        val byd = listOf("a.rcc", "b.rcc", "c.rcc", "d.so").associateWith { File(lib, it).run { writeText(it); PackageTool.sha256(this)!! } }
        source = File(dir, "yeni.rcc").apply { writeText("yeni") }
        m = ClusterInstall.Manifest("deneme", PackageTool.sha256(source)!!, build, 1, byd, "")
    }

    @After fun tearDown() { dir.deleteRecursively() }

    private fun shell(command: String): String {
        if (command.startsWith("getprop")) return build
        if ("app_process" in command) {
            val target = command.split(" ").let { it[it.size - 2] }
            if (" sec " in command && !refuse && File(translate, target).exists()) selected = target
            val s = when {
                " sec " in command -> if (selected == target) 0 else if (PackageProtocol.isOurs(selected)) 2 else 13
                selected == target -> 1
                PackageProtocol.isOurs(selected) -> 2
                selected == "default" -> 0
                else -> 11
            }
            return "okunan\nSONUC $s"
        }
        if (command.startsWith("sha256sum")) return PackageTool.sha256(File(command.substringAfter("'").substringBefore("'")))?.plus("  x").orEmpty()
        val p = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        if (damageCopy && "gelen.part" in command && "cp " in command) File(dir, "cluster/gelen.part").appendText("x")
        return out
    }

    private fun install() = ClusterInstall(
        apk = "/x/base.apk", guard = { if (++asked > blockAfter) "Araç P'de ve duruyor olmalı." else null },
        root = File(dir, "cluster").path, system = File(dir, "lib").path, stamp = { ++clock }, sh = { c, _ -> shell(c) },
    )

    private fun stops(block: () -> Unit): String {
        try { block() } catch (e: ClusterInstall.Stop) { return e.message!! }
        fail("durmalıydı"); return ""
    }

    private fun names(f: File) = f.list().orEmpty().sorted()

    @Test fun `eski paketten yeniye gecer, eskisi silinmez`() {
        install().install(m, source.path)
        assertEquals(m.file, selected)
        assertEquals(listOf(m.file), names(translate))
        assertEquals("eski", File(retired, names(retired).single()).readText())
        assertFalse(File(dir, "cluster/gelen.part").exists())
    }

    @Test fun `ilk kurulum BYD gostergesinden`() {
        File(translate, old).delete(); selected = "default"
        install().install(m, source.path)
        assertEquals(m.file, selected)
    }

    @Test fun `arac uygun degilse hicbir sey degismez`() {
        build = "eng.build.2"
        assertTrue("yazılım sürümü" in stops { install().install(m, source.path) })
        build = "eng.build.1"
        File(dir, "lib/b.rcc").appendText("x")
        assertTrue("BYD gösterge dosyası" in stops { install().install(m, source.path) })
        File(dir, "lib/b.rcc").writeText("b.rcc")
        selected = "/data/baska.rcc"
        assertTrue("başka bir uygulamanın" in stops { install().install(m, source.path) })
        selected = old
        File(translate, "yabanci.rcc").writeText("?")
        assertTrue("olmayan bir dosya" in stops { install().install(m, source.path) })
        assertEquals(listOf(old, "yabanci.rcc").sorted(), names(translate))
        assertEquals(emptyList<String>(), names(retired))
    }

    @Test fun `bozuk kopya eskisine dokunmaz`() {
        damageCopy = true
        assertTrue("eksik kopyalandı" in stops { install().install(m, source.path) })
        assertEquals(listOf(old), names(translate))
    }

    @Test fun `gosterge kabul etmezse eskisi geri konur`() {
        refuse = true
        assertTrue("Eskisi yerinde" in stops { install().install(m, source.path) })
        assertEquals(listOf(old), names(translate))
        assertEquals("eski", File(translate, old).readText())
        assertEquals(old, selected)
    }

    @Test fun `arac hangi adimda hareket ederse etsin eskisi yerinde kalir`() {
        for (n in 0..2) {
            asked = 0; blockAfter = n
            assertTrue("P'de" in stops { install().install(m, source.path) })
            assertEquals("adım $n", listOf(old), names(translate))
            assertEquals("adım $n", old, selected)
            assertFalse(File(dir, "cluster/gelen.part").exists())
        }
    }

    @Test fun `BYD gostergesine donus paketi kenara alir`() {
        File(dir, "cluster/pano").mkdirs()
        build = "baska" // araç güncellenmiş olsa da çalışmalı
        install().remove()
        assertEquals(emptyList<String>(), names(translate))
        assertEquals(1, names(retired).size)
        assertFalse(File(dir, "cluster/pano").exists())
    }

    @Test fun `paket bilgisi kabuga zararli deger sokamaz`() {
        fun json(sha: String = "a".repeat(64), build: String = "eng.1", name: String = "a.rcc") =
            """{"surum":"x","ozet":"$sha","yapi":"$build","pano":1,"byd":{"$name":"$sha","b":"$sha","c":"$sha","d":"$sha"}}"""
        assertNotNull(ClusterInstall.Manifest.parse(json()))
        assertNull(ClusterInstall.Manifest.parse(json(sha = "a';reboot;'")))
        assertNull(ClusterInstall.Manifest.parse(json(build = "x y")))
        assertNull(ClusterInstall.Manifest.parse(json(name = "../x")))
        assertNull(ClusterInstall.Manifest.parse("{}"))
    }

    @Test fun `yalniz P ve hiz sifirda izin verilir`() {
        assertNull(ClusterInstaller.blocker(Gear.P, 0, false))
        assertNotNull(ClusterInstaller.blocker(null, 0, false))
        assertNotNull(ClusterInstaller.blocker(Gear.P, null, false))
        assertNotNull(ClusterInstaller.blocker(Gear.P, 3, false))
        assertNotNull(ClusterInstaller.blocker(Gear.D, 0, false))
        assertNotNull(ClusterInstaller.blocker(Gear.P, 0, true))
    }
}
