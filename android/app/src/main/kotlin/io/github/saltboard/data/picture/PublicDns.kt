// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import okhttp3.Dns

/**
 * Resolves names for the profile picture's client and refuses a name that leads into the phone or
 * the local network. OkHttp connects to exactly the addresses returned here, so a server that
 * changes its answer between a check and the connection (DNS rebinding) gains nothing. One local
 * address among several refuses the whole name.
 */
internal class PublicDns(private val resolver: Dns) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = resolver.lookup(hostname)
        if (!addresses.all { it.isPublic() }) throw LocalAddressException()
        return addresses
    }
}

/** A name of the profile picture led to an address that is not on the public internet. */
internal class LocalAddressException : UnknownHostException("Refused an address that is not public")

/** Whether this address is one of the public internet, by the special-purpose lists of IANA. */
internal fun InetAddress.isPublic(): Boolean {
    val bytes = address
    if (this is Inet4Address) return LOCAL_V4.none { it.contains(bytes) }
    // An IPv6-only mobile network reaches IPv4 servers through addresses that hold theirs.
    if (NAT64.contains(bytes)) {
        return InetAddress.getByAddress(
            bytes.copyOfRange(NAT64_PREFIX_BYTES, bytes.size),
        ).isPublic()
    }
    return GLOBAL_V6.contains(bytes) && SPECIAL_V6.none { it.contains(bytes) }
}

/** The addresses whose first [bits] are those of [prefix]. */
private class Block(prefix: String, private val bits: Int) {
    // A literal address: nothing is looked up.
    private val start = InetAddress.getByName(prefix).address

    fun contains(address: ByteArray): Boolean = address.size == start.size &&
        (0 until bits).all { bit -> address.bit(bit) == start.bit(bit) }

    private fun ByteArray.bit(index: Int): Int =
        (this[index / Byte.SIZE_BITS].toInt() shr (Byte.SIZE_BITS - 1 - index % Byte.SIZE_BITS)) and
            1
}

/** IPv4 addresses that are not public. */
private val LOCAL_V4 = listOf(
    Block("0.0.0.0", 8), // this network, unspecified
    Block("10.0.0.0", 8), // private
    Block("100.64.0.0", 10), // shared address space of providers
    Block("127.0.0.0", 8), // loopback
    Block("169.254.0.0", 16), // link-local
    Block("172.16.0.0", 12), // private
    Block("192.0.0.0", 24), // protocol assignments
    Block("192.0.2.0", 24), // documentation
    Block("192.88.99.0", 24), // former 6to4 relays
    Block("192.168.0.0", 16), // private
    Block("198.18.0.0", 15), // benchmarks
    Block("198.51.100.0", 24), // documentation
    Block("203.0.113.0", 24), // documentation
    Block("224.0.0.0", 4), // multicast
    Block("240.0.0.0", 4), // reserved, broadcast
)

/**
 * The one block of global IPv6 addresses. Everything outside it is refused: loopback, unspecified,
 * link-local, unique local, multicast, IPv4-mapped and what is not assigned yet.
 */
private val GLOBAL_V6 = Block("2000::", 3)

/** Parts of [GLOBAL_V6] that are not ordinary public addresses. */
private val SPECIAL_V6 = listOf(
    Block("2001::", 23), // protocol assignments, Teredo
    Block("2001:db8::", 32), // documentation
    Block("2002::", 16), // 6to4, which holds an IPv4 address
    Block("3fff::", 20), // documentation
)

/** IPv4 addresses behind NAT64; the last four bytes are the IPv4 address. */
private val NAT64 = Block("64:ff9b::", 96)
private const val NAT64_PREFIX_BYTES = 12
