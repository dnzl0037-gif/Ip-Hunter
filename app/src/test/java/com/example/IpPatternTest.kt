package com.example

import com.example.domain.IpPattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IpPatternTest {

    @Test
    fun `default pattern matches valid targets and rejects non-matches`() {
        val pattern = IpPattern.parse(IpPattern.DEFAULT_PATTERN).getOrThrow()

        assertTrue(pattern.matches("100.120.0.250"))
        assertTrue(pattern.matches("100.120.14.250"))
        assertTrue(pattern.matches("100.120.255.250"))

        assertFalse(pattern.matches("100.120.14.8"))
        assertFalse(pattern.matches("100.121.14.250"))
        assertFalse(pattern.matches("10.120.14.250"))
        assertFalse(pattern.matches("100.120.14.251"))
    }

    @Test
    fun `wildcard patterns in different octet positions work`() {
        val thirdFixedFourthWild = IpPattern.parse("100.120.99.*").getOrThrow()
        assertTrue(thirdFixedFourthWild.matches("100.120.99.1"))
        assertTrue(thirdFixedFourthWild.matches("100.120.99.255"))
        assertFalse(thirdFixedFourthWild.matches("100.120.98.1"))

        val allWildcards = IpPattern.parse("*.*.*.*").getOrThrow()
        assertTrue(allWildcards.matches("0.0.0.0"))
        assertTrue(allWildcards.matches("255.255.255.255"))

        val exactPattern = IpPattern.parse("100.64.12.250").getOrThrow()
        assertTrue(exactPattern.matches(" 100.64.12.250 "))
        assertFalse(exactPattern.matches("100.64.12.251"))
    }

    @Test
    fun `invalid patterns are rejected with descriptive errors`() {
        val invalidInputs = listOf(
            "",
            "   ",
            "100.120.250",
            "100.120.1.2.3",
            "256.120.*.250",
            "-1.120.*.250",
            "100.020.*.250",
            "100.120.*1.250",
            "100.abc.*.250",
            "100..120.250",
            "100.120.1.250.",
            "100.120. 1.250",
        )

        invalidInputs.forEach { raw ->
            assertNull("Expected null for '$raw'", IpPattern.parseOrNull(raw))
            assertNotNull("Expected error message for '$raw'", IpPattern.validateError(raw))
        }
    }

    @Test
    fun `matches returns false for invalid candidate IPv4 strings`() {
        val pattern = IpPattern.parse("*.*.*.*").getOrThrow()

        assertFalse(pattern.matches(""))
        assertFalse(pattern.matches("fe80::1"))
        assertFalse(pattern.matches("100.120.1.250/32"))
        assertFalse(pattern.matches("100.120.300.250"))
        assertFalse(pattern.matches("100.120.01.250"))
        assertFalse(pattern.matches("100.120.1"))
    }

    @Test
    fun `valid boundary octets 0 and 255 parse cleanly`() {
        val pattern = IpPattern.parse("0.255.*.0").getOrThrow()
        assertEquals("0.255.*.0", pattern.raw)
        assertTrue(pattern.matches("0.255.42.0"))
        assertFalse(pattern.matches("0.255.42.1"))
    }
}
