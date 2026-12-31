package app.pano.launcher.system

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAKeyGenParameterSpec
import java.util.Base64

/**
 * Cihazın kendi ADB kabuğuna (127.0.0.1:5555) küçük istemci. `cluster/ClusterMap.kt` ve `cluster/ClusterInstaller.kt` kullanır.
 *
 * Kablosuz ADB'yi AÇMAZ: kapalıysa bağlantı reddedilir. İlk bağlantıda Android ekranda izin sorar; Pano onu geçemez.
 * Tek bağlantı açık tutulur (kullanıcı "her zaman izin ver" demediyse her yeni bağlantı yeniden sorar).
 * Çağrılar engelleyicidir; ana iş parçacığında kullanma.
 */
internal class AdbShell private constructor(private val socket: Socket) : Closeable {
    private val input = DataInputStream(socket.getInputStream().buffered())
    private val output = socket.getOutputStream()
    private var nextId = 1

    private class Message(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    /** Komutu çalıştırır, çıktısını döndürür. [timeoutMs] boyunca ses çıkmazsa [IOException]. */
    @Synchronized
    fun run(command: String, timeoutMs: Int = 4_000): String {
        socket.soTimeout = timeoutMs
        val id = nextId++
        send(OPEN, id, 0, "shell:$command\u0000".toByteArray())
        val out = ByteArrayOutputStream()
        while (true) {
            val m = read()
            // Zaman aşımına uğramış önceki komutun geciken paketi.
            if (m.arg1 != id) continue
            when (m.command) {
                WRTE -> { out.write(m.data); send(OKAY, id, m.arg0) }
                CLSE -> { send(CLSE, id, m.arg0); return out.toString("UTF-8").trim() }
            }
        }
    }

    /**
     * Orta ekranı ve göstergeyi birlikte yeniden başlatır (`adb reboot fission-all`; `shell reboot` aynı şey değil, göstergeyi
     * yeniden başlatmıyor). Araç giderken bağlantı kopar: kopma başarıdır.
     */
    @Synchronized
    fun rebootAll() {
        socket.soTimeout = 15_000
        send(OPEN, nextId++, 0, "reboot:fission-all\u0000".toByteArray())
        runCatching { while (true) read() }
    }

    override fun close() { runCatching { socket.close() } }

    private fun handshake(key: Key, approvalMs: Int) {
        send(CNXN, VERSION, MAX_DATA, "host::pano\u0000".toByteArray())
        var signed = false
        while (true) {
            val m = read()
            when (m.command) {
                CNXN -> return
                AUTH -> if (!signed) {
                    signed = true
                    send(AUTH, AUTH_SIGNATURE, 0, key.sign(m.data))
                } else {
                    // İmza tanınmadı: açık anahtar gider, Android kullanıcıya sorar.
                    socket.soTimeout = approvalMs
                    send(AUTH, AUTH_PUBLIC_KEY, 0, key.publicKey)
                }
                else -> throw IOException("beklenmeyen ADB yanıtı")
            }
        }
    }

    private fun send(command: Int, arg0: Int, arg1: Int, data: ByteArray = ByteArray(0)) {
        output.write(packet(command, arg0, arg1, data))
        output.flush()
    }

    private fun read(): Message {
        val head = ByteArray(24).also(input::readFully)
        val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val command = b.int; val arg0 = b.int; val arg1 = b.int; val length = b.int
        if (length !in 0..MAX_DATA) throw IOException("bozuk ADB paketi")
        return Message(command, arg0, arg1, ByteArray(length).also(input::readFully))
    }

    internal interface Key {
        fun sign(token: ByteArray): ByteArray
        val publicKey: ByteArray
    }

    companion object {
        const val PORT = 5555
        private const val CNXN = 0x4e584e43
        private const val AUTH = 0x48545541
        private const val OPEN = 0x4e45504f
        private const val OKAY = 0x59414b4f
        private const val CLSE = 0x45534c43
        private const val WRTE = 0x45545257
        private const val VERSION = 0x01000000
        private const val MAX_DATA = 4096
        private const val AUTH_SIGNATURE = 2
        private const val AUTH_PUBLIC_KEY = 3
        private const val ALIAS = "pano_adb"
        /** SHA-1 DigestInfo öneki: ADB'nin 20 baytlık belirteci özet yerine geçer. */
        private val SHA1_PREFIX = byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)

        fun connect(approvalMs: Int): AdbShell = connect(PORT, keystoreKey(), approvalMs)

        internal fun connect(port: Int, key: Key, approvalMs: Int): AdbShell {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress("127.0.0.1", port), 2_000)
                socket.soTimeout = 4_000
                socket.tcpNoDelay = true
                return AdbShell(socket).also { it.handshake(key, approvalMs) }
            } catch (e: Exception) {
                runCatching { socket.close() }
                throw e
            }
        }

        /** Özel anahtar Android Keystore'da kalır, dışarı okunamaz. */
        private fun keystoreKey(): Key {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!store.containsAlias(ALIAS)) {
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore").apply {
                    initialize(
                        KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                            .setAlgorithmParameterSpec(RSAKeyGenParameterSpec(2048, RSAKeyGenParameterSpec.F4))
                            .setDigests(KeyProperties.DIGEST_NONE)
                            .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                            .build(),
                    )
                }.generateKeyPair()
            }
            return key(store.getKey(ALIAS, null) as PrivateKey, store.getCertificate(ALIAS).publicKey as RSAPublicKey)
        }

        internal fun key(private: PrivateKey, public: RSAPublicKey): Key = object : Key {
            override fun sign(token: ByteArray): ByteArray =
                Signature.getInstance("NONEwithRSA").run { initSign(private); update(SHA1_PREFIX + token); sign() }
            override val publicKey = "${Base64.getEncoder().encodeToString(encode(public))} pano@launcher\u0000".toByteArray()
        }

        /** Android'in 2048 bitlik RSA açık anahtar biçimi (mincrypt). */
        internal fun encode(key: RSAPublicKey): ByteArray {
            val n = key.modulus
            val word = BigInteger.ONE.shiftLeft(32)
            return ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(64)
                putInt(word.subtract(n.mod(word).modInverse(word)).toInt())
                put(littleEndian(n))
                put(littleEndian(BigInteger.ONE.shiftLeft(4096).mod(n)))
                putInt(key.publicExponent.toInt())
            }.array()
        }

        private fun littleEndian(v: BigInteger): ByteArray {
            val big = v.toByteArray()
            return ByteArray(256) { i -> if (i < big.size) big[big.size - 1 - i] else 0 }
        }

        internal fun packet(command: Int, arg0: Int, arg1: Int, data: ByteArray): ByteArray =
            ByteBuffer.allocate(24 + data.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(command); putInt(arg0); putInt(arg1); putInt(data.size)
                putInt(data.sumOf { it.toInt() and 0xff }); putInt(command.inv()); put(data)
            }.array()
    }
}
