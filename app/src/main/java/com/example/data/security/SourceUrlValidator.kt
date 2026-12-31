package com.example.data.security

import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI

data class UrlValidationResult(
    val isValid: Boolean,
    val normalizedUrl: String = "",
    val errorReason: String? = null
)

class SourceUrlValidator(
    private val allowLoopbackForTests: Boolean = false,
    private val requireHttpsForExternal: Boolean = !allowLoopbackForTests
) {
    fun validateOptional(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult(isValid = true, normalizedUrl = "")
        }
        return validateRequired(trimmed)
    }

    fun validateRequired(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult(isValid = false, errorReason = "Source address cannot be empty.")
        }
        if (trimmed.length > MAX_URL_LENGTH) {
            return UrlValidationResult(
                isValid = false,
                errorReason = "Source address exceeds $MAX_URL_LENGTH characters."
            )
        }
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return UrlValidationResult(
                isValid = false,
                errorReason = "Source address cannot contain whitespace or control characters."
            )
        }

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return UrlValidationResult(isValid = false, errorReason = "Malformed source URL syntax.")
        }

        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") {
            return UrlValidationResult(
                isValid = false,
                errorReason = "Only https:// or http:// source addresses are permitted."
            )
        }
        if (requireHttpsForExternal && scheme != "https") {
            return UrlValidationResult(
                isValid = false,
                errorReason = "External platform sources must use encrypted HTTPS (https://)."
            )
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return UrlValidationResult(
                isValid = false,
                errorReason = "Embedded credentials (user:pass@host) are forbidden in source URLs. Use the Credential Vault."
            )
        }

        val host = uri.host?.lowercase()
            ?: return UrlValidationResult(isValid = false, errorReason = "Source URL must include a valid host.")

        if (!allowLoopbackForTests && isDisallowedInternalHost(host)) {
            return UrlValidationResult(
                isValid = false,
                errorReason = "Loopback, link-local, metadata, or private network hosts are not permitted for external platform sources."
            )
        }

        return UrlValidationResult(isValid = true, normalizedUrl = trimmed)
    }

    internal fun isDisallowedInternalHost(host: String): Boolean {
        val clean = host.trim().trimEnd('.')
        if (clean.isEmpty()) return true
        if (clean == "localhost" ||
            clean.endsWith(".localhost") ||
            clean.endsWith(".local") ||
            clean.endsWith(".internal") ||
            clean == "metadata.google.internal"
        ) {
            return true
        }
        val literal = clean.trim('[', ']')
        if (literal == "127.0.0.1" ||
            literal == "::1" ||
            literal == "::" ||
            literal == "0.0.0.0" ||
            literal == "169.254.169.254" ||
            literal.startsWith("0x") ||
            Regex("^\\d+$").matches(literal) // decimal integer IP bypass (e.g., 2130706433)
        ) {
            return true
        }
        if (isDisallowedIpv4Literal(literal)) return true
        if (isDisallowedIpv6Literal(literal)) return true

        // Check ALL resolved DNS records to prevent multi-A / DNS rebinding internal targets
        return try {
            val addresses = InetAddress.getAllByName(literal)
            addresses.any { isDisallowedAddress(it) }
        } catch (_: Exception) {
            false
        }
    }

    private fun isDisallowedIpv4Literal(literal: String): Boolean {
        val ipv4Match = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(literal)
            ?: return false
        val octets = ipv4Match.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return true
        val a = octets[0]
        val b = octets[1]
        return a == 0 ||
            a == 10 ||
            a == 127 ||
            (a == 100 && b in 64..127) || // RFC 6598 CGNAT
            (a == 169 && b == 254) || // Link-local / cloud metadata
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a in 224..255) // Multicast & reserved
    }

    private fun isDisallowedIpv6Literal(literal: String): Boolean {
        val lower = literal.lowercase()
        if (!lower.contains(':')) return false
        if (lower == "::1" || lower == "::") return true
        if (lower.startsWith("fc") || lower.startsWith("fd")) return true // Unique Local fc00::/7
        if (lower.startsWith("fe8") || lower.startsWith("fe9") || lower.startsWith("fea") || lower.startsWith("feb")) return true // Link-local fe80::/10
        if (lower.startsWith("ff")) return true // Multicast ff00::/8
        if (lower.startsWith("::ffff:")) {
            val mapped = lower.removePrefix("::ffff:")
            if (isDisallowedIpv4Literal(mapped)) return true
        }
        return false
    }

    private fun isDisallowedAddress(addr: InetAddress): Boolean {
        if (addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isAnyLocalAddress ||
            addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        if (bytes.size == 4) {
            val a = bytes[0].toInt() and 0xFF
            val b = bytes[1].toInt() and 0xFF
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 100 && b in 64..127) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a >= 224) return true
        } else if (bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if ((b0 and 0xFE) == 0xFC) return true // fc00::/7 ULA
            if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true // fe80::/10
            // IPv4-mapped IPv6 ::ffff:a.b.c.d
            val isMappedV4 = (0..9).all { bytes[it].toInt() == 0 } &&
                (bytes[10].toInt() and 0xFF) == 0xFF &&
                (bytes[11].toInt() and 0xFF) == 0xFF
            if (isMappedV4) {
                val a = bytes[12].toInt() and 0xFF
                val b = bytes[13].toInt() and 0xFF
                if (a == 0 || a == 10 || a == 127 || (a == 100 && b in 64..127) ||
                    (a == 169 && b == 254) || (a == 172 && b in 16..31) ||
                    (a == 192 && b == 168) || a >= 224
                ) return true
            }
        }
        return addr is Inet4Address && addr.hostAddress == "169.254.169.254"
    }

    companion object {
        const val MAX_URL_LENGTH = 500
    }
}
