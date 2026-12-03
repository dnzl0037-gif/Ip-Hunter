package com.example

import com.example.domain.IpAddressParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IpAddressParserTest {

    @Test
    fun `parseIpv4 accepts valid IPv4 and rejects invalid strings`() {
        assertEquals("100.120.14.250", IpAddressParser.parseIpv4(" 100.120.14.250 "))
        assertEquals("0.0.0.0", IpAddressParser.parseIpv4("0.0.0.0"))
        assertEquals("255.255.255.255", IpAddressParser.parseIpv4("255.255.255.255"))

        assertNull(IpAddressParser.parseIpv4("256.1.1.1"))
        assertNull(IpAddressParser.parseIpv4("100.01.1.1"))
        assertNull(IpAddressParser.parseIpv4("2001:db8::1"))
        assertNull(IpAddressParser.parseIpv4("100.120.1.250/32"))
        assertNull(IpAddressParser.parseIpv4(""))
    }

    @Test
    fun `extractIpv4 strips CIDR prefix and interface scope`() {
        assertEquals("100.120.5.250", IpAddressParser.extractIpv4("100.120.5.250/32"))
        assertEquals("100.120.5.250", IpAddressParser.extractIpv4("100.120.5.250%rmnet_data0"))
        assertNull(IpAddressParser.extractIpv4("fe80::1%rmnet0"))
        assertNull(IpAddressParser.extractIpv4(null))
    }

    @Test
    fun `selectBestCellularIpv4 filters loopback link-local unspecified and prefers CGNAT`() {
        val selected = IpAddressParser.selectBestCellularIpv4(
            listOf(
                "127.0.0.1",
                "169.254.10.20",
                "0.0.0.0",
                "fe80::1",
                "192.0.0.4",
                "100.120.14.8/32",
            )
        )
        assertEquals("100.120.14.8", selected)
    }

    @Test
    fun `selectBestCellularIpv4 falls back to non-CGNAT valid IPv4 when no 100_64 address exists`() {
        val selected = IpAddressParser.selectBestCellularIpv4(
            listOf("127.0.0.1", "10.45.12.99")
        )
        assertEquals("10.45.12.99", selected)
    }

    @Test
    fun `selectBestCellularIpv4 returns null when only non-routable local addresses exist`() {
        val selected = IpAddressParser.selectBestCellularIpv4(
            listOf("127.0.0.1", "169.254.1.2", "0.0.0.0", "::1")
        )
        assertNull(selected)
    }
}
