package com.sriram.reelremote.network

import com.sriram.reelremote.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolAndValidatorTest {

    @Test
    fun `accepts RFC1918 private LAN IPv4 addresses and optional loopback`() {
        assertTrue(LanAddressValidator.isValidPrivateLanHost("192.168.1.24"))
        assertTrue(LanAddressValidator.isValidPrivateLanHost("10.11.121.90"))
        assertTrue(LanAddressValidator.isValidPrivateLanHost("172.16.0.15"))
        assertTrue(LanAddressValidator.isValidPrivateLanHost("172.31.255.254"))
        assertTrue(LanAddressValidator.isValidPrivateLanHost("127.0.0.1", allowLoopback = true))
        assertFalse(LanAddressValidator.isValidPrivateLanHost("127.0.0.1", allowLoopback = false))
    }

    @Test
    fun `rejects public IPs APIPA link-local and hostnames`() {
        assertFalse(LanAddressValidator.isValidPrivateLanHost("8.8.8.8"))
        assertFalse(LanAddressValidator.isValidPrivateLanHost("172.32.0.1"))
        assertFalse(LanAddressValidator.isValidPrivateLanHost("169.254.30.216"))
        assertFalse(LanAddressValidator.isValidPrivateLanHost("0.0.0.0"))
        assertFalse(LanAddressValidator.isValidPrivateLanHost("example.com"))
        assertFalse(LanAddressValidator.isValidPrivateLanHost("192.168.1.999"))
    }

    @Test
    fun `validates port and 6-digit pairing code`() {
        assertEquals(8765, LanAddressValidator.parseValidPort("8765"))
        assertNull(LanAddressValidator.parseValidPort("0"))
        assertNull(LanAddressValidator.parseValidPort("70000"))
        assertNull(LanAddressValidator.parseValidPort("abc"))

        assertTrue(LanAddressValidator.isValidPairingCode("003667"))
        assertFalse(LanAddressValidator.isValidPairingCode("12345"))
        assertFalse(LanAddressValidator.isValidPairingCode("12ab56"))
    }

    @Test
    fun `encodes and parses pairing commands and status messages`() {
        val req = ProtocolCodec.encodePairRequest("482910", "Pixel 8")
        assertTrue(req.contains("\"type\":\"pair_request\""))
        assertTrue(req.contains("\"code\":\"482910\""))

        val resume = ProtocolCodec.encodePairResume("sess1", "tok1", "Pixel 8")
        assertTrue(resume.contains("\"type\":\"pair_resume\""))
        assertTrue(resume.contains("\"auth_token\":\"tok1\""))

        val ack = ProtocolCodec.parse(
            """{"type":"pair_ack","version":1,"ok":true,"session_id":"abc","auth_token":"tok","server_name":"LAZY RAM SOLUTIONS"}"""
        ) as? ParsedMessage.PairAck
        assertNotNull(ack)
        assertEquals("LAZY RAM SOLUTIONS", ack!!.serverName)
        assertEquals("tok", ack.authToken)

        val cmd = ProtocolCodec.parse(
            """{"type":"command","version":1,"id":"c1","action":"next_reel"}"""
        ) as? ParsedMessage.Command
        assertNotNull(cmd)
        assertEquals("c1", cmd!!.id)
        assertEquals("next_reel", cmd.action)

        val commentsCmd = ProtocolCodec.parse(
            """{"type":"command","version":1,"id":"c3","action":"comments"}"""
        ) as? ParsedMessage.Command
        assertNotNull(commentsCmd)
        assertEquals("comments", commentsCmd!!.action)

        assertNull(
            ProtocolCodec.parse(
                """{"type":"command","version":1,"id":"c2","action":"unknown_action"}"""
            )
        )

        val cmdAck = ProtocolCodec.encodeCommandAck(
            cmdId = "c1",
            action = "like",
            ok = false,
            reason = "not_in_instagram",
            detail = "Open Instagram"
        )
        assertTrue(cmdAck.contains("\"type\":\"command_ack\""))
        assertTrue(cmdAck.contains("\"reason\":\"not_in_instagram\""))

        val status = ProtocolCodec.encodeClientStatus(accessibilityEnabled = true, inInstagram = false)
        assertTrue(status.contains("\"type\":\"client_status\""))

        val pong = ProtocolCodec.parse(ProtocolCodec.encodePong(123456L)) as? ParsedMessage.Pong
        assertNotNull(pong)
        assertEquals(123456L, pong!!.tsMs)

        assertNull(ProtocolCodec.parse("""{"type":"ping","version":99}"""))
        assertNull(ProtocolCodec.parse("invalid-json"))
    }

    @Test
    fun `user preferences expose safe defaults`() {
        val prefs = UserPreferences()
        assertTrue(prefs.keepAwake)
        assertTrue(prefs.hapticFeedback)
        assertFalse(prefs.reducedMotion)
        assertEquals("", prefs.lastHost)
        assertEquals("8765", prefs.lastPort)
    }
}
