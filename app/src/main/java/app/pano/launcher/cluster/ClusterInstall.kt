package app.pano.launcher.cluster

import org.json.JSONObject

/**
 * Gösterge tasarım paketini araca koyan adımlar; hepsi ADB kabuğunda çalışır. Sıra, 30.12.2026'da araçta çalışan elle
 * yüklemeyle aynı. Hiçbir paket silinmez, `retired/` klasörüne taşınır. Görüntü ancak [ClusterInstaller.restart] ile değişir.
 *
 * Yarıda kalırsa: eski paket kenarda, yenisi yerinde değilse gösterge sonraki tam açılışta BYD'nin kendi ekranıyla gelir.
 * [guard] yazan her adımdan önce sorulur (P, hız 0); null dışında bir yanıt işlemi durdurur.
 */
internal class ClusterInstall(
    private val apk: String,
    private val guard: () -> String?,
    private val step: (String) -> Unit = {},
    private val root: String = ROOT,
    private val system: String = "/system/lib64",
    private val stamp: () -> Long = System::currentTimeMillis,
    private val sh: (command: String, timeoutMs: Int) -> String,
) {
    class Stop(message: String) : Exception(message)

    /** Gizli depodaki `paket.json`. Değerler kabuk komutuna girdiği için biçimleri sıkı denetlenir. */
    data class Manifest(val name: String, val sha: String, val build: String, val minPano: Int, val byd: Map<String, String>, val notes: String) {
        val file get() = PackageProtocol.fileName(sha)

        companion object {
            private val SHA = Regex("[0-9a-f]{64}")
            private val WORD = Regex("[A-Za-z0-9._-]{1,80}")

            fun parse(text: String): Manifest? = runCatching {
                val o = JSONObject(text)
                val b = o.getJSONObject("byd")
                Manifest(
                    name = o.getString("surum").take(40), sha = o.getString("ozet"), build = o.getString("yapi"), minPano = o.getInt("pano"),
                    byd = b.keys().asSequence().associateWith { b.getString(it) }, notes = o.optString("not").take(400),
                ).takeIf { m ->
                    SHA.matches(m.sha) && WORD.matches(m.build) && m.byd.size == 4 &&
                        m.byd.all { (k, v) -> WORD.matches(k) && !k.startsWith(".") && !k.startsWith("-") && SHA.matches(v) }
                }
            }.getOrNull()
        }
    }

    private val translate = "$root/translate"
    private val retired = "$root/retired"
    private val part = "$root/gelen.part"

    private fun run(command: String, timeoutMs: Int = 20_000) = sh(command, timeoutMs).replace("\r", "").trim()
    private fun shaOf(path: String) = run("sha256sum '$path' 2>/dev/null").substringBefore(' ')
    private fun safe() { guard()?.let { throw Stop(it) } }

    /** Klasördeki dosyalar. TAMAM satırı gelmezse yanıt eksiktir. */
    private fun files(): List<String> {
        val l = run("ls -A '$translate' 2>/dev/null; echo TAMAM").lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (l.lastOrNull() != "TAMAM") throw Stop("Araçtaki paket klasörü okunamadı.")
        return l.dropLast(1)
    }

    private fun tool(action: String, m: Manifest): Int {
        val out = run("CLASSPATH='$apk' app_process /system/bin app.pano.launcher.cluster.PackageTool $action ${m.file} ${m.sha}", 60_000)
        return Regex("(?m)^SONUC (\\d+)$").findAll(out).lastOrNull()?.groupValues?.get(1)?.toInt()
            ?: throw Stop("Göstergeyle konuşulamadı.")
    }

    /** Yalnızca okur; araç bu pakete uygun değilse durur. */
    fun check(m: Manifest) {
        step("Araç denetleniyor")
        if (m.build !in run("getprop ro.build.version.incremental; getprop ro.build.fingerprint")) throw Stop("Aracın yazılım sürümü bu paketinkinden farklı. Kurulmadı.")
        for ((name, sha) in m.byd) if (shaOf("$system/$name") != sha) throw Stop("Araçtaki BYD gösterge dosyası beklenenden farklı ($name). Kurulmadı.")
        files().firstOrNull { !PackageProtocol.isOurs(it) }?.let { throw Stop("Klasörde Pano'nun olmayan bir dosya var. Kurulmadı.") }
        when (val s = tool("durum", m)) {
            PackageProtocol.DEFAULT, PackageProtocol.TARGET, PackageProtocol.OTHER_PANO -> {}
            PackageProtocol.FOREIGN -> throw Stop("Göstergede başka bir uygulamanın paketi seçili. Kurulmadı.")
            else -> throw Stop("Göstergenin durumu okunamadı ($s). Kurulmadı.")
        }
    }

    fun install(m: Manifest, source: String) {
        check(m)
        step("Kopyalanıyor")
        safe()
        run("mkdir -p '$translate' '$retired'; cp '$source' '$part'", 120_000)
        if (shaOf(part) != m.sha) { run("rm -f '$part'"); throw Stop("Paket araca eksik kopyalandı. Kurulmadı.") }
        val moved = try {
            safe()
            step("Eski paket kenara alınıyor")
            retire()
        } catch (e: Exception) {
            runCatching { run("rm -f '$part'") }
            throw e
        }
        run("mv '$part' '$translate/${m.file}'")
        if (files() != listOf(m.file) || shaOf("$translate/${m.file}") != m.sha) { undo(m, moved, PackageProtocol.UNCERTAIN); throw Stop("Paket yerine konamadı. $BYD_NEXT") }
        step("Göstergede seçiliyor")
        guard()?.let { undo(m, moved, tool("durum", m)); throw Stop(it) }
        val s = runCatching { tool("sec", m) }.getOrDefault(PackageProtocol.UNCERTAIN)
        if (s == PackageProtocol.OK) return
        throw Stop("Gösterge yeni paketi kabul etmedi ($s). " + if (undo(m, moved, s)) "Eskisi yerinde." else BYD_NEXT)
    }

    /** Pano paketlerini kenara alır; (eski ad → yeni yol). */
    private fun retire(): Map<String, String> = files().filter(PackageProtocol::isOurs).associateWith { name ->
        val sha = shaOf("$translate/$name")
        val to = "$retired/$name.${stamp()}"
        if (sha.length != 64) throw Stop("Eski paket okunamadı. Değiştirilmedi.")
        run("mv '$translate/$name' '$to'")
        if (shaOf(to) != sha || name in files()) throw Stop("Eski paketin taşındığı doğrulanamadı.")
        to
    }

    /** Yeni dosyayı kaldırır; gösterge hâlâ eski Pano paketini seçili tutuyorsa onu geri koyar. */
    private fun undo(m: Manifest, moved: Map<String, String>, selected: Int): Boolean {
        run("[ -f '$translate/${m.file}' ] && mv '$translate/${m.file}' '$retired/${m.file}.${stamp()}'")
        val old = moved.entries.singleOrNull()
        if (selected != PackageProtocol.OTHER_PANO || old == null) return false
        run("cp '${old.value}' '$translate/${old.key}'", 120_000)
        return shaOf("$translate/${old.key}") == shaOf(old.value)
    }

    /** BYD'nin kendi göstergesine dönüşün ilk yarısı; ikinci yarısı yeniden başlatma. Araç sürümüne bakmaz: her durumda çalışmalı. */
    fun remove() {
        step("Pano göstergesi kaldırılıyor")
        safe()
        run("mkdir -p '$retired'")
        retire()
        if (files().any(PackageProtocol::isOurs)) throw Stop("Paketin kaldırıldığı doğrulanamadı.")
        run("[ -d '$root/pano' ] && mv '$root/pano' '$root/pano-kapali-${stamp()}'")
    }

    companion object {
        const val ROOT = "/sdcard/.cluster"
        const val BOOT_ID = "cat /proc/sys/kernel/random/boot_id"
        private const val BYD_NEXT = "Göstergenin sonraki tam açılışında BYD'nin kendi ekranı gelir."
    }
}
