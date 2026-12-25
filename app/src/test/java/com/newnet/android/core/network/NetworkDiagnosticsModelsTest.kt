package com.newnet.android.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkDiagnosticsModelsTest {

    @Test
    fun connectionInfoFormattersWork() {
        assertEquals("Wi-Fi 6", ConnectionInfoFormatter.formatWifiStandard(6))
        assertEquals("Wi-Fi 7", ConnectionInfoFormatter.formatWifiStandard(8))
        assertNull(ConnectionInfoFormatter.formatWifiStandard(0))

        assertEquals("255.255.255.0", ConnectionInfoFormatter.computeSubnetMask(24))
        assertEquals("255.255.0.0", ConnectionInfoFormatter.computeSubnetMask(16))
        assertEquals("0.0.0.0", ConnectionInfoFormatter.computeSubnetMask(0))
        assertNull(ConnectionInfoFormatter.computeSubnetMask(33))

        assertEquals("150 Mbps", ConnectionInfoFormatter.formatBandwidthKbps(150_000))
        assertEquals("1.2 Gbps", ConnectionInfoFormatter.formatBandwidthKbps(1_200_000))
        assertEquals("512 Kbps", ConnectionInfoFormatter.formatBandwidthKbps(512))
        assertNull(ConnectionInfoFormatter.formatBandwidthKbps(0))

        val share = ConnectionInfoFormatter.formatSpeedTestShareText(
            downloadMbps = 250.4,
            uploadMbps = 98.2,
            pingMs = 14,
            jitterMs = 3,
            loadedDownloadPingMs = 24,
            loadedUploadPingMs = 31,
            transport = "Wi-Fi",
            edgePop = "MAA",
        )
        assertTrue(share.contains("250 Mbps"))
        assertTrue(share.contains("98.2 Mbps"))
        assertTrue(share.contains("Edge MAA"))
    }

    @Test
    fun publicIpHistoryDeduplicatesConsecutiveAndCaps() {
        val e1 = PublicIpHistoryEntry("1.2.3.4", "MAA", "IN", "Wi-Fi", 1000L)
        val same = PublicIpHistoryEntry("1.2.3.4", "MAA", "IN", "Wi-Fi", 2000L)
        val e2 = PublicIpHistoryEntry("5.6.7.8", "SIN", "SG", "Cellular", 3000L)

        var list = PublicIpHistory.record(emptyList(), e1)
        list = PublicIpHistory.record(list, same)
        assertEquals(1, list.size)

        list = PublicIpHistory.record(list, e2)
        assertEquals(2, list.size)
        assertEquals("5.6.7.8", list.first().ip)

        val decoded = PublicIpHistory.decode(PublicIpHistory.encode(list))
        assertEquals(list, decoded)
    }

    @Test
    fun connectivityEventLogDeduplicatesConsecutive() {
        val ev1 = ConnectivityEvent(1000L, "Wi-Fi · Online", isOnline = true)
        val ev2 = ConnectivityEvent(2000L, "Wi-Fi · Online", isOnline = true)
        val ev3 = ConnectivityEvent(3000L, "Offline", isOnline = false)
        var log = ConnectivityEventLog.append(emptyList(), ev1)
        log = ConnectivityEventLog.append(log, ev2)
        assertEquals(1, log.size)
        log = ConnectivityEventLog.append(log, ev3)
        assertEquals(2, log.size)
        assertEquals("Offline", log.first().summary)
    }

    @Test
    fun subnetCalculatorComputesCidrCorrectly() {
        val s24 = SubnetCalculator.calculate("192.168.1.42/24")
        assertNotNull(s24)
        assertEquals("192.168.1.0", s24!!.networkAddress)
        assertEquals("192.168.1.255", s24.broadcastAddress)
        assertEquals("255.255.255.0", s24.subnetMask)
        assertEquals("0.0.0.255", s24.wildcardMask)
        assertEquals("192.168.1.1", s24.firstUsableHost)
        assertEquals("192.168.1.254", s24.lastUsableHost)
        assertEquals(254L, s24.usableHosts)
        assertEquals("Private (RFC 1918)", s24.scope)

        val s32 = SubnetCalculator.calculate("8.8.8.8/32")
        assertEquals(1L, s32!!.usableHosts)
        assertEquals("Public", s32.scope)

        assertNull(SubnetCalculator.calculate("999.1.1.1/24"))
        assertNull(SubnetCalculator.calculate("10.0.0.1/40"))
    }

    @Test
    fun pingAndTracerouteParsingAndValidation() {
        assertEquals("1.1.1.1", PingModels.normalizeHost("1.1.1.1"))
        assertEquals("cloudflare.com", PingModels.normalizeHost("https://cloudflare.com/path"))
        assertNull(PingModels.normalizeHost("-c 1 1.1.1.1"))
        assertNull(PingModels.normalizeHost("1.1.1.1; rm -rf /"))

        val line = "64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=12.4 ms"
        val parsed = PingModels.parsePingLine(line, seq = 1, fallbackHost = "1.1.1.1")
        assertNotNull(parsed)
        assertEquals(12.4, parsed!!.latencyMs!!, 0.01)
        assertEquals(57, parsed.ttl)

        val hop = PingModels.parseHopFromPingOutput("From 10.0.0.1 icmp_seq=1 Time to live exceeded", hop = 1)
        assertEquals("10.0.0.1", hop.address)

        val summary = PingModels.summarize(
            listOf(
                PingSample(1, "1.1.1.1", 10.0),
                PingSample(2, "1.1.1.1", 20.0),
                PingSample(3, "1.1.1.1", null, error = "Timeout"),
            ),
        )
        assertEquals(3, summary.sent)
        assertEquals(2, summary.received)
        assertEquals(33, summary.lossPercent)
        assertEquals(15.0, summary.avgMs!!, 0.01)
    }

    @Test
    fun tlsAndHttpsNormalizationAndEndpointCodec() {
        assertEquals("https://example.com/status", TlsAndHttpModels.normalizeHttpsUrl("http://example.com/status"))
        assertEquals("https://cloudflare.com", TlsAndHttpModels.normalizeHttpsUrl("cloudflare.com"))
        assertNull(TlsAndHttpModels.normalizeHttpsUrl("not a url"))

        assertEquals("cloudflare.com" to 443, TlsAndHttpModels.parseHostAndPort("cloudflare.com"))
        assertEquals("example.com" to 8443, TlsAndHttpModels.parseHostAndPort("https://example.com:8443/foo"))
        assertEquals("Let's Encrypt R3", TlsAndHttpModels.extractCnOrFirstField("C=US, O=Let's Encrypt, CN=Let's Encrypt R3"))

        val eps = listOf(SavedEndpoint("1", "Cloudflare", "https://cloudflare.com"))
        assertEquals(eps, TlsAndHttpModels.decodeSavedEndpoints(TlsAndHttpModels.encodeSavedEndpoints(eps)))
    }

    @Test
    fun rdapUrlBuilderAndParser() {
        val (q1, u1) = RdapModels.buildRdapUrl("cloudflare.com")!!
        assertEquals("cloudflare.com", q1)
        assertEquals("https://rdap.org/domain/cloudflare.com", u1)

        val (q2, u2) = RdapModels.buildRdapUrl("1.1.1.1")!!
        assertEquals("1.1.1.1", q2)
        assertEquals("https://rdap.org/ip/1.1.1.1", u2)

        val sampleJson = """
            {
              "ldhName": "EXAMPLE.COM",
              "handle": "2336799_DOMAIN_COM-VRSN",
              "status": ["client transfer prohibited"],
              "events": [
                {"eventAction": "registration", "eventDate": "1995-08-14T04:00:00Z"},
                {"eventAction": "expiration", "eventDate": "2027-08-13T04:00:00Z"}
              ],
              "nameservers": [{"ldhName": "A.IANA-SERVERS.NET"}],
              "entities": [
                {
                  "roles": ["registrar"],
                  "vcardArray": ["vcard", [["fn", {}, "text", "Example Registrar"]]]
                }
              ]
            }
        """.trimIndent()
        val parsed = RdapModels.parse(sampleJson, "example.com", isIp = false)
        assertNotNull(parsed)
        assertEquals("EXAMPLE.COM", parsed!!.name)
        assertEquals("Example Registrar", parsed.registrarOrOrg)
        assertEquals("1995-08-14", parsed.createdDate)
        assertEquals("2027-08-13", parsed.expiryDate)
        assertEquals(listOf("A.IANA-SERVERS.NET"), parsed.nameservers)
    }
}
