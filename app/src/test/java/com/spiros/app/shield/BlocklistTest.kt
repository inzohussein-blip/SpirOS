package com.spiros.app.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlocklistTest {
    @Test
    fun parsesHostsFileLines() {
        assertEquals("doubleclick.net", Blocklist.parse("0.0.0.0 doubleclick.net"))
        assertEquals("ads.example.com", Blocklist.parse("127.0.0.1\tADS.Example.com  # comment"))
        assertEquals("tracker.example", Blocklist.parse("tracker.example"))
        assertNull(Blocklist.parse("# only a comment"))
        assertNull(Blocklist.parse("   "))
        assertNull(Blocklist.parse("0.0.0.0 0.0.0.0"))
        assertNull(Blocklist.parse("127.0.0.1 localhost"))
        assertNull(Blocklist.parse("127.0.0.1 localhost.localdomain"))
        assertNull(Blocklist.parse("192.168.1.1 router.example"))
    }

    @Test
    fun blocksTheDomainAndItsSubdomainsOnly() {
        Blocklist.replaceForTest(setOf("doubleclick.net"))
        assertTrue(Blocklist.isBlocked("doubleclick.net"))
        assertTrue(Blocklist.isBlocked("ad.g.DoubleClick.net."))
        assertFalse(Blocklist.isBlocked("notdoubleclick.net"))
        assertFalse(Blocklist.isBlocked("net"))
        assertFalse(Blocklist.isBlocked("example.com"))
    }
}
