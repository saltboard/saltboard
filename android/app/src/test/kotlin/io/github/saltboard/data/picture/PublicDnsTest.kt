// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import java.net.InetAddress
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Addresses the profile picture's client may connect to: those of the public internet alone. */
class PublicDnsTest {
    @Test
    fun publicAddresses() {
        listOf(
            "1.1.1.1", "9.255.255.255", "11.0.0.0", "52.216.0.1", "100.63.255.255", "100.128.0.0",
            "172.15.255.255", "172.32.0.0", "192.167.255.255", "192.169.0.0", "223.255.255.255",
            "2606:4700:4700::1111", "2a00:1450::1", "2001:4860:4860::8888",
            // An IPv4 address behind NAT64.
            "64:ff9b::1.1.1.1",
        ).forEach { assertTrue(it, address(it).isPublic()) }
    }

    @Test
    fun addressesOfThePhoneAndOfLocalNetworks() {
        listOf(
            "0.0.0.0", "0.1.2.3", "10.0.0.1", "10.255.255.255", "100.64.0.1", "127.0.0.1",
            "127.255.0.1", "169.254.169.254", "172.16.0.1", "172.31.255.255", "192.0.0.1",
            "192.0.2.1", "192.88.99.1", "192.168.0.1", "198.18.0.1", "198.19.255.255",
            "198.51.100.1", "203.0.113.1", "224.0.0.251", "239.1.1.1", "240.0.0.1",
            "255.255.255.255", "::", "::1", "fe80::1", "fec0::1", "fc00::1", "fd12:3456::1",
            "ff02::1", "ff0e::1", "2001::1", "2001:db8::1", "2002:0a00:0001::1", "3fff::1",
            "4000::1", "100::1", "64:ff9b::10.0.0.1", "64:ff9b::127.0.0.1", "64:ff9b:1::1",
            "::10.0.0.1",
        ).forEach { assertFalse(it, address(it).isPublic()) }
    }

    @Test
    fun anIpv4AddressMappedToIpv6CountsAsIpv4() {
        fun mapped(vararg v4: Int) = InetAddress.getByAddress(
            ByteArray(10) + byteArrayOf(-1, -1) + v4.map { it.toByte() }.toByteArray(),
        )
        assertFalse(mapped(10, 0, 0, 1).isPublic())
        assertFalse(mapped(127, 0, 0, 1).isPublic())
        assertTrue(mapped(1, 1, 1, 1).isPublic())
    }

    @Test
    fun oneLocalAddressRefusesTheName() {
        fun lookup(vararg found: String) =
            PublicDns(Dns { found.map(::address) }).lookup("pictures.example")
        assertEquals(listOf(address("1.1.1.1")), lookup("1.1.1.1"))
        assertThrows(LocalAddressException::class.java) { lookup("192.168.0.1") }
        assertThrows(LocalAddressException::class.java) { lookup("1.1.1.1", "::1") }
    }

    private fun address(literal: String): InetAddress = InetAddress.getByName(literal)
}
