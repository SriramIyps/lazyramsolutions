"""Automated tests for the Windows ReelRemote floating UI, shortcuts, and controls."""

from __future__ import annotations

import os
import sys
import time
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(__file__)))

from PySide6.QtCore import QEventLoop, QTimer, QUrl
from PySide6.QtWebSockets import QWebSocket
from PySide6.QtWidgets import QApplication

import main
from desktop_settings import DesktopPreferences, DesktopSettingsStore
from protocol import ConnectionState, make_command_ack, make_pair_request, parse_message

_APP = QApplication.instance() or QApplication([])


def _pump_until(predicate, timeout_ms: int = 2500):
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


class DesktopUiAndControlsTests(unittest.TestCase):
    def setUp(self):
        self.window = main.ReelRemote(bind_host="127.0.0.1", port=18900, enable_tray=False)
        self.window.show()
        _APP.processEvents()

    def tearDown(self):
        self.window.quit_app()
        _APP.processEvents()

    def test_disconnected_buttons_never_fake_success(self):
        self.assertEqual(self.window.width(), 260)
        self.window.prev_btn.click()
        _APP.processEvents()
        self.assertIn("pair phone", self.window.toast.text())
        self.assertEqual(self.window.server.state, ConnectionState.DISCONNECTED)

    def test_paired_buttons_dispatch_all_reel_commands_and_handle_acks(self):
        client = QWebSocket()
        rx = []
        connected = [False]
        client.connected.connect(lambda: connected.__setitem__(0, True))
        client.textMessageReceived.connect(rx.append)
        client.open(QUrl(f"ws://127.0.0.1:{self.window.server.port}"))
        self.assertTrue(_pump_until(lambda: connected[0]))

        client.sendTextMessage(make_pair_request(self.window.server.pairing_code, "Pixel 8"))
        self.assertTrue(_pump_until(lambda: self.window.server.state == ConnectionState.CONNECTED))

        expected_actions = [
            (self.window.prev_btn, "prev_reel"),
            (self.window.pause_btn, "pause_resume"),
            (self.window.next_btn, "next_reel"),
            (self.window.like_btn, "like"),
            (self.window.comments_btn, "comments"),
            (self.window.mute_btn, "mute"),
        ]

        for btn, expected_action in expected_actions:
            self.window._last_cmd_sent_ms = 0.0
            before_count = len(rx)
            btn.click()
            self.assertTrue(_pump_until(lambda: len(rx) > before_count))
            cmd = parse_message(rx[-1])
            self.assertEqual(cmd.msg_type, "command")
            self.assertEqual(cmd.payload["action"], expected_action)

            client.sendTextMessage(
                make_command_ack(cmd.payload["id"], expected_action, True, detail=f"{expected_action} ok")
            )
            self.assertTrue(_pump_until(lambda: expected_action in self.window.toast.text()))

        # Test 2x speed toggle start -> stop -> failure reset
        before_count = len(rx)
        self.window.speed_btn.click()
        self.assertTrue(_pump_until(lambda: len(rx) > before_count))
        start_cmd = parse_message(rx[-1])
        self.assertEqual(start_cmd.payload["action"], "speed_2x_start")
        client.sendTextMessage(
            make_command_ack(start_cmd.payload["id"], "speed_2x_start", True, active=True, detail="2× active")
        )
        self.assertTrue(_pump_until(lambda: self.window._speed_2x_active))

        before_count = len(rx)
        self.window.speed_btn.click()
        self.assertTrue(_pump_until(lambda: len(rx) > before_count))
        stop_cmd = parse_message(rx[-1])
        self.assertEqual(stop_cmd.payload["action"], "speed_2x_stop")

        # Simulate command failure (e.g. Instagram not open)
        self.window._last_cmd_sent_ms = 0.0
        before_count = len(rx)
        self.window.like_btn.click()
        self.assertTrue(_pump_until(lambda: len(rx) > before_count))
        like_cmd = parse_message(rx[-1])
        client.sendTextMessage(
            make_command_ack(
                like_cmd.payload["id"],
                "like",
                False,
                reason="not_in_instagram",
                detail="Open Instagram on phone first",
            )
        )
        self.assertTrue(_pump_until(lambda: "Open Instagram" in self.window.toast.text()))
        client.close()

    def test_settings_store_roundtrip(self):
        store = DesktopSettingsStore()
        original = store.load()
        try:
            store.save(DesktopPreferences(port=9123, loopback_only=True, minimize_to_tray=False))
            loaded = store.load()
            self.assertEqual(loaded.port, 9123)
            self.assertTrue(loaded.loopback_only)
            self.assertFalse(loaded.minimize_to_tray)
        finally:
            store.save(original)


if __name__ == "__main__":
    unittest.main()
