package com.spiros.app.vault.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.spec.SecretKeySpec

class GcmTest {
    private val key = SecretKeySpec(ByteArray(32) { (it * 7).toByte() }, "AES")
    private val aad = "spiros.test".toByteArray()

    @Test
    fun roundTrips() {
        val plain = "سر صغير".toByteArray()
        val blob = Gcm.encrypt(key, plain, aad)
        assertEquals(Gcm.IV_SIZE + plain.size + Gcm.TAG_BITS / 8, blob.size)
        assertArrayEquals(plain, Gcm.decrypt(key, blob, aad))
    }

    @Test
    fun usesAFreshIvEachTime() {
        val plain = ByteArray(10)
        assertFalse(Gcm.encrypt(key, plain, aad).contentEquals(Gcm.encrypt(key, plain, aad)))
    }

    @Test(expected = AEADBadTagException::class)
    fun rejectsTamperedData() {
        val blob = Gcm.encrypt(key, ByteArray(20), aad)
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 1).toByte()
        Gcm.decrypt(key, blob, aad)
    }

    @Test(expected = AEADBadTagException::class)
    fun rejectsTheWrongAad() {
        Gcm.decrypt(key, Gcm.encrypt(key, ByteArray(20), aad), "spiros.other".toByteArray())
    }

    @Test(expected = AEADBadTagException::class)
    fun rejectsTheWrongKey() {
        val other = SecretKeySpec(ByteArray(32), "AES")
        Gcm.decrypt(other, Gcm.encrypt(key, ByteArray(20), aad), aad)
    }
}
