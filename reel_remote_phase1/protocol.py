"""Documented JSON WebSocket message protocol for LAZY RAM SOLUTIONS Reel Remote."""

from __future__ import annotations

from dataclasses import dataclass
from enum import Enum
import hmac
import ipaddress
import json
import secrets
import time
from typing import Any

PROTOCOL_VERSION = 1
MAX_MESSAGE_BYTES = 4096

VALID_REEL_ACTIONS = frozenset({
    "next_reel",
    "prev_reel",
    "pause_resume",
    "like",
    "comments",
    "speed_2x_start",
    "speed_2x_stop",
    "mute",
})


class ConnectionState(str, Enum):
    """Explicit connection states shared between server and UI."""

    DISCONNECTED = "disconnected"
    CONNECTING = "connecting"
    CONNECTED = "connected"


class ProtocolError(ValueError):
    """Raised when an incoming WebSocket message fails schema validation."""


@dataclass(frozen=True)
class ProtocolMessage:
    """Validated protocol message envelope."""

    msg_type: str
    version: int
    payload: dict[str, Any]


def generate_pairing_code() -> str:
    """Return a cryptographically random 6-digit numeric pairing code."""
    return f"{secrets.randbelow(1_000_000):06d}"


def generate_session_credentials() -> tuple[str, str]:
    """Return cryptographically random (session_id, auth_token)."""
    return secrets.token_hex(8), secrets.token_urlsafe(24)


def is_valid_pairing_code_format(code: str) -> bool:
    """Check that a pairing code consists of exactly 6 ASCII digits."""
    return isinstance(code, str) and len(code) == 6 and code.isascii() and code.isdigit()


def verify_pairing_code(expected: str, provided: str) -> bool:
    """Verify a 6-digit pairing code in constant time."""
    if not (is_valid_pairing_code_format(expected) and is_valid_pairing_code_format(provided)):
        return False
    return hmac.compare_digest(expected, provided)


def verify_token(expected: str, provided: str) -> bool:
    """Verify a non-empty session token in constant time."""
    if not expected or not isinstance(provided, str) or not provided:
        return False
    return hmac.compare_digest(expected, provided)


def is_private_lan_ipv4(ip_text: str, allow_loopback: bool = False) -> bool:
    """Return True if ip_text is a private RFC1918 LAN IPv4 (never APIPA or public)."""
    try:
        addr = ipaddress.IPv4Address(ip_text.strip())
    except ValueError:
        return False

    if addr.is_loopback:
        return allow_loopback
    if addr.is_link_local or addr.is_multicast or addr.is_unspecified:
        return False
    return addr.is_private


def parse_message(raw_text: str) -> ProtocolMessage:
    """Parse and validate a UTF-8 JSON protocol message."""
    if not isinstance(raw_text, str):
        raise ProtocolError("Message must be text")
    if len(raw_text.encode("utf-8")) > MAX_MESSAGE_BYTES:
        raise ProtocolError("Message exceeds max size")

    try:
        data = json.loads(raw_text)
    except json.JSONDecodeError as exc:
        raise ProtocolError("Invalid JSON") from exc

    if not isinstance(data, dict):
        raise ProtocolError("Payload must be a JSON object")

    msg_type = data.get("type")
    version = data.get("version")
    if not isinstance(msg_type, str) or not msg_type:
        raise ProtocolError("Missing message type")
    if version != PROTOCOL_VERSION:
        raise ProtocolError(f"Unsupported protocol version: {version!r}")

    if msg_type == "command":
        action = data.get("action")
        cmd_id = data.get("id")
        if not isinstance(action, str) or action not in VALID_REEL_ACTIONS:
            raise ProtocolError(f"Unsupported command action: {action!r}")
        if not isinstance(cmd_id, str) or not cmd_id:
            raise ProtocolError("Missing command id")

    return ProtocolMessage(msg_type=msg_type, version=version, payload=data)


def encode_message(msg_type: str, **fields: Any) -> str:
    """Serialize a versioned protocol message to compact JSON."""
    payload: dict[str, Any] = {"type": msg_type, "version": PROTOCOL_VERSION}
    payload.update(fields)
    return json.dumps(payload, separators=(",", ":"))


def make_pair_request(code: str, device_name: str = "Android") -> str:
    """Build a pair_request message."""
    clean_name = (device_name or "Android").strip()[:40] or "Android"
    return encode_message("pair_request", code=code, device_name=clean_name)


def make_pair_resume(session_id: str, auth_token: str, device_name: str = "Android") -> str:
    """Build a pair_resume message for authenticated reconnection."""
    clean_name = (device_name or "Android").strip()[:40] or "Android"
    return encode_message(
        "pair_resume",
        session_id=session_id,
        auth_token=auth_token,
        device_name=clean_name,
    )


def make_pair_ack(
    session_id: str,
    auth_token: str = "",
    server_name: str = "LAZY RAM SOLUTIONS",
) -> str:
    """Build a pair_ack message after valid pairing or session resume."""
    return encode_message(
        "pair_ack",
        ok=True,
        session_id=session_id,
        auth_token=auth_token,
        server_name=server_name,
    )


def make_pair_reject(reason: str) -> str:
    """Build a pair_reject message with a short machine-readable reason."""
    return encode_message("pair_reject", ok=False, reason=reason)


def make_command(action: str, cmd_id: str | None = None) -> str:
    """Build an authenticated Reel control command message."""
    if action not in VALID_REEL_ACTIONS:
        raise ProtocolError(f"Unsupported command action: {action!r}")
    return encode_message(
        "command",
        id=cmd_id or secrets.token_hex(6),
        action=action,
    )


def make_command_ack(
    cmd_id: str,
    action: str,
    ok: bool,
    supported: bool = True,
    active: bool = False,
    reason: str = "",
    detail: str = "",
) -> str:
    """Build a command_ack message reporting real execution outcome."""
    return encode_message(
        "command_ack",
        id=cmd_id,
        action=action,
        ok=ok,
        supported=supported,
        active=active,
        reason=reason,
        detail=detail,
    )


def make_client_status(accessibility_enabled: bool, in_instagram: bool) -> str:
    """Build a client_status message reporting Android Accessibility readiness."""
    return encode_message(
        "client_status",
        accessibility_enabled=bool(accessibility_enabled),
        in_instagram=bool(in_instagram),
    )


def make_ping(ts_ms: int | None = None) -> str:
    """Build a heartbeat ping message."""
    return encode_message("ping", ts=ts_ms if ts_ms is not None else int(time.time() * 1000))


def make_pong(ts_ms: int) -> str:
    """Build a heartbeat pong message echoing the peer timestamp."""
    return encode_message("pong", ts=ts_ms)


def make_disconnect(reason: str = "user_disconnect") -> str:
    """Build a clean disconnect notification."""
    return encode_message("disconnect", reason=reason)
