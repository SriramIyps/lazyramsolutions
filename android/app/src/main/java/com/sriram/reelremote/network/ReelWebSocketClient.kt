package com.sriram.reelremote.network

import android.os.Build
import com.sriram.reelremote.accessibility.CommandOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

data class ConnectionUiState(
    val state: ConnectionState = ConnectionState.DISCONNECTED,
    val host: String = "",
    val port: Int = LanAddressValidator.DEFAULT_PORT,
    val serverName: String? = null,
    val statusMessage: String = "Enter desktop Wi-Fi IP, port, and 6-digit code to pair.",
    val isError: Boolean = false,
    val reconnectAttempt: Int = 0,
    val lastRttMs: Long? = null,
    val lastCommandFeedback: String = "No commands executed yet"
)

typealias CommandExecutor = (action: String, onOutcome: (CommandOutcome) -> Unit) -> Unit

class ReelWebSocketClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build(),
    private val deviceNameProvider: () -> String = {
        Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"
    },
    private val statusProvider: () -> Pair<Boolean, Boolean> = { false to false },
    private val commandExecutor: CommandExecutor = { action, cb ->
        cb(
            CommandOutcome(
                ok = false,
                supported = false,
                reason = "accessibility_disabled",
                detail = "No executor bound for $action"
            )
        )
    }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(ConnectionUiState())
    val uiState: StateFlow<ConnectionUiState> = _uiState.asStateFlow()

    @Volatile
    private var activeSocket: WebSocket? = null
    private var generation: Long = 0L
    private var manualDisconnect: Boolean = true
    private var lastAttemptHost: String = ""
    private var lastAttemptPort: Int = LanAddressValidator.DEFAULT_PORT
    private var lastAttemptCode: String = ""
    private var sessionId: String = ""
    private var authToken: String = ""
    private var lastRxMs: Long = 0L

    private var authTimeoutJob: Job? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    fun connect(hostInput: String, portInput: String, pairingCode: String) {
        val cleanHost = hostInput.trim()
        if (!LanAddressValidator.isValidPrivateLanHost(cleanHost, allowLoopback = true)) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.DISCONNECTED,
                    statusMessage = "Enter a private Wi-Fi IPv4 address (e.g. 192.168.x.x or 10.x.x.x).",
                    isError = true
                )
            }
            return
        }

        val port = LanAddressValidator.parseValidPort(portInput)
        if (port == null) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.DISCONNECTED,
                    statusMessage = "Enter a valid port between 1 and 65535.",
                    isError = true
                )
            }
            return
        }

        val cleanCode = pairingCode.trim()
        if (!LanAddressValidator.isValidPairingCode(cleanCode)) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.DISCONNECTED,
                    statusMessage = "Enter the 6-digit pairing code shown on the Windows bar.",
                    isError = true
                )
            }
            return
        }

        manualDisconnect = false
        lastAttemptHost = cleanHost
        lastAttemptPort = port
        lastAttemptCode = cleanCode
        sessionId = ""
        authToken = ""
        openSocket(cleanHost, port, cleanCode, attempt = 0)
    }

    fun sendClientStatus(accessibilityEnabled: Boolean, inInstagram: Boolean) {
        val sock = activeSocket ?: return
        if (_uiState.value.state == ConnectionState.CONNECTED) {
            sock.send(ProtocolCodec.encodeClientStatus(accessibilityEnabled, inInstagram))
        }
    }

    fun disconnect() {
        manualDisconnect = true
        generation += 1L
        cancelBackgroundTimers()
        sessionId = ""
        authToken = ""

        val sock = activeSocket
        activeSocket = null
        if (sock != null) {
            runCatching { sock.send(ProtocolCodec.encodeDisconnect("user_disconnect")) }
            runCatching { sock.close(1000, "User disconnected") }
        }

        _uiState.update {
            it.copy(
                state = ConnectionState.DISCONNECTED,
                serverName = null,
                statusMessage = "Disconnected from desktop.",
                isError = false,
                reconnectAttempt = 0,
                lastRttMs = null
            )
        }
    }

    fun shutdown() {
        disconnect()
        scope.cancel()
        httpClient.dispatcher.executorService.shutdown()
    }

    private fun openSocket(host: String, port: Int, code: String, attempt: Int) {
        generation += 1L
        val myGen = generation
        cancelBackgroundTimers()

        activeSocket?.let { old ->
            runCatching { old.cancel() }
            activeSocket = null
        }

        val statusText = if (attempt == 0) {
            "Connecting to $host:$port..."
        } else {
            "Connection lost — reconnecting ($attempt/$MAX_RECONNECT_ATTEMPTS)..."
        }

        _uiState.update {
            it.copy(
                state = ConnectionState.CONNECTING,
                host = host,
                port = port,
                serverName = null,
                statusMessage = statusText,
                isError = false,
                reconnectAttempt = attempt,
                lastRttMs = null
            )
        }

        val request = Request.Builder()
            .url("ws://$host:$port")
            .build()

        val deviceName = deviceNameProvider()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (myGen != generation) {
                    webSocket.close(1000, "Stale session")
                    return
                }
                lastRxMs = System.currentTimeMillis()
                val authPayload = if (attempt > 0 && sessionId.isNotEmpty() && authToken.isNotEmpty()) {
                    ProtocolCodec.encodePairResume(sessionId, authToken, deviceName)
                } else {
                    ProtocolCodec.encodePairRequest(code, deviceName)
                }
                webSocket.send(authPayload)
                startAuthTimeout(myGen, webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (myGen != generation) return
                lastRxMs = System.currentTimeMillis()

                when (val parsed = ProtocolCodec.parse(text)) {
                    is ParsedMessage.PairAck -> {
                        authTimeoutJob?.cancel()
                        if (parsed.sessionId.isNotEmpty()) sessionId = parsed.sessionId
                        if (parsed.authToken.isNotEmpty()) authToken = parsed.authToken
                        startHeartbeat(myGen, webSocket)
                        val (accEnabled, inIg) = statusProvider()
                        webSocket.send(ProtocolCodec.encodeClientStatus(accEnabled, inIg))
                        _uiState.update {
                            it.copy(
                                state = ConnectionState.CONNECTED,
                                serverName = parsed.serverName,
                                statusMessage = "Connected to ${parsed.serverName} ($host:$port)",
                                isError = false,
                                reconnectAttempt = 0
                            )
                        }
                    }
                    is ParsedMessage.PairReject -> {
                        manualDisconnect = true
                        authTimeoutJob?.cancel()
                        sessionId = ""
                        authToken = ""
                        activeSocket = null
                        webSocket.close(1000, "Rejected")
                        _uiState.update {
                            it.copy(
                                state = ConnectionState.DISCONNECTED,
                                serverName = null,
                                statusMessage = rejectMessageFor(parsed.reason),
                                isError = true,
                                reconnectAttempt = 0,
                                lastRttMs = null
                            )
                        }
                    }
                    is ParsedMessage.Command -> {
                        commandExecutor(parsed.action) { outcome ->
                            if (myGen == generation) {
                                webSocket.send(
                                    ProtocolCodec.encodeCommandAck(
                                        cmdId = parsed.id,
                                        action = parsed.action,
                                        ok = outcome.ok,
                                        supported = outcome.supported,
                                        active = outcome.active,
                                        reason = outcome.reason,
                                        detail = outcome.detail
                                    )
                                )
                                _uiState.update {
                                    it.copy(
                                        lastCommandFeedback = "${parsed.action}: ${outcome.detail.ifEmpty { outcome.reason }}"
                                    )
                                }
                            }
                        }
                    }
                    is ParsedMessage.Ping -> {
                        webSocket.send(ProtocolCodec.encodePong(parsed.tsMs))
                    }
                    is ParsedMessage.Pong -> {
                        val rtt = (System.currentTimeMillis() - parsed.tsMs).coerceAtLeast(0L)
                        _uiState.update { it.copy(lastRttMs = rtt) }
                    }
                    is ParsedMessage.Disconnect -> {
                        manualDisconnect = true
                        cancelBackgroundTimers()
                        sessionId = ""
                        authToken = ""
                        activeSocket = null
                        webSocket.close(1000, "Server closed")
                        _uiState.update {
                            it.copy(
                                state = ConnectionState.DISCONNECTED,
                                serverName = null,
                                statusMessage = if (parsed.reason == "server_shutdown") {
                                    "Desktop app closed."
                                } else {
                                    "Disconnected by desktop."
                                },
                                isError = false,
                                reconnectAttempt = 0,
                                lastRttMs = null
                            )
                        }
                    }
                    is ParsedMessage.Unknown, null -> Unit
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (myGen != generation) return
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (myGen != generation) return
                handleTransportDrop("Connection closed")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (myGen != generation) return
                handleTransportDrop(t.message ?: "Unable to reach desktop")
            }
        }

        activeSocket = httpClient.newWebSocket(request, listener)
    }

    private fun startAuthTimeout(targetGen: Long, socket: WebSocket) {
        authTimeoutJob?.cancel()
        authTimeoutJob = scope.launch {
            delay(AUTH_TIMEOUT_MS)
            if (targetGen == generation && _uiState.value.state != ConnectionState.CONNECTED) {
                socket.cancel()
                handleTransportDrop("Pairing timed out")
            }
        }
    }

    private fun startHeartbeat(targetGen: Long, socket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (targetGen == generation) {
                delay(PING_INTERVAL_MS)
                if (targetGen != generation) break
                val elapsed = System.currentTimeMillis() - lastRxMs
                if (elapsed > PONG_TIMEOUT_MS) {
                    socket.cancel()
                    handleTransportDrop("Heartbeat timed out")
                    break
                }
                socket.send(ProtocolCodec.encodePing(System.currentTimeMillis()))
            }
        }
    }

    private fun handleTransportDrop(detail: String) {
        cancelBackgroundTimers()
        activeSocket = null

        if (manualDisconnect) {
            _uiState.update {
                it.copy(
                    state = ConnectionState.DISCONNECTED,
                    serverName = null,
                    reconnectAttempt = 0,
                    lastRttMs = null
                )
            }
            return
        }

        val currentAttempt = _uiState.value.reconnectAttempt
        if (currentAttempt < MAX_RECONNECT_ATTEMPTS && lastAttemptHost.isNotEmpty()) {
            val nextAttempt = currentAttempt + 1
            val backoffMs = 2000L shl (nextAttempt - 1)
            _uiState.update {
                it.copy(
                    state = ConnectionState.CONNECTING,
                    serverName = null,
                    statusMessage = "Connection lost — reconnecting ($nextAttempt/$MAX_RECONNECT_ATTEMPTS)...",
                    isError = false,
                    reconnectAttempt = nextAttempt,
                    lastRttMs = null
                )
            }
            val genAtSchedule = generation
            reconnectJob = scope.launch {
                delay(backoffMs)
                if (!manualDisconnect && genAtSchedule == generation) {
                    openSocket(lastAttemptHost, lastAttemptPort, lastAttemptCode, nextAttempt)
                }
            }
        } else {
            manualDisconnect = true
            _uiState.update {
                it.copy(
                    state = ConnectionState.DISCONNECTED,
                    serverName = null,
                    statusMessage = "Disconnected ($detail). Tap Connect to retry.",
                    isError = true,
                    reconnectAttempt = 0,
                    lastRttMs = null
                )
            }
        }
    }

    private fun cancelBackgroundTimers() {
        authTimeoutJob?.cancel()
        authTimeoutJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        reconnectJob?.cancel()
        reconnectJob = null
    }

    private fun rejectMessageFor(reason: String): String = when (reason) {
        "invalid_code" -> "Invalid 6-digit pairing code. Check the Windows floating bar."
        "invalid_token" -> "Session expired. Re-pair with the 6-digit desktop code."
        "locked_out" -> "Pairing locked for 30s after failed attempts; code rotated on desktop."
        "already_paired" -> "Desktop is already connected to another phone."
        "rate_limited" -> "Rate limit exceeded; reconnect carefully."
        else -> "Pairing rejected by desktop ($reason)."
    }

    private companion object {
        const val AUTH_TIMEOUT_MS = 8_000L
        const val PING_INTERVAL_MS = 5_000L
        const val PONG_TIMEOUT_MS = 12_000L
        const val MAX_RECONNECT_ATTEMPTS = 3
    }
}
