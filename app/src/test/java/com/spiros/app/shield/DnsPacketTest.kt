package com.spiros.app.shield

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DnsPacketTest {
    private val app = byteArrayOf(10, 0, 0, 2)
    private val fakeDns = byteArrayOf(10, 0, 0, 1)

    /** A DNS query for [name] (type A) with id 0x1234 and RD set. */
    private fun dnsQuery(name: String): ByteArray {
        val out = ArrayList<Byte>()
        out += listOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0).map { it.toByte() }
        for (label in name.split('.')) {
            out += label.length.toByte()
            out += label.toByteArray().toList()
        }
        out += listOf(0, 0, 1, 0, 1).map { it.toByte() }
        return out.toByteArray()
    }

    /** IPv4 + UDP around [dns], from the app's port 40000 to [dstPort]. */
    private fun ipUdp(dns: ByteArray, dstPort: Int = 53, protocol: Int = 17): ByteArray {
        val p = ByteArray(28 + dns.size)
        p[0] = 0x45
        p[9] = protocol.toByte()
        app.copyInto(p, 12); fakeDns.copyInto(p, 16)
        p[20] = (40000 shr 8).toByte(); p[21] = 40000.toByte()
        p[22] = (dstPort shr 8).toByte(); p[23] = dstPort.toByte()
        dns.copyInto(p, 28)
        return p
    }

    @Test
    fun parsesTheQueriedName() {
        val dns = dnsQuery("ads.example.com")
        val q = DnsPacket.parse(ipUdp(dns), 28 + dns.size)
        assertNotNull(q)
        q!!
        assertEquals("ads.example.com", q.name)
        assertEquals(40000, q.srcPort)
        assertEquals(53, q.dstPort)
        assertEquals(dns.size, q.questionEnd)
        assertArrayEquals(app, q.srcIp)
    }

    @Test
    fun ignoresWhatIsNotDnsOverUdpIpv4() {
        val dns = dnsQuery("example.com")
        assertNull(DnsPacket.parse(ipUdp(dns, dstPort = 443), 28 + dns.size))
        assertNull(DnsPacket.parse(ipUdp(dns, protocol = 6), 28 + dns.size))
        val v6 = ipUdp(dns).also { it[0] = 0x60 }
        assertNull(DnsPacket.parse(v6, v6.size))
        assertNull(DnsPacket.parse(ByteArray(10), 10))
    }

    @Test
    fun survivesMalformedNames() {
        // A label length that runs past the end, and a compression pointer.
        for (bad in listOf(byteArrayOf(60, 'a'.code.toByte()), byteArrayOf(0xC0.toByte(), 12))) {
            val dns = dnsQuery("x").copyOf(12) + bad
            val q = DnsPacket.parse(ipUdp(dns), 28 + dns.size)!!
            assertNull(q.name)
            val reply = DnsPacket.nxdomain(q)
            assertEquals(12, reply.size)
        }
    }

    @Test
    fun answersNxdomainForTheSameQuestion() {
        val dns = dnsQuery("tracker.example")
        val q = DnsPacket.parse(ipUdp(dns), 28 + dns.size)!!
        val reply = DnsPacket.nxdomain(q)
        assertEquals(0x12, reply[0].toInt())
        assertEquals(0x34, reply[1].toInt())
        assertEquals(0x80, reply[2].toInt() and 0x80) // a response
        assertEquals(0x01, reply[2].toInt() and 0x01) // RD kept
        assertEquals(3, reply[3].toInt() and 0x0F) // NXDOMAIN
        for (i in 6 until 12) assertEquals(0, reply[i].toInt())
        assertArrayEquals(dns.copyOfRange(12, dns.size), reply.copyOfRange(12, reply.size))
    }

    @Test
    fun wrapsTheReplyBackToTheApp() {
        val dns = dnsQuery("example.com")
        val q = DnsPacket.parse(ipUdp(dns), 28 + dns.size)!!
        val reply = DnsPacket.nxdomain(q)
        val p = DnsPacket.wrapReply(q, reply)
        assertEquals(28 + reply.size, p.size)
        assertArrayEquals(fakeDns, p.copyOfRange(12, 16))
        assertArrayEquals(app, p.copyOfRange(16, 20))
        assertEquals(53, ((p[20].toInt() and 0xFF) shl 8) or (p[21].toInt() and 0xFF))
        assertEquals(40000, ((p[22].toInt() and 0xFF) shl 8) or (p[23].toInt() and 0xFF))
        // A valid IPv4 header checksum sums (with itself) to 0xFFFF.
        var sum = 0
        for (i in 0 until 20 step 2) sum += ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF)
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        assertEquals(0xFFFF, sum)
        assertArrayEquals(reply, p.copyOfRange(28, p.size))
    }
}
