package com.spiros.app.vault

import org.junit.Assert.assertEquals
import org.junit.Test

class LockoutDelayTest {
    @Test
    fun fiveFreeAttemptsThenDoublingCappedAtAnHour() {
        for (failed in 0..4) assertEquals(0L, Vault.lockoutDelayMs(failed))
        assertEquals(30_000L, Vault.lockoutDelayMs(5))
        assertEquals(60_000L, Vault.lockoutDelayMs(6))
        assertEquals(120_000L, Vault.lockoutDelayMs(7))
        assertEquals(3_600_000L, Vault.lockoutDelayMs(12))
        assertEquals(3_600_000L, Vault.lockoutDelayMs(1_000))
    }
}
