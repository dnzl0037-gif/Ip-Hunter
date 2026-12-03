package com.example.domain

/**
 * Pure-Kotlin IPv4 parsing and carrier-address selection utilities.
 */
object IpAddressParser {

    fun parseIpv4Octets(raw: String): IntArray? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split('.')
        if (parts.size != 4) return null

        val result = IntArray(4)
        for (i in 0 until 4) {
            val value = IpPattern.parseStrictOctet(parts[i]) ?: return null
            result[i] = value
        }
        return result
    }

    fun parseIpv4(raw: String): String? {
        val octets = parseIpv4Octets(raw) ?: return null
        return "${octets[0]}.${octets[1]}.${octets[2]}.${octets[3]}"
    }

    /**
     * Parses an IPv4 string that may optionally include a CIDR prefix length (e.g. `100.120.4.250/32`)
     * or an interface scope suffix, returning the normalized dotted-quad IPv4 string or null.
     */
    fun extractIpv4(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .substringBefore('/')
            .substringBefore('%')
        return parseIpv4(cleaned)
    }

    fun isLoopback(octets: IntArray): Boolean = octets[0] == 127

    fun isLinkLocal(octets: IntArray): Boolean = octets[0] == 169 && octets[1] == 254

    fun isUnspecified(octets: IntArray): Boolean =
        octets[0] == 0 && octets[1] == 0 && octets[2] == 0 && octets[3] == 0

    /**
     * Carrier-Grade NAT space (100.64.0.0/10, i.e., 100.64.0.0 - 100.127.255.255),
     * commonly used by mobile operators for internal cellular IPs.
     */
    fun isCgnat(octets: IntArray): Boolean = octets[0] == 100 && octets[1] in 64..127

    /**
     * Filters out invalid, loopback, link-local, and 0.0.0.0 addresses,
     * preferring carrier-grade NAT (100.64.0.0/10) addresses if multiple exist.
     */
    fun selectBestCellularIpv4(candidates: Iterable<String?>): String? {
        val valid = candidates
            .mapNotNull { extractIpv4(it) }
            .mapNotNull { ip ->
                val octets = parseIpv4Octets(ip) ?: return@mapNotNull null
                if (isLoopback(octets) || isLinkLocal(octets) || isUnspecified(octets)) {
                    null
                } else {
                    ip to octets
                }
            }

        if (valid.isEmpty()) return null
        val cgnatMatch = valid.firstOrNull { (_, octets) -> isCgnat(octets) }
        return (cgnatMatch ?: valid.first()).first
    }
}
