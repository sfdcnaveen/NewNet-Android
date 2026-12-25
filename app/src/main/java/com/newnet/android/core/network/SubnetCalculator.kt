package com.newnet.android.core.network

data class SubnetInfo(
    val inputCidr: String,
    val ipAddress: String,
    val prefixLength: Int,
    val subnetMask: String,
    val wildcardMask: String,
    val networkAddress: String,
    val broadcastAddress: String,
    val firstUsableHost: String,
    val lastUsableHost: String,
    val totalAddresses: Long,
    val usableHosts: Long,
    val ipClass: String,
    val scope: String,
)

/**
 * 100% offline pure Kotlin IPv4 / CIDR subnet calculator.
 */
object SubnetCalculator {

    fun calculate(rawInput: String): SubnetInfo? {
        val trimmed = rawInput.trim()
        val parts = trimmed.split('/')
        if (parts.size !in 1..2) return null

        val ipLong = parseIpv4(parts[0]) ?: return null
        val prefix = if (parts.size == 2) {
            parts[1].trim().toIntOrNull()?.takeIf { it in 0..32 } ?: return null
        } else {
            24
        }

        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val wildcard = mask xor 0xFFFFFFFFL
        val network = ipLong and mask
        val broadcast = network or wildcard

        val total = 1L shl (32 - prefix)
        val (firstHost, lastHost, usable) = when (prefix) {
            32 -> Triple(network, network, 1L)
            31 -> Triple(network, broadcast, 2L)
            else -> Triple(network + 1L, broadcast - 1L, (total - 2L).coerceAtLeast(0L))
        }

        val firstOctet = ((ipLong shr 24) and 0xFFL).toInt()
        val secondOctet = ((ipLong shr 16) and 0xFFL).toInt()
        val ipClass = when (firstOctet) {
            in 1..126 -> "Class A"
            127 -> "Loopback"
            in 128..191 -> "Class B"
            in 192..223 -> "Class C"
            in 224..239 -> "Class D (Multicast)"
            else -> "Class E / Reserved"
        }
        val scope = when {
            firstOctet == 10 -> "Private (RFC 1918)"
            firstOctet == 172 && secondOctet in 16..31 -> "Private (RFC 1918)"
            firstOctet == 192 && secondOctet == 168 -> "Private (RFC 1918)"
            firstOctet == 100 && secondOctet in 64..127 -> "CGNAT (RFC 6598)"
            firstOctet == 127 -> "Loopback"
            firstOctet == 169 && secondOctet == 254 -> "Link-local"
            firstOctet in 224..239 -> "Multicast"
            else -> "Public"
        }

        return SubnetInfo(
            inputCidr = "${formatIpv4(ipLong)}/$prefix",
            ipAddress = formatIpv4(ipLong),
            prefixLength = prefix,
            subnetMask = formatIpv4(mask),
            wildcardMask = formatIpv4(wildcard),
            networkAddress = formatIpv4(network),
            broadcastAddress = formatIpv4(broadcast),
            firstUsableHost = formatIpv4(firstHost),
            lastUsableHost = formatIpv4(lastHost),
            totalAddresses = total,
            usableHosts = usable,
            ipClass = ipClass,
            scope = scope,
        )
    }

    fun parseIpv4(ip: String): Long? {
        val octets = ip.trim().split('.')
        if (octets.size != 4) return null
        var result = 0L
        for (part in octets) {
            if (part.isEmpty() || part.length > 3 || !part.all(Char::isDigit)) return null
            val value = part.toIntOrNull() ?: return null
            if (value !in 0..255) return null
            result = (result shl 8) or value.toLong()
        }
        return result
    }

    fun formatIpv4(value: Long): String =
        "${(value shr 24) and 0xFF}.${(value shr 16) and 0xFF}.${(value shr 8) and 0xFF}.${value and 0xFF}"
}
