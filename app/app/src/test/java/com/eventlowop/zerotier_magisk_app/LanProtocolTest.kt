package com.eventlowop.zerotier_magisk_app

import com.eventlowop.zerotier_magisk_app.data.LanProtocol
import com.eventlowop.zerotier_magisk_app.data.LanResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanProtocolTest {
    // The scanner emits an iface/target candidate line before the saved
    // configuration fields; real module output puts saved fields first.
    private val raw = "version=1\nstate=waiting\nenabled=1\nrequest=lan-9-on\n" +
        "target=zt1a2b3c4d\nhotspot=swlan0\ncidr=\nreason=target_unavailable\n" +
        "iface=swlan0|192.168.43.1/24\niface=wlan0|10.0.0.2/24\ntarget=zt1a2b3c4d\n"

    private fun parse(s: String) = (LanProtocol.parse(s) as? LanResult.Available)?.status

    @Test fun `missing status file is unsupported rather than off`() {
        assertTrue(LanProtocol.parse(null) is LanResult.Unsupported)
        assertTrue(LanProtocol.parse("version=99\nstate=disabled\n") is LanResult.Unsupported)
        assertTrue(LanProtocol.parse("") is LanResult.Unsupported)
    }

    @Test fun `waiting status is not mistaken for an active firewall`() {
        val status = parse(raw)!!
        assertTrue(status.waiting)
        assertFalse(status.effective)
        assertTrue(status.requested)
        assertEquals("lan-9-on", status.request)
        assertEquals("target_unavailable", status.reason)
        assertEquals("zt1a2b3c4d", status.targetCandidates.single())
        assertEquals("zt1a2b3c4d", status.target)
        assertEquals("swlan0", status.candidates.first().interfaceName)
        assertEquals(2, status.candidates.size)
    }

    @Test fun `invalid records never become actionable candidates`() {
        val status = parse(raw.replace("iface=swlan0|192.168.43.1/24", "iface=zt3f7e2a1b|192.168.43.1/24")
            .replace("hotspot=swlan0", "hotspot=bad;name")
            .replace("target=zt1a2b3c4d", "target=zt1a2b3c4d;reboot"))!!
        // A malformed stored name is never actionable; the scanner still
        // finds the other available hotspot candidate.
        assertTrue(status.candidates.none { it.interfaceName == "bad;name" })
        assertEquals("wlan0", status.candidates.single().interfaceName)
        assertTrue(status.targetCandidates.isEmpty())
        assertFalse(status.effective)
        assertTrue(parse(raw.replace("state=waiting", "state=unsupported")) == null)
        assertEquals("", parse(raw.replace("reason=target_unavailable", "reason=something"))!!.reason)
    }

    @Test fun `dot in hotspot interface is valid but path characters are not`() {
        val candidate = raw.replace("swlan0|", "swlan.0|").replace("hotspot=swlan0", "hotspot=swlan.0")
        assertEquals("swlan.0", parse(candidate)!!.candidates.first().interfaceName)
        assertEquals(2, parse(candidate)!!.candidates.size)
        assertTrue(parse(candidate.replace("swlan.0|", "../wlan|"))!!.candidates.none { it.interfaceName == "../wlan" })
    }

    @Test fun `selected interfaces remain selectable while temporarily absent`() {
        val status = parse(raw.replace("iface=swlan0|192.168.43.1/24\n", ""))!!
        assertTrue(status.waiting)
        assertEquals("zt1a2b3c4d", status.targetCandidates.single())
        // The remembered selection stays selectable while absent; the other
        // available hotspot remains a separate alternative.
        assertEquals(listOf("wlan0", "swlan0"), status.candidates.map { it.interfaceName })
        assertEquals("", status.candidates.last().address)
        assertEquals("zt1a2b3c4d", status.target)
        assertTrue(parse(raw.replace("hotspot=swlan0", "hotspot=bad;name").replace("iface=swlan0|192.168.43.1/24\n", ""))!!.candidates.none { it.interfaceName == "bad;name" })
    }
}
