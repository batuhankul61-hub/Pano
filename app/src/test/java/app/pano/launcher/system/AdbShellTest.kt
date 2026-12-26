package app.pano.launcher.system

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey

class AdbShellTest {
    @Test fun `açık anahtar Android biçiminde`() {
        val key = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().public as RSAPublicKey
        val b = ByteBuffer.wrap(AdbShell.encode(key)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(524, b.capacity())
        assertEquals(64, b.int)
        // n0inv * n = -1 (mod 2^32)
        assertEquals(-1, b.int * key.modulus.toInt())
        val n = ByteArray(256).also { b.get(it) }
        assertEquals(key.modulus, BigInteger(1, n.reversedArray()))
        b.position(520)
        assertEquals(65537, b.int)
    }

    @Test fun `paket başlığı`() {
        val b = ByteBuffer.wrap(AdbShell.packet(0x4e45504f, 1, 0, byteArrayOf(1, -1))).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x4e45504f, b.int)
        b.position(12)
        assertEquals(2, b.int)
        assertEquals(256, b.int)
        assertEquals(0x4e45504f.inv(), b.int)
    }
}
