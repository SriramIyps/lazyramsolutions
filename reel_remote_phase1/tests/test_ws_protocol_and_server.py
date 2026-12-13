"""Automated protocol and WebSocket server tests for LAZY RAM SOLUTIONS Reel Remote."""

from __future__ import annotations

import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(__file__)))

from PySide6.QtCore import QCoreApplication, QEventLoop, QTimer, QUrl
from PySide6.QtWebSockets import QWebSocket

from protocol import (
    PROTOCOL_VERSION,
    ConnectionState,
    ProtocolError,
    generate_pairing_code,
    is_private_lan_ipv4,
    is_valid_pairing_code_format,
    make_client_status,
    make_command,
    make_command_ack,
    make_disconnect,
    make_pair_ack,
    make_pair_reject,
    make_pair_request,
    make_pair_resume,
    make_ping,
    make_pong,
    parse_message,
    verify_pairing_code,
)
from ws_server import ReelWebSocketServer

_APP = QCoreApplication.instance() or QCoreApplication([])


def _pump_until(predicate, timeout_ms: int = 2500):
    """Run the Qt event loop until predicate() returns True or timeout expires."""
    loop = QEventLoop()
    timer = QTimer()
    timer.setInterval(15)

    def check():
        if predicate():
            timer.stop()
            loop.quit()

    timer.timeout.connect(check)
    timer.start()
    QTimer.singleShot(timeout_ms, loop.quit)
    if not predicate():
        loop.exec()
    timer.stop()
    return predicate()


class ProtocolUnitTests(unittest.TestCase):
    def test_pairing_code_generation_and_verification(self):
        code = generate_pairing_code()
        self.assertTrue(is_valid_pairing_code_format(code))
        self.assertTrue(verify_pairing_code(code, code))
        self.assertFalse(verify_pairing_code(code, "000000" if code != "000000" else "999999"))
        self.assertFalse(verify_pairing_code(code, "12ab56"))
        self.assertFalse(verify_pairing_code(code, "12345"))

    def test_lan_ipv4_validation_blocks_public_and_apipa(self):
        self.assertTrue(is_private_lan_ipv4("192.168.1.42"))
        self.assertTrue(is_private_lan_ipv4("10.11.121.90"))
        self.assertTrue(is_private_lan_ipv4("172.16.5.10"))
        self.assertFalse(is_private_lan_ipv4("169.254.30.216"))
        self.assertFalse(is_private_lan_ipv4("8.8.8.8"))
        self.assertFalse(is_private_lan_ipv4("0.0.0.0"))
        self.assertFalse(is_private_lan_ipv4("127.0.0.1", allow_loopback=False))
        self.assertTrue(is_private_lan_ipv4("127.0.0.1", allow_loopback=True))
        self.assertFalse(is_private_lan_ipv4("example.com"))

    def test_message_roundtrip_and_validation(self):
        for raw, expected_type in (
            (make_pair_request("482910", "Pixel 8"), "pair_request"),
            (make_pair_resume("s1", "t1", "Pixel 8"), "pair_resume"),
            (make_pair_ack("sess123", "tok123"), "pair_ack"),
            (make_pair_reject("invalid_code"), "pair_reject"),
            (make_command("next_reel", "cmd1"), "command"),
            (make_command_ack("cmd1", "next_reel", True, detail="ok"), "command_ack"),
            (make_client_status(True, True), "client_status"),
            (make_ping(12345), "ping"),
            (make_pong(12345), "pong"),
            (make_disconnect("user_disconnect"), "disconnect"),
        ):
            msg = parse_message(raw)
            self.assertEqual(msg.msg_type, expected_type)
            self.assertEqual(msg.version, PROTOCOL_VERSION)

        with self.assertRaises(ProtocolError):
            parse_message("not-json")
        with self.assertRaises(ProtocolError):
            parse_message('{"type":"ping","version":99}')
        with self.assertRaises(ProtocolError):
            parse_message('{"type":"command","version":1,"id":"x","action":"bad_action"}')
        with self.assertRaises(ProtocolError):
            parse_message("x" * 5000)


class WebSocketServerIntegrationTests(unittest.TestCase):
    def setUp(self):
        self.server = ReelWebSocketServer(
            auth_timeout_ms=1500,
            ping_interval_ms=300,
            pong_timeout_ms=900,
            max_failed_attempts=3,
            lockout_seconds=5.0,
            rate_limit_per_sec=12,
        )
        started = self.server.start(host="127.0.0.1", port=18765)
        self.assertTrue(started)

    def tearDown(self):
        self.server.stop()
        _pump_until(lambda: True, timeout_ms=50)

    def _connect_client(self) -> tuple[QWebSocket, list[str]]:
        client = QWebSocket()
        received: list[str] = []
        connected = [False]

        client.connected.connect(lambda: connected.__setitem__(0, True))
        client.textMessageReceived.connect(received.append)
        client.open(QUrl(f"ws://127.0.0.1:{self.server.port}"))
        self.assertTrue(_pump_until(lambda: connected[0]))
        return client, received

    def test_refuses_public_bind_address_and_supports_stop_restart(self):
        other = ReelWebSocketServer()
        self.assertFalse(other.start(host="0.0.0.0", port=18888))
        self.assertFalse(other.start(host="8.8.8.8", port=18888))
        self.assertTrue(other.start(host="127.0.0.1", port=18889))
        self.assertTrue(other.is_running)
        other.stop()
        self.assertFalse(other.is_running)
        self.assertTrue(other.start(host="127.0.0.1", port=18889))
        other.stop()

    def test_valid_pairing_command_delivery_and_clean_disconnect(self):
        client, received = self._connect_client()
        self.assertEqual(self.server.state, ConnectionState.CONNECTING)

        client.sendTextMessage(make_pair_request(self.server.pairing_code, "Pixel 8"))
        self.assertTrue(_pump_until(lambda: len(received) >= 1))

        ack = parse_message(received[0])
        self.assertEqual(ack.msg_type, "pair_ack")
        self.assertTrue(ack.payload["ok"])
        self.assertTrue(len(ack.payload["auth_token"]) > 10)
        self.assertEqual(self.server.state, ConnectionState.CONNECTED)

        acks = []
        statuses = []
        self.server.command_ack_received.connect(acks.append)
        self.server.client_status_received.connect(lambda a, b: statuses.append((a, b)))

        client.sendTextMessage(make_client_status(True, True))
        self.assertTrue(_pump_until(lambda: len(statuses) == 1))
        self.assertEqual(statuses[0], (True, True))

        cmd_id = self.server.send_command("next_reel")
        self.assertIsNotNone(cmd_id)
        self.assertTrue(_pump_until(lambda: any("next_reel" in m for m in received)))

        client.sendTextMessage(make_command_ack(cmd_id, "next_reel", True, detail="Next reel"))
        self.assertTrue(_pump_until(lambda: len(acks) == 1))
        self.assertTrue(acks[0]["ok"])

        client.sendTextMessage(make_ping(999))
        self.assertTrue(_pump_until(lambda: any("pong" in m for m in received)))

        client.sendTextMessage(make_disconnect("user_disconnect"))
        self.assertTrue(_pump_until(lambda: self.server.state == ConnectionState.DISCONNECTED))
        client.close()

    def test_wrong_code_rejected_and_lockout_rotates_code(self):
        initial_code = self.server.pairing_code
        wrong_code = "000000" if initial_code != "000000" else "999999"

        reasons = []
        for _ in range(3):
            client, received = self._connect_client()
            client.sendTextMessage(make_pair_request(wrong_code, "TestPhone"))
            self.assertTrue(_pump_until(lambda: len(received) >= 1))
            msg = parse_message(received[0])
            self.assertEqual(msg.msg_type, "pair_reject")
            reasons.append(msg.payload["reason"])
            self.assertTrue(_pump_until(lambda: self.server.state == ConnectionState.DISCONNECTED))
            client.close()

        self.assertEqual(reasons, ["invalid_code", "invalid_code", "locked_out"])
        self.assertNotEqual(self.server.pairing_code, initial_code)

    def test_token_resume_after_unexpected_drop_and_invalid_token_rejected(self):
        client1, rx1 = self._connect_client()
        client1.sendTextMessage(make_pair_request(self.server.pairing_code, "Pixel 8"))
        self.assertTrue(_pump_until(lambda: self.server.state == ConnectionState.CONNECTED))
        ack_payload = parse_message(rx1[0]).payload
        sid = ack_payload["session_id"]
        tok = ack_payload["auth_token"]

        client1.abort()
        self.assertTrue(_pump_until(lambda: self.server.state == ConnectionState.DISCONNECTED))

        # Invalid token must be rejected.
        bad_client, bad_rx = self._connect_client()
        bad_client.sendTextMessage(make_pair_resume(sid, "wrong-token", "Pixel 8"))
        self.assertTrue(_pump_until(lambda: len(bad_rx) >= 1))
        self.assertEqual(parse_message(bad_rx[0]).payload["reason"], "invalid_token")
        self.assertTrue(_pump_until(lambda: self.server.state == ConnectionState.DISCONNECTED))
        bad_client.close()

        # Valid token resumes cleanly without needing the 6-digit code again.
        client2, rx2 = self._connect_client()
        client2.sendTextMessage(make_pair_resume(sid, tok, "Pixel 8"))
        self.assertTrue(_pump_until(lambda: self.server.state == ConnectionState.CONNECTED))
        self.assertEqual(parse_message(rx2[0]).msg_type, "pair_ack")
        client2.close()

    def test_rate_limiting_disconnects_flood_client(self):
        client, rx = self._connect_client()
        client.sendTextMessage(make_pair_request(self.server.pairing_code, "Pixel 8"))
        self.assertTrue(_pump_until(lambda: self.server.state == ConnectionState.CONNECTED))

        for i in range(25):
            client.sendTextMessage(make_ping(i))
        self.assertTrue(_pump_until(lambda: self.server.state == ConnectionState.DISCONNECTED))
        client.close()


if __name__ == "__main__":
    unittest.main()
