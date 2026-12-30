package com.eventlowop.zerotier_magisk_app

import com.eventlowop.zerotier_magisk_app.data.ControllerParser
import com.eventlowop.zerotier_magisk_app.data.NetworkId
import com.eventlowop.zerotier_magisk_app.data.controllerPath
import com.eventlowop.zerotier_magisk_app.data.formatActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ControllerModelsTest {
    @Test fun `network ids normalize only complete hexadecimal values`() {
        assertEquals("8056c2e21c000001", NetworkId.normalize("8056C2E21C000001"))
        assertNull(NetworkId.normalize("8056c2e2"))
        assertNull(NetworkId.normalize("8056c2e21c000001\n"))
        assertNull(NetworkId.normalize("../../etc/passwd"))
    }

    @Test fun `network endpoint cannot be escaped with a path suffix`() {
        assertEquals("/network/8056c2e21c000001", controllerPath("8056C2E21C000001"))
        assertTrue(runCatching { controllerPath("abc/../status") }.isFailure)
    }

    @Test fun `missing settings and fields do not crash status parsing`() {
        val status = ControllerParser.status(mapOf("address" to "deadbeef01", "online" to true, "version" to "1.16.2"))
        assertEquals("deadbeef01", status.address)
        assertEquals(0, status.primaryPort)
        assertTrue(status.listeningOn.isEmpty())
        assertTrue(status.online)
        assertFalse(ControllerParser.status(mapOf("online" to "yes")).online)
    }

    @Test fun `network status distinguishes authorization and configuration states`() {
        val n = ControllerParser.network(mapOf("id" to "8056C2E21C000001", "status" to "ACCESS_DENIED", "type" to "PRIVATE", "assignedAddresses" to listOf("10.0.0.2/24")))
        assertEquals("8056c2e21c000001", n?.id)
        assertFalse(n!!.authorized)
        assertTrue(n.online)
        assertTrue(n.isPrivate)
        assertEquals("10.0.0.2/24", n.assignedAddresses.single())
        assertFalse(ControllerParser.network(mapOf("id" to "bad", "status" to "OK"))?.online == true)
    }

    @Test fun `peer selection uses only live paths and safe defaults`() {
        val peers = ControllerParser.peers(listOf(
            mapOf("address" to "bbbbbbbbbb", "role" to "LEAF", "latency" to 50, "tunneled" to false,
                "paths" to listOf(mapOf("address" to "192.0.2.2/9993", "active" to false, "expired" to false, "preferred" to true))),
            mapOf("address" to "aaaaaaaaaa", "role" to "PLANET", "latency" to -1, "tunneled" to true,
                "paths" to listOf(mapOf("address" to "198.51.100.1/9993", "active" to true, "expired" to false, "preferred" to true))),
            mapOf("address" to "malformed"),
            "not a map",
        ))
        assertEquals(2, peers.size)
        assertTrue(peers.first().isPlanet)
        assertEquals("198.51.100.1/9993", peers.first().preferredPath)
        assertNull(peers.first().latency)
        assertNull(peers.last().preferredPath)
        assertEquals(50, peers.last().latency)
        assertEquals(0, ControllerParser.peers("not a list").size)
    }

    @Test fun `activity handles old messages future clock skew and missing values`() {
        val now = Instant.ofEpochSecond(1_000_000)
        assertNull(formatActivity(null, now))
        assertEquals("0s ago", formatActivity(now.toEpochMilli() + 100_000, now))
        assertEquals("1m ago", formatActivity(now.toEpochMilli() - 60_000, now))
        assertEquals("2h ago", formatActivity(now.toEpochMilli() - 2 * 3_600_000, now))
    }
}
