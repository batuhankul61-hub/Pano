package app.pano.launcher.cluster

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Gösterge servisine uygulamalar ulaşamadığı için ADB kabuğunda, Pano'nun kendi apk'sından çalışan küçük program
 * (`app_process … app.pano.launcher.cluster.PackageTool durum|sec <dosya adı> <sha256>`). Son satırı `SONUC <kod>`.
 * R8 adını koruyor (`proguard-rules.pro`).
 */
object PackageTool {
    private const val SERVICE = "android.os.IAutoContainer"
    private const val CALLBACK = "android.os.IContainerCallback"
    private const val KIND = 8
    private val inbox = LinkedBlockingQueue<ByteArray>()
    private var callback: Binder? = null // çöp toplayıcı almasın

    private fun code(type: String, name: String): Int =
        Class.forName("$type\$Stub").getDeclaredField("TRANSACTION_$name").run { isAccessible = true; getInt(null) }

    private fun call(service: IBinder, code: Int, callback: IBinder?, message: ByteArray?) {
        val d = Parcel.obtain()
        val r = Parcel.obtain()
        try {
            d.writeInterfaceToken(SERVICE)
            if (callback != null) d.writeStrongBinder(callback)
            if (message != null) { d.writeInt(KIND); d.writeByteArray(message) }
            check(service.transact(code, d, r, 0)) { "kapı kabul etmedi" }
            r.readException()
        } finally { d.recycle(); r.recycle() }
    }

    private fun connect(): IBinder {
        // Araç yazılımı değişmiş ve imzalar farklıysa hiçbir şey gönderilmez.
        val methods = Class.forName(SERVICE).declaredMethods
        val send = methods.firstOrNull { it.name == "sendInfo2" }?.parameterTypes
        val register = methods.firstOrNull { it.name == "registerCallback" }?.parameterTypes
        check(send != null && send.size == 2 && send[0] == Int::class.javaPrimitiveType && send[1] == ByteArray::class.java && register?.size == 1) {
            "servis imzası farklı, ileti gönderilmedi"
        }
        val received = code(CALLBACK, "receivedInfo2")
        val service = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "AutoContainer") as? IBinder ?: error("AutoContainer servisi yok")
        val back = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code == received) {
                    data.enforceInterface(CALLBACK)
                    val kind = data.readInt()
                    val v = data.createByteArray()
                    if (kind == KIND && v != null) inbox.add(v)
                    reply?.writeNoException()
                    return true
                }
                if (code < 0xffffff) { reply?.writeNoException(); return true }
                return super.onTransact(code, data, reply, flags)
            }
        }
        back.attachInterface(null, CALLBACK)
        callback = back
        thread(isDaemon = true) {
            runCatching { Class.forName("com.android.internal.os.BinderInternal").getMethod("joinThreadPool").invoke(null) }
        }
        call(service, code(SERVICE, "registerCallback"), back, null)
        return service
    }

    @JvmStatic
    fun main(args: Array<String>) {
        val result = try {
            require(args.size == 3 && args[0] in listOf("durum", "sec")) { "durum|sec <ad> <sha256>" }
            val service = connect()
            val send = code(SERVICE, "sendInfo2")
            val p = PackageProtocol(
                object : PackageProtocol.Channel {
                    override fun send(message: ByteArray) = call(service, send, null, message)
                    override fun await(ms: Long): ByteArray? = inbox.poll(ms, TimeUnit.MILLISECONDS)
                    override fun clear() = inbox.clear()
                    override fun sleep(ms: Long) = Thread.sleep(ms)
                    override fun log(text: String) = println(text)
                    override fun fileSha(): String? = sha256(File("${ClusterInstall.ROOT}/translate/${args[1]}"))
                },
                args[1], args[2],
            )
            if (args[0] == "durum") p.status() else p.select()
        } catch (e: Throwable) {
            println("HATA $e")
            20
        }
        println("SONUC $result")
        exitProcess(result)
    }

    internal fun sha256(file: File): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { s ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()
}
