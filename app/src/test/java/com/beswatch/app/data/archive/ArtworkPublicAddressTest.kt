package com.beswatch.app.data.archive

import org.junit.Assert.*
import org.junit.Test

class ArtworkPublicAddressTest {
    @Test fun offlinePolicyVersionAndWholeAnswerSetFailClosed() {
        assertEquals("ARTWORK-IANA-1", ArtworkPublicAddress.VERSION)
        for (answers in listOf(emptyList(), listOf("93.184.216.34", "127.0.0.1"),
            listOf("93.184.216.34", "fe80::1"), listOf("hostname.test"), List(65) { "8.8.8.8" })) {
            assertNull(ArtworkPublicAddress.answers(answers))
        }
        assertEquals(2, ArtworkPublicAddress.answers(listOf("8.8.8.8", "2606:4700:4700::1111"))!!.size)
    }

    @Test fun specialPurposeIpv4AggregatesAreRejectedIncludingGloballyReachableExceptions() {
        for (ip in listOf(
            "0.0.0.0", "0.255.255.255", "10.0.0.0", "10.255.255.255", "100.64.0.0", "100.127.255.255",
            "127.0.0.1", "169.254.169.254", "172.16.0.0", "172.31.255.255", "192.0.0.9",
            "192.0.2.1", "192.31.196.1", "192.52.193.255", "192.88.99.2", "192.168.1.1",
            "192.175.48.1", "198.18.0.0", "198.19.255.255", "198.51.100.1", "203.0.113.255",
            "224.0.0.0", "239.255.255.255", "240.0.0.0", "255.255.255.255",
        )) assertNull(ip, ArtworkPublicAddress.answers(listOf(ip)))
        for (ip in listOf("1.0.0.1", "100.63.255.255", "100.128.0.0", "172.15.255.255",
            "172.32.0.0", "192.0.1.1", "198.17.255.255", "198.20.0.0", "223.255.255.255")) {
            assertNotNull(ip, ArtworkPublicAddress.answers(listOf(ip)))
        }
    }

    @Test fun ipv6GlobalUnicastExcludesIanaSpecialAggregatesAndTransitionRanges() {
        for (ip in listOf("::", "::1", "::ffff:127.0.0.1", "::ffff:808:808", "64:ff9b::808:808",
            "100::1", "2001::1", "2001:1::1", "2001:1ff:ffff::1", "2001:db8::1",
            "2002:808:808::1", "2620:4f:8000::1", "3fff::1", "3fff:fff:ffff::1",
            "fc00::1", "fe80::1", "ff00::1", "4000::1")) {
            assertNull(ip, ArtworkPublicAddress.answers(listOf(ip)))
        }
        for (ip in listOf("2001:200::1", "2001:4860:4860::8888", "2606:4700::1111", "3ffe::1")) {
            assertNotNull(ip, ArtworkPublicAddress.answers(listOf(ip)))
        }
    }

    @Test fun numericParsingCannotPerformHostnameLookupOrInterpretAmbiguousNumericTargets() {
        for (ip in listOf("example.com", "127.1", "127.0.0.01", "0x7f000001", "2130706433",
            "1.2.3.256", "1.2.3.-1", " 8.8.8.8", "8.8.8.8 ", "fe80::1%eth0", "")) {
            assertNull(ip, ArtworkPublicAddress.parse(ip))
        }
    }
}
