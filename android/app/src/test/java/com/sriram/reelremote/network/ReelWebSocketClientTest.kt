package com.sriram.reelremote.network

import com.sriram.reelremote.accessibility.CommandOutcome
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ReelWebSocketClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start(InetAddress.getByName("127.0.0.1"), 0)
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    @Test
    fun `connects pairs executes command and sends command_ack`() {
        val ackLatch = CountDownLatch(1)
        val closeLatch = CountDownLatch(1)
        val receivedFrames = Collections.synchronizedList(mutableListOf<String>())

        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    receivedFrames.add(text)
                    val parsed = org.json.JSONObject(text)
                    when (parsed.optString("type")) {
                        "pair_request" -> {
                            webSocket.send(
                                """{"type":"pair_ack","version":1,"ok":true,"session_id":"s1","auth_token":"t1","server_name":"LAZY RAM SOLUTIONS"}"""
                            )
                            webSocket.send(
                                """{"type":"command","version":1,"id":"cmd9","action":"next_reel"}"""
                            )
                        }
                        "command_ack" -> ackLatch.countDown()
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                    closeLatch.countDown()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    closeLatch.countDown()
                }
            })
        )

        val client = ReelWebSocketClient(
            deviceNameProvider = { "TestPixel" },
            statusProvider = { true to true },
            commandExecutor = { action, cb ->
                cb(CommandOutcome(ok = true, detail = "Executed $action"))
            }
        )

        client.connect("127.0.0.1", server.port.toString(), "482910")
        assertTrue("Expected command_ack within timeout", ackLatch.await(5, TimeUnit.SECONDS))
        assertEquals(ConnectionState.CONNECTED, client.uiState.value.state)
        synchronized(receivedFrames) {
            assertTrue(receivedFrames.any { it.contains("\"type\":\"pair_request\"") })
            assertTrue(receivedFrames.any { it.contains("\"type\":\"client_status\"") })
            assertTrue(receivedFrames.any { it.contains("\"id\":\"cmd9\"") && it.contains("\"ok\":true") })
        }

        client.shutdown()
        closeLatch.await(2, TimeUnit.SECONDS)
    }

    @Test
    fun `rejects public IP before opening socket`() {
        val client = ReelWebSocketClient(deviceNameProvider = { "TestPixel" })
        client.connect("8.8.8.8", "8765", "482910")
        assertEquals(ConnectionState.DISCONNECTED, client.uiState.value.state)
        assertTrue(client.uiState.value.isError)
        client.shutdown()
    }
}
