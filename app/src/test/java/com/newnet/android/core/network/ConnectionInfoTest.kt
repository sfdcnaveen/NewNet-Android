package com.newnet.android.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectionInfoTest {

    @Test
    fun parsesCloudflareTraceOutput() {
        val sample = """
            fl=765f170
            ip=203.0.113.10
            colo=MAA
            loc=IN
        """.trimIndent()
        val info = ConnectionInfoFormatter.parseCloudflareTrace(sample)
        assertEquals("203.0.113.10", info.ip)
        assertEquals("MAA", info.colo)
        assertEquals("IN", info.loc)
    }

    @Test
    fun formatsFrequencyBandsAndSignalStrength() {
        assertEquals("2.4 GHz", ConnectionInfoFormatter.formatFrequencyBand(2437))
        assertEquals("5 GHz", ConnectionInfoFormatter.formatFrequencyBand(5180))
        assertEquals("6 GHz", ConnectionInfoFormatter.formatFrequencyBand(6175))
        assertNull(ConnectionInfoFormatter.formatFrequencyBand(null))

        assertEquals("-48 dBm · Excellent", ConnectionInfoFormatter.formatSignalStrength(-48))
        assertEquals("-62 dBm · Good", ConnectionInfoFormatter.formatSignalStrength(-62))
        assertEquals("-72 dBm · Fair", ConnectionInfoFormatter.formatSignalStrength(-72))
        assertEquals("-85 dBm · Weak", ConnectionInfoFormatter.formatSignalStrength(-85))
        assertNull(ConnectionInfoFormatter.formatSignalStrength(0))
    }
}
