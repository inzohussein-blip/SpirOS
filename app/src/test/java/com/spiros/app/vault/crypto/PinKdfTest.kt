package com.spiros.app.vault.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PinKdfTest {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun matchesRfc7914Vector() {
        // PBKDF2-HMAC-SHA256("passwd", "salt", c = 1): first 32 bytes of the RFC 7914 vector.
        val key = PinKdf.derive("passwd".toCharArray(), "salt".toByteArray(), 1)
        assertArrayEquals(hex("55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc"), key)
    }

    @Test
    fun producesA256BitKeyThatDependsOnPinAndSalt() {
        val salt = ByteArray(16) { it.toByte() }
        val a = PinKdf.derive("123456".toCharArray(), salt, 1000)
        assertEquals(32, a.size)
        assertArrayEquals(a, PinKdf.derive("123456".toCharArray(), salt, 1000))
        assertFalse(a.contentEquals(PinKdf.derive("123457".toCharArray(), salt, 1000)))
        assertFalse(a.contentEquals(PinKdf.derive("123456".toCharArray(), ByteArray(16), 1000)))
    }

    @Test
    fun usesAtLeast200kIterationsByDefault() {
        assert(PinKdf.ITERATIONS >= 200_000)
    }
}
