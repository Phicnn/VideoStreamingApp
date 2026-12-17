package com.beswatch.app.data.archive

import java.net.InetAddress

/**
 * ARTWORK-IANA-1 (2026-12-17), offline conservative special-purpose exclusion policy.
 * References: https://www.iana.org/assignments/iana-ipv4-special-registry/
 *             https://www.iana.org/assignments/iana-ipv6-special-registry/
 * Deliberately excludes entire special-purpose aggregates, even globally reachable exceptions
 * (e.g. PCP/TURN anycast, AS112, AMT). IPv6 admits only 2000::/3 minus the listed special ranges.
 * No runtime registry service and no change to playback's historical classification.
 * Review/update this version and its boundary tests together when registry policy changes.
 */
internal object ArtworkPublicAddress {
    const val VERSION = "ARTWORK-IANA-1"

    fun parse(raw: String): InetAddress? = runCatching {
        require(raw == raw.trim() && raw.isNotEmpty() && '%' !in raw)
        val text = raw.removeSurrounding("[", "]")
        if (':' in text) {
            require(text.all { it in "0123456789abcdefABCDEF:" }) // no mapped/dotted or scoped form
        } else {
            val parts = text.split('.')
            require(parts.size == 4 && parts.all {
                it.length in 1..3 && it.all { c -> c in '0'..'9' } &&
                    (it.length == 1 || it[0] != '0') && it.toInt() in 0..255
            })
        }
        InetAddress.getByName(text).also {
            require(':' !in text || it.address.size == 16) // no IPv4-mapped alternate syntax
        } // numeric only: never a hostname lookup
    }.getOrNull()

    private val v4 = listOf(
        "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8",
        "169.254.0.0/16", "172.16.0.0/12", "192.0.0.0/24", "192.0.2.0/24",
        "192.31.196.0/24", "192.52.193.0/24", "192.88.99.0/24", "192.168.0.0/16",
        "192.175.48.0/24", "198.18.0.0/15", "198.51.100.0/24", "203.0.113.0/24",
        "224.0.0.0/4", "240.0.0.0/4",
    )
    private val v6 = listOf("2001::/23", "2001:db8::/32", "2002::/16", "2620:4f:8000::/48", "3fff::/20")
    private val blocked = (v4 + v6).map {
        val (address, bits) = it.split('/')
        requireNotNull(parse(address)).address to bits.toInt()
    }

    fun allowed(address: InetAddress): Boolean {
        val bytes = address.address
        if (bytes.size != 4 && (bytes.size != 16 || (bytes[0].toInt() and 0xe0) != 0x20)) return false
        return blocked.none { (network, bits) ->
            network.size == bytes.size && (0 until bits).all { bit ->
                val mask = 1 shl (7 - bit % 8)
                (network[bit / 8].toInt() and mask) == (bytes[bit / 8].toInt() and mask)
            }
        }
    }

    fun answers(raw: List<String>): Set<InetAddress>? {
        if (raw.isEmpty() || raw.size > 64) return null
        val addresses = raw.map { parse(it) ?: return null }.toSet()
        return addresses.takeIf { it.all(::allowed) }
    }
}
