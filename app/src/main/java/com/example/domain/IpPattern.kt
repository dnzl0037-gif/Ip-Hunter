package com.example.domain

/**
 * Represents a parsed IPv4 pattern supporting `*` wildcards per octet,
 * such as `100.120.*.250` or `100.120.99.*`.
 */
class IpPattern private constructor(
    val raw: String,
    val octets: List<OctetMatcher>,
) {
    sealed interface OctetMatcher {
        data object Wildcard : OctetMatcher
        data class Exact(val value: Int) : OctetMatcher
    }

    fun matches(ipv4: String): Boolean {
        val candidate = IpAddressParser.parseIpv4Octets(ipv4) ?: return false
        return octets.indices.all { index ->
            when (val matcher = octets[index]) {
                OctetMatcher.Wildcard -> true
                is OctetMatcher.Exact -> candidate[index] == matcher.value
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IpPattern) return false
        return octets == other.octets
    }

    override fun hashCode(): Int = octets.hashCode()

    override fun toString(): String = raw

    companion object {
        const val DEFAULT_PATTERN = "100.120.*.250"

        fun parse(pattern: String): Result<IpPattern> {
            val trimmed = pattern.trim()
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("Pattern cannot be empty"))
            }
            val parts = trimmed.split('.')
            if (parts.size != 4) {
                return Result.failure(
                    IllegalArgumentException("Pattern must have 4 dot-separated octets (e.g. 100.120.*.250)")
                )
            }

            val matchers = ArrayList<OctetMatcher>(4)
            parts.forEachIndexed { index, part ->
                if (part == "*") {
                    matchers.add(OctetMatcher.Wildcard)
                } else {
                    val value = parseStrictOctet(part)
                        ?: return Result.failure(
                            IllegalArgumentException(
                                "Octet ${index + 1} ('$part') must be 0-255 or '*'"
                            )
                        )
                    matchers.add(OctetMatcher.Exact(value))
                }
            }

            return Result.success(IpPattern(trimmed, matchers))
        }

        fun parseOrNull(pattern: String): IpPattern? = parse(pattern).getOrNull()

        fun validateError(pattern: String): String? = parse(pattern).exceptionOrNull()?.message

        internal fun parseStrictOctet(segment: String): Int? {
            if (segment.isEmpty() || segment.length > 3) return null
            if (!segment.all { it in '0'..'9' }) return null
            if (segment.length > 1 && segment.startsWith('0')) return null
            val value = segment.toIntOrNull() ?: return null
            return value.takeIf { it in 0..255 }
        }
    }
}
