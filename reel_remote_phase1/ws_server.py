"""Local-LAN WebSocket server with 6-digit pairing, token resume, and rate limiting."""

from __future__ import annotations

from collections import deque
import secrets
import time
from PySide6.QtCore import QObject, QTimer, Signal
from PySide6.QtNetwork import QAbstractSocket, QHostAddress, QNetworkInterface
from PySide6.QtWebSockets import QWebSocket, QWebSocketServer
from shiboken6 import isValid

from protocol import (
    ConnectionState,
    ProtocolError,
    generate_pairing_code,
    generate_session_credentials,
    is_private_lan_ipv4,
    make_command,
    make_disconnect,
    make_pair_ack,
    make_pair_reject,
    make_ping,
    make_pong,
    parse_message,
    verify_pairing_code,
    verify_token,
)


def _normalize_ipv4(ip_text: str) -> str:
    """Strip IPv6-mapped IPv4 prefix (::ffff:) when inspecting peer addresses."""
    if ip_text.startswith("::ffff:"):
        return ip_text[7:]
    return ip_text


def detect_local_lan_ip() -> str:
    """Return the active Wi-Fi/Ethernet RFC1918 IPv4 address, or 127.0.0.1 offline."""
    candidates: list[tuple[int, str]] = []
    flags = QNetworkInterface.InterfaceFlag
    itype = QNetworkInterface.InterfaceType

    for iface in QNetworkInterface.allInterfaces():
        if not (iface.flags() & flags.IsUp) or not (iface.flags() & flags.IsRunning):
            continue
        if iface.flags() & flags.IsLoopBack:
            continue

        rank = 0
        if iface.type() == itype.Wifi:
            rank = 2
        elif iface.type() == itype.Ethernet:
            rank = 1

        for entry in iface.addressEntries():
            ip = entry.ip()
            if ip.protocol() != QAbstractSocket.NetworkLayerProtocol.IPv4Protocol:
                continue
            ip_str = ip.toString()
            if is_private_lan_ipv4(ip_str, allow_loopback=False):
                candidates.append((rank, ip_str))

    if not candidates:
        return "127.0.0.1"

    candidates.sort(key=lambda item: item[0], reverse=True)
    return candidates[0][1]


class ReelWebSocketServer(QObject):
    """Single-session LAN WebSocket server with 6-digit pairing, token resume, and heartbeat."""

    state_changed = Signal(str, str)
    server_running_changed = Signal(bool)
    endpoint_changed = Signal(str, int)
    pairing_code_changed = Signal(str)
    client_connected = Signal(str)
    client_disconnected = Signal(str)
    auth_failed = Signal(str)
    command_ack_received = Signal(dict)
    client_status_received = Signal(bool, bool)

    def __init__(
        self,
        parent: QObject | None = None,
        auth_timeout_ms: int = 10_000,
        ping_interval_ms: int = 5_000,
        pong_timeout_ms: int = 12_000,
        max_failed_attempts: int = 5,
        lockout_seconds: float = 30.0,
        rate_limit_per_sec: int = 20,
    ):
        super().__init__(parent)
        self._auth_timeout_ms = auth_timeout_ms
        self._ping_interval_ms = ping_interval_ms
        self._pong_timeout_ms = pong_timeout_ms
        self._max_failed_attempts = max_failed_attempts
        self._lockout_seconds = lockout_seconds
        self._rate_limit_per_sec = rate_limit_per_sec

        self._server = QWebSocketServer(
            "LAZY RAM SOLUTIONS Reel Remote",
            QWebSocketServer.SslMode.NonSecureMode,
            self,
        )
        self._server.newConnection.connect(self._on_new_connection)

        self._host: str = "127.0.0.1"
        self._port: int = 0
        self._pairing_code: str = generate_pairing_code()
        self._state: ConnectionState = ConnectionState.DISCONNECTED

        self._session_id: str = ""
        self._auth_token: str = ""

        self._active_client: QWebSocket | None = None
        self._active_device_name: str = ""
        self._pending_clients: dict[QWebSocket, QTimer] = {}

        self._failed_attempts: int = 0
        self._lockout_until: float = 0.0
        self._last_rx_monotonic: float = 0.0
        self._rx_timestamps: deque[float] = deque()

        self._ping_timer = QTimer(self)
        self._ping_timer.setInterval(self._ping_interval_ms)
        self._ping_timer.timeout.connect(self._send_heartbeat)

        self._watchdog_timer = QTimer(self)
        self._watchdog_timer.setInterval(max(500, self._ping_interval_ms // 2))
        self._watchdog_timer.timeout.connect(self._check_heartbeat_timeout)

    @property
    def host(self) -> str:
        return self._host

    @property
    def port(self) -> int:
        return self._port

    @property
    def is_running(self) -> bool:
        return self._server.isListening()

    @property
    def pairing_code(self) -> str:
        return self._pairing_code

    @property
    def state(self) -> ConnectionState:
        return self._state

    @property
    def active_device_name(self) -> str:
        return self._active_device_name

    def start(self, host: str | None = None, port: int = 8765, max_port_scan: int = 10) -> bool:
        """Bind WebSocket server to the local LAN IPv4 interface."""
        if self._server.isListening():
            return True

        target_host = host or detect_local_lan_ip()
        if not is_private_lan_ipv4(target_host, allow_loopback=True):
            self._set_state(ConnectionState.DISCONNECTED, "Refused non-local bind address")
            return False

        addr = QHostAddress(target_host)
        for offset in range(max_port_scan + 1):
            candidate_port = port + offset
            if self._server.listen(addr, candidate_port):
                self._host = target_host
                self._port = int(self._server.serverPort())
                self.server_running_changed.emit(True)
                self.endpoint_changed.emit(self._host, self._port)
                self.pairing_code_changed.emit(self._pairing_code)
                self._set_state(
                    ConnectionState.DISCONNECTED,
                    f"Listening on {self._host}:{self._port}",
                )
                return True

        self._set_state(ConnectionState.DISCONNECTED, "Unable to bind local WebSocket port")
        return False

    def regenerate_pairing_code(self) -> str:
        """Rotate the 6-digit pairing code, clear lockout, and revoke any resume token."""
        self._pairing_code = generate_pairing_code()
        self._failed_attempts = 0
        self._lockout_until = 0.0
        self._session_id = ""
        self._auth_token = ""
        self.pairing_code_changed.emit(self._pairing_code)
        return self._pairing_code

    def send_command(self, action: str) -> str | None:
        """Send an authenticated Reel command to the paired phone. Returns cmd_id or None."""
        if self._active_client is None or self._state != ConnectionState.CONNECTED:
            return None
        cmd_id = secrets.token_hex(6)
        self._active_client.sendTextMessage(make_command(action, cmd_id=cmd_id))
        return cmd_id

    def disconnect_client(self, reason: str = "user_disconnect"):
        """Intentionally disconnect the currently paired phone and revoke session resume."""
        self._session_id = ""
        self._auth_token = ""
        client = self._active_client
        if client is None:
            return
        self._stop_heartbeat()
        self._active_client = None
        self._active_device_name = ""
        if isValid(client):
            try:
                client.sendTextMessage(make_disconnect(reason))
                client.flush()
            except Exception:
                pass
            client.close()
        self.client_disconnected.emit(reason)
        detail = f"Listening on {self._host}:{self._port}" if self.is_running else "Server stopped"
        self._set_state(ConnectionState.DISCONNECTED, detail)

    def stop(self):
        """Shut down the WebSocket server and all open sockets cleanly."""
        self._stop_heartbeat()
        for client, timer in list(self._pending_clients.items()):
            timer.stop()
            if isValid(client):
                client.close()
        self._pending_clients.clear()

        if self._active_client is not None:
            self.disconnect_client("server_shutdown")

        if self._server.isListening():
            self._server.close()
        self._port = 0
        self.server_running_changed.emit(False)
        self.endpoint_changed.emit(self._host, 0)
        self._set_state(ConnectionState.DISCONNECTED, "Server stopped")

    def _set_state(self, new_state: ConnectionState, detail: str):
        self._state = new_state
        self.state_changed.emit(new_state.value, detail)

    def _within_rate_limit(self) -> bool:
        now = time.monotonic()
        cutoff = now - 1.0
        while self._rx_timestamps and self._rx_timestamps[0] < cutoff:
            self._rx_timestamps.popleft()
        if len(self._rx_timestamps) >= self._rate_limit_per_sec:
            return False
        self._rx_timestamps.append(now)
        return True

    def _on_new_connection(self):
        while self._server.hasPendingConnections():
            socket = self._server.nextPendingConnection()
            if socket is None:
                continue

            peer_ip = _normalize_ipv4(socket.peerAddress().toString())
            if not is_private_lan_ipv4(peer_ip, allow_loopback=True):
                socket.close()
                socket.deleteLater()
                continue

            if self._active_client is not None:
                socket.sendTextMessage(make_pair_reject("already_paired"))
                socket.flush()
                socket.close()
                socket.deleteLater()
                continue

            socket.textMessageReceived.connect(
                lambda msg, s=socket: self._on_text_message(s, msg)
            )
            socket.disconnected.connect(lambda s=socket: self._on_socket_disconnected(s))

            auth_timer = QTimer(self)
            auth_timer.setSingleShot(True)
            auth_timer.setInterval(self._auth_timeout_ms)
            auth_timer.timeout.connect(lambda s=socket: self._on_auth_timeout(s))
            self._pending_clients[socket] = auth_timer
            auth_timer.start()

            if self._state == ConnectionState.DISCONNECTED:
                self._set_state(ConnectionState.CONNECTING, "Phone pairing...")

    def _on_auth_timeout(self, socket: QWebSocket):
        if socket not in self._pending_clients:
            return
        self._remove_pending(socket)
        if isValid(socket):
            socket.sendTextMessage(make_pair_reject("bad_request"))
            socket.flush()
            socket.close()
        self.auth_failed.emit("auth_timeout")
        if self._active_client is None and not self._pending_clients:
            self._set_state(ConnectionState.DISCONNECTED, "Pairing timed out")

    def _on_text_message(self, socket: QWebSocket, raw_text: str):
        if not self._within_rate_limit():
            if socket in self._pending_clients:
                self._reject_pending(socket, "rate_limited")
            elif socket is self._active_client:
                self.disconnect_client("rate_limited")
            return

        try:
            msg = parse_message(raw_text)
        except ProtocolError:
            if socket in self._pending_clients:
                self._reject_pending(socket, "bad_request")
            return

        if socket in self._pending_clients:
            self._handle_pending_message(socket, msg.msg_type, msg.payload)
            return

        if socket is self._active_client:
            self._last_rx_monotonic = time.monotonic()
            if msg.msg_type == "ping":
                ts_val = msg.payload.get("ts")
                if isinstance(ts_val, int):
                    socket.sendTextMessage(make_pong(ts_val))
            elif msg.msg_type == "pong":
                pass
            elif msg.msg_type == "command_ack":
                self.command_ack_received.emit(msg.payload)
            elif msg.msg_type == "client_status":
                self.client_status_received.emit(
                    bool(msg.payload.get("accessibility_enabled", False)),
                    bool(msg.payload.get("in_instagram", False)),
                )
            elif msg.msg_type == "disconnect":
                reason = str(msg.payload.get("reason") or "user_disconnect")
                self._session_id = ""
                self._auth_token = ""
                self._stop_heartbeat()
                self._active_client = None
                self._active_device_name = ""
                socket.close()
                self.client_disconnected.emit(reason)
                self._set_state(
                    ConnectionState.DISCONNECTED,
                    f"Listening on {self._host}:{self._port}",
                )

    def _handle_pending_message(self, socket: QWebSocket, msg_type: str, payload: dict):
        now = time.monotonic()
        if now < self._lockout_until:
            self._reject_pending(socket, "locked_out")
            return

        if msg_type == "pair_resume":
            sid = payload.get("session_id", "")
            tok = payload.get("auth_token", "")
            if (
                self._session_id
                and verify_token(self._session_id, sid)
                and verify_token(self._auth_token, tok)
            ):
                self._promote_authenticated(socket, payload, rotate_token=False)
            else:
                self._reject_pending(socket, "invalid_token")
            return

        if msg_type != "pair_request":
            self._reject_pending(socket, "bad_request")
            return

        provided_code = payload.get("code", "")
        if not isinstance(provided_code, str) or not verify_pairing_code(
            self._pairing_code, provided_code
        ):
            self._failed_attempts += 1
            if self._failed_attempts >= self._max_failed_attempts:
                self._lockout_until = now + self._lockout_seconds
                self._failed_attempts = 0
                self._pairing_code = generate_pairing_code()
                self._session_id = ""
                self._auth_token = ""
                self.pairing_code_changed.emit(self._pairing_code)
                self._reject_pending(socket, "locked_out")
            else:
                self._reject_pending(socket, "invalid_code")
            return

        self._promote_authenticated(socket, payload, rotate_token=True)

    def _promote_authenticated(self, socket: QWebSocket, payload: dict, rotate_token: bool):
        self._failed_attempts = 0
        self._lockout_until = 0.0
        self._remove_pending(socket)

        if rotate_token or not self._session_id or not self._auth_token:
            self._session_id, self._auth_token = generate_session_credentials()

        device_name = str(payload.get("device_name") or "Android").strip()[:40] or "Android"
        self._active_client = socket
        self._active_device_name = device_name
        self._last_rx_monotonic = time.monotonic()
        self._rx_timestamps.clear()

        socket.sendTextMessage(make_pair_ack(self._session_id, self._auth_token))
        self._start_heartbeat()

        self.client_connected.emit(device_name)
        self._set_state(ConnectionState.CONNECTED, f"Connected: {device_name}")

    def _reject_pending(self, socket: QWebSocket, reason: str):
        self._remove_pending(socket)
        if isValid(socket):
            socket.sendTextMessage(make_pair_reject(reason))
            socket.flush()
            socket.close()
        self.auth_failed.emit(reason)
        if self._active_client is None and not self._pending_clients:
            self._set_state(ConnectionState.DISCONNECTED, f"Auth failed ({reason})")

    def _remove_pending(self, socket: QWebSocket):
        timer = self._pending_clients.pop(socket, None)
        if timer is not None:
            timer.stop()
            timer.deleteLater()

    def _on_socket_disconnected(self, socket: QWebSocket):
        if not isValid(socket):
            return
        if socket in self._pending_clients:
            self._remove_pending(socket)
            if self._active_client is None and not self._pending_clients:
                self._set_state(
                    ConnectionState.DISCONNECTED,
                    f"Listening on {self._host}:{self._port}",
                )
        elif socket is self._active_client:
            self._stop_heartbeat()
            self._active_client = None
            self._active_device_name = ""
            self.client_disconnected.emit("connection_lost")
            self._set_state(
                ConnectionState.DISCONNECTED,
                f"Phone disconnected — listening on {self._host}:{self._port}",
            )
        if isValid(socket):
            socket.deleteLater()

    def _start_heartbeat(self):
        self._ping_timer.start()
        self._watchdog_timer.start()

    def _stop_heartbeat(self):
        self._ping_timer.stop()
        self._watchdog_timer.stop()

    def _send_heartbeat(self):
        if self._active_client is not None and isValid(self._active_client):
            self._active_client.sendTextMessage(make_ping())

    def _check_heartbeat_timeout(self):
        if self._active_client is None:
            return
        elapsed_ms = (time.monotonic() - self._last_rx_monotonic) * 1000.0
        if elapsed_ms > self._pong_timeout_ms:
            client = self._active_client
            self._stop_heartbeat()
            self._active_client = None
            self._active_device_name = ""
            if isValid(client):
                client.close()
            self.client_disconnected.emit("heartbeat_timeout")
            self._set_state(
                ConnectionState.DISCONNECTED,
                f"Heartbeat lost — listening on {self._host}:{self._port}",
            )
