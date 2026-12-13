package com.sriram.reelremote.network

import org.json.JSONObject

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

object LanAddressValidator {
    const val DEFAULT_PORT = 8765

    fun isValidPrivateLanHost(host: String, allowLoopback: Boolean = true): Boolean {
        val trimmed = host.trim()
        val parts = trimmed.split('.')
        if (parts.size != 4) return false

        val octets = parts.map { part ->
            if (part.isEmpty() || part.length > 3 || !part.all { it.isDigit() }) return false
            part.toIntOrNull()?.takeIf { it in 0..255 } ?: return false
        }

        val a = octets[0]
        val b = octets[1]

        // Reject unspecified (0.0.0.0) and APIPA link-local (169.254.x.x).
        if (a == 0 || (a == 169 && b == 254)) return false
        if (trimmed == "127.0.0.1") return allowLoopback
        if (a == 127) return false

        // RFC1918 private LAN ranges only: 10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16.
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168)
    }

    fun parseValidPort(portText: String): Int? {
        val port = portText.trim().toIntOrNull() ?: return null
        return port.takeIf { it in 1..65535 }
    }

    fun isValidPairingCode(code: String): Boolean {
        return code.length == 6 && code.all { it in '0'..'9' }
    }
}

sealed class ParsedMessage {
    data class PairAck(
        val sessionId: String,
        val authToken: String,
        val serverName: String
    ) : ParsedMessage()

    data class PairReject(val reason: String) : ParsedMessage()
    data class Command(val id: String, val action: String) : ParsedMessage()
    data class Ping(val tsMs: Long) : ParsedMessage()
    data class Pong(val tsMs: Long) : ParsedMessage()
    data class Disconnect(val reason: String) : ParsedMessage()
    data class Unknown(val type: String) : ParsedMessage()
}

object ProtocolCodec {
    const val VERSION = 1
    const val MAX_BYTES = 4096

    val validActions = setOf(
        "next_reel",
        "prev_reel",
        "pause_resume",
        "like",
        "comments",
        "speed_2x_start",
        "speed_2x_stop",
        "mute"
    )

    fun encodePairRequest(code: String, deviceName: String): String {
        val cleanName = deviceName.trim().take(40).ifEmpty { "Android" }
        return JSONObject()
            .put("type", "pair_request")
            .put("version", VERSION)
            .put("code", code)
            .put("device_name", cleanName)
            .toString()
    }

    fun encodePairResume(sessionId: String, authToken: String, deviceName: String): String {
        val cleanName = deviceName.trim().take(40).ifEmpty { "Android" }
        return JSONObject()
            .put("type", "pair_resume")
            .put("version", VERSION)
            .put("session_id", sessionId)
            .put("auth_token", authToken)
            .put("device_name", cleanName)
            .toString()
    }

    fun encodeCommandAck(
        cmdId: String,
        action: String,
        ok: Boolean,
        supported: Boolean = true,
        active: Boolean = false,
        reason: String = "",
        detail: String = ""
    ): String {
        return JSONObject()
            .put("type", "command_ack")
            .put("version", VERSION)
            .put("id", cmdId)
            .put("action", action)
            .put("ok", ok)
            .put("supported", supported)
            .put("active", active)
            .put("reason", reason)
            .put("detail", detail)
            .toString()
    }

    fun encodeClientStatus(accessibilityEnabled: Boolean, inInstagram: Boolean): String {
        return JSONObject()
            .put("type", "client_status")
            .put("version", VERSION)
            .put("accessibility_enabled", accessibilityEnabled)
            .put("in_instagram", inInstagram)
            .toString()
    }

    fun encodePing(tsMs: Long): String {
        return JSONObject()
            .put("type", "ping")
            .put("version", VERSION)
            .put("ts", tsMs)
            .toString()
    }

    fun encodePong(tsMs: Long): String {
        return JSONObject()
            .put("type", "pong")
            .put("version", VERSION)
            .put("ts", tsMs)
            .toString()
    }

    fun encodeDisconnect(reason: String = "user_disconnect"): String {
        return JSONObject()
            .put("type", "disconnect")
            .put("version", VERSION)
            .put("reason", reason)
            .toString()
    }

    fun parse(raw: String): ParsedMessage? {
        if (raw.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (json.optInt("version", -1) != VERSION) return null

        val type = json.optString("type", "")
        if (type.isEmpty()) return null

        return when (type) {
            "pair_ack" -> {
                if (!json.optBoolean("ok", false)) return null
                ParsedMessage.PairAck(
                    sessionId = json.optString("session_id", ""),
                    authToken = json.optString("auth_token", ""),
                    serverName = json.optString("server_name", "LAZY RAM SOLUTIONS")
                )
            }
            "pair_reject" -> ParsedMessage.PairReject(
                reason = json.optString("reason", "unknown")
            )
            "command" -> {
                val id = json.optString("id", "")
                val action = json.optString("action", "")
                if (id.isEmpty() || action !in validActions) return null
                ParsedMessage.Command(id = id, action = action)
            }
            "ping" -> ParsedMessage.Ping(tsMs = json.optLong("ts", 0L))
            "pong" -> ParsedMessage.Pong(tsMs = json.optLong("ts", 0L))
            "disconnect" -> ParsedMessage.Disconnect(
                reason = json.optString("reason", "server_disconnect")
            )
            else -> ParsedMessage.Unknown(type)
        }
    }
}
