"""Persistent connection settings and dark-glass Settings dialog for Reel Remote."""

from __future__ import annotations

from dataclasses import dataclass
from PySide6.QtCore import QSettings, Qt
from PySide6.QtWidgets import (
    QCheckBox,
    QDialog,
    QHBoxLayout,
    QLabel,
    QPushButton,
    QSpinBox,
    QVBoxLayout,
)


@dataclass
class DesktopPreferences:
    """User-configurable Windows host settings."""

    port: int = 8765
    loopback_only: bool = False
    minimize_to_tray: bool = False


class DesktopSettingsStore:
    """Persist Windows connection settings via QSettings."""

    def __init__(self):
        self._qs = QSettings("LazyRamSolutions", "ReelRemote")

    def load(self) -> DesktopPreferences:
        port = int(self._qs.value("network/port", 8765))
        if not (1024 <= port <= 65535):
            port = 8765
        return DesktopPreferences(
            port=port,
            loopback_only=str(self._qs.value("network/loopback_only", "false")).lower() == "true",
            minimize_to_tray=str(self._qs.value("ui/minimize_to_tray", "false")).lower() == "true",
        )

    def save(self, prefs: DesktopPreferences):
        self._qs.setValue("network/port", prefs.port)
        self._qs.setValue("network/loopback_only", "true" if prefs.loopback_only else "false")
        self._qs.setValue("ui/minimize_to_tray", "true" if prefs.minimize_to_tray else "false")
        self._qs.sync()


class ConnectionSettingsDialog(QDialog):
    """Compact dark-glass connection settings and server control dialog."""

    def __init__(
        self,
        prefs: DesktopPreferences,
        server_running: bool,
        endpoint_text: str,
        pairing_code: str,
        on_toggle_server,
        on_new_code,
        parent=None,
    ):
        super().__init__(parent)
        self._on_toggle_server = on_toggle_server
        self._on_new_code = on_new_code
        self.setWindowTitle("LAZY RAM SOLUTIONS — Connection Settings")
        self.setFixedWidth(320)
        self.setWindowFlags(self.windowFlags() | Qt.WindowType.WindowStaysOnTopHint)
        self.setStyleSheet("""
            QDialog {
                background: #0d1322;
                color: #eff6ff;
                font-family: 'Segoe UI';
            }
            QLabel { color: #cfe0f5; font-size: 11px; }
            QLabel#title { color: #73d6ff; font-size: 12px; font-weight: 800; letter-spacing: 1px; }
            QLabel#info {
                background: #141d31;
                border: 1px solid rgba(115, 214, 255, 90);
                border-radius: 8px;
                padding: 8px;
                font-family: 'Consolas', 'Segoe UI';
                color: #9ed9ff;
                font-size: 11px;
            }
            QSpinBox {
                background: #141d31;
                color: #eff6ff;
                border: 1px solid rgba(115, 214, 255, 110);
                border-radius: 6px;
                padding: 4px 8px;
            }
            QCheckBox { color: #dce9f8; font-size: 11px; spacing: 6px; }
            QPushButton {
                background: #23344f;
                color: #eff6ff;
                border: 1px solid rgba(115, 214, 255, 120);
                border-radius: 7px;
                padding: 6px 12px;
                font-weight: 700;
                font-size: 11px;
            }
            QPushButton:hover { background: #2f486e; }
        """)

        layout = QVBoxLayout(self)
        layout.setContentsMargins(16, 14, 16, 14)
        layout.setSpacing(10)

        header = QLabel("LAZY RAM SOLUTIONS • WI-FI SETTINGS")
        header.setObjectName("title")
        layout.addWidget(header)

        self._info_label = QLabel(
            f"Endpoint: {endpoint_text}\nPairing Code: {pairing_code}\n"
            f"Server: {'Running' if server_running else 'Stopped'}"
        )
        self._info_label.setObjectName("info")
        layout.addWidget(self._info_label)

        server_row = QHBoxLayout()
        self._toggle_btn = QPushButton("Stop Server" if server_running else "Start Server")
        self._toggle_btn.clicked.connect(self._handle_toggle)
        self._code_btn = QPushButton("New 6-Digit Code")
        self._code_btn.clicked.connect(self._handle_new_code)
        server_row.addWidget(self._toggle_btn)
        server_row.addWidget(self._code_btn)
        layout.addLayout(server_row)

        port_row = QHBoxLayout()
        port_row.addWidget(QLabel("Preferred Port (1024–65535):"))
        self._port_spin = QSpinBox()
        self._port_spin.setRange(1024, 65535)
        self._port_spin.setValue(prefs.port)
        port_row.addWidget(self._port_spin)
        layout.addLayout(port_row)

        self._loopback_cb = QCheckBox("Restrict to localhost only (127.0.0.1)")
        self._loopback_cb.setChecked(prefs.loopback_only)
        layout.addWidget(self._loopback_cb)

        self._tray_cb = QCheckBox("Minimize to system tray when closing bar")
        self._tray_cb.setChecked(prefs.minimize_to_tray)
        layout.addWidget(self._tray_cb)

        actions = QHBoxLayout()
        actions.addStretch()
        cancel_btn = QPushButton("Cancel")
        cancel_btn.clicked.connect(self.reject)
        save_btn = QPushButton("Save & Apply")
        save_btn.clicked.connect(self.accept)
        actions.addWidget(cancel_btn)
        actions.addWidget(save_btn)
        layout.addLayout(actions)

    def _handle_toggle(self):
        running, endpoint_text, code = self._on_toggle_server()
        self._toggle_btn.setText("Stop Server" if running else "Start Server")
        self._info_label.setText(
            f"Endpoint: {endpoint_text}\nPairing Code: {code}\n"
            f"Server: {'Running' if running else 'Stopped'}"
        )

    def _handle_new_code(self):
        endpoint_text, code, running = self._on_new_code()
        self._info_label.setText(
            f"Endpoint: {endpoint_text}\nPairing Code: {code}\n"
            f"Server: {'Running' if running else 'Stopped'}"
        )

    def result_preferences(self) -> DesktopPreferences:
        return DesktopPreferences(
            port=int(self._port_spin.value()),
            loopback_only=self._loopback_cb.isChecked(),
            minimize_to_tray=self._tray_cb.isChecked(),
        )
