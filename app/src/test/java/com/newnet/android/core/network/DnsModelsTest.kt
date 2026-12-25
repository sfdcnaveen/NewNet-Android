package com.newnet.android.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsModelsTest {

    @Test
    fun normalizesAndValidatesDomains() {
        assertEquals("example.com", DnsModels.normalizeDomain("https://Example.COM/path?x=1"))
        assertEquals("sub.domain.org", DnsModels.normalizeDomain("  sub.domain.org.  "))
        assertNull(DnsModels.normalizeDomain(""))
        assertNull(DnsModels.normalizeDomain("not a domain"))
        assertNull(DnsModels.normalizeDomain("127.0.0.1"))
    }

    @Test
    fun buildsValidRfc8484WireQuery() {
        val encoded = DnsModels.buildWireQueryBase64Url("example.com", DnsRecordType.A.typeId)
        assertEquals("AAABAAABAAAAAAAAB2V4YW1wbGUDY29tAAABAAE", encoded)
    }

    @Test
    fun parsesDohJsonResponse() {
        val raw = """{"Status":0,"AD":true,"Answer":[{"name":"example.com.","type":1,"TTL":300,"data":"93.184.216.34"}]}"""
        val result = DnsModels.parseJsonLookup(raw, "example.com", DnsRecordType.A, "Cloudflare", 42L)
        assertTrue(result.dnssecAuthenticated)
        assertEquals(1, result.records.size)
        assertEquals("A", result.records[0].typeLabel)
        assertEquals("93.184.216.34", result.records[0].data)
        assertEquals(300L, result.records[0].ttlSec)
    }

    @Test
    fun detectsCleanMismatchAndHijackedDns() {
        val clean = DnsModels.compareSystemVsDoh("example.com", listOf("1.2.3.4"), listOf("1.2.3.4", "5.6.7.8"))
        assertEquals(HijackStatus.CLEAN, clean.status)

        val diff = DnsModels.compareSystemVsDoh("example.com", listOf("9.9.9.9"), listOf("1.2.3.4"))
        assertEquals(HijackStatus.DIFFERENT_IPS, diff.status)

        val sinkholed = DnsModels.compareSystemVsDoh("example.com", listOf("0.0.0.0"), listOf("1.2.3.4"))
        assertEquals(HijackStatus.INTERCEPTED, sinkholed.status)

        val blocked = DnsModels.compareSystemVsDoh("example.com", emptyList(), listOf("1.2.3.4"))
        assertEquals(HijackStatus.INTERCEPTED, blocked.status)

        val unknown = DnsModels.compareSystemVsDoh("example.com", listOf("1.2.3.4"), emptyList())
        assertEquals(HijackStatus.UNKNOWN, unknown.status)
        assertNotNull(unknown.domain)
    }

    @Test
    fun exposesPrivateDnsHostnamesAndFriendlyTypeLabels() {
        val byId = DnsModels.PRESET_RESOLVERS.associateBy { it.id }
        assertEquals("1dot1dot1dot1.cloudflare-dns.com", byId["cloudflare"]?.privateDnsHostname)
        assertEquals("dns.google", byId["google"]?.privateDnsHostname)
        assertEquals("dns.quad9.net", byId["quad9"]?.privateDnsHostname)
        assertEquals("dns.adguard-dns.com", byId["adguard"]?.privateDnsHostname)
        assertNull(byId["opendns"]?.privateDnsHostname)

        assertEquals("A · IPv4", DnsModels.typeDisplayForLabel("A"))
        assertEquals("AAAA · IPv6", DnsModels.typeDisplayForLabel("AAAA"))
        assertEquals("CNAME · Alias", DnsModels.typeDisplayForLabel("CNAME"))
        assertEquals("TYPE99", DnsModels.typeDisplayForLabel("TYPE99"))
    }
}
