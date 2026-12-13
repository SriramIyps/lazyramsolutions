# LAZY RAM SOLUTIONS — Reel Remote Wi-Fi Protocol (v1)

Versioned JSON-over-WebSocket protocol connecting the Windows desktop host (`PySide6` + `QWebSocketServer`) and the Android companion app (`Kotlin` + `OkHttp`) over the same local Wi-Fi network.

## Transport & Security Model
- **Transport**: WebSocket (`ws://<local-lan-ip>:<port>`) on the local Wi-Fi subnet. Default port: `8765` (falls back up to `8775` if occupied).
- **Local Interface Binding**: Desktop binds strictly to the active private RFC1918 LAN IPv4 interface (`192.168.0.0/16`, `10.0.0.0/8`, or `172.16.0.0/12`) or `127.0.0.1` in local-only mode. Android rejects non-private/public hostnames and IPs before dialing.
- **Six-Digit Pairing & Session Token Authentication**:
  - Desktop generates a cryptographically random 6-digit numeric code (`secrets.randbelow`) and issues a random `session_id` + `auth_token` (`secrets.token_urlsafe(24)`) upon successful pairing.
  - Unauthenticated clients must authenticate within `10` seconds or are disconnected.
  - Constant-time comparison (`hmac.compare_digest`) for both pairing codes and session resume tokens.
  - Brute-force protection: `5` consecutive invalid attempts trigger a `30`-second lockout and rotate the pairing code.
  - Per-session rate limiting (`20` messages/second) and `4096`-byte maximum payload size.
  - Single active authenticated session at a time; no passwords or personal data are stored or transmitted.

## Message Types (`"version": 1`)

### 1. `pair_request` (Android → Desktop)
```json
{
  "type": "pair_request",
  "version": 1,
  "code": "482910",
  "device_name": "Pixel 8"
}
```

### 2. `pair_resume` (Android → Desktop, automatic reconnect)
Allows seamless reconnection after a temporary Wi-Fi drop without re-entering the 6-digit code, while the server still holds the active session token in memory.
```json
{
  "type": "pair_resume",
  "version": 1,
  "session_id": "a1b2c3d4e5f6",
  "auth_token": "...",
  "device_name": "Pixel 8"
}
```

### 3. `pair_ack` (Desktop → Android)
```json
{
  "type": "pair_ack",
  "version": 1,
  "ok": true,
  "session_id": "a1b2c3d4e5f6",
  "auth_token": "...",
  "server_name": "LAZY RAM SOLUTIONS"
}
```

### 4. `pair_reject` (Desktop → Android)
```json
{
  "type": "pair_reject",
  "version": 1,
  "ok": false,
  "reason": "invalid_code"
}
```
Allowed `reason` values: `invalid_code`, `invalid_token`, `locked_out`, `already_paired`, `bad_request`.

### 5. `command` (Desktop → Android, authenticated only)
```json
{
  "type": "command",
  "version": 1,
  "id": "cmd_01",
  "action": "next_reel"
}
```
Supported `action` values:
- `next_reel`
- `prev_reel`
- `pause_resume`
- `like`
- `comments`
- `speed_2x_start`
- `speed_2x_stop`
- `mute`

### 6. `command_ack` (Android → Desktop)
```json
{
  "type": "command_ack",
  "version": 1,
  "id": "cmd_01",
  "action": "next_reel",
  "ok": true,
  "supported": true,
  "active": false,
  "reason": "",
  "detail": "Swiped to next reel"
}
```
Common failure `reason` values: `accessibility_disabled`, `not_in_instagram`, `node_not_found`, `gesture_cancelled`, `unsupported`.

### 7. `client_status` (Android → Desktop)
Reports live Accessibility permission and foreground-app readiness.
```json
{
  "type": "client_status",
  "version": 1,
  "accessibility_enabled": true,
  "in_instagram": false
}
```

### 8. `ping` / `pong` (Bidirectional Heartbeat)
```json
{"type": "ping", "version": 1, "ts": 1734060000000}
{"type": "pong", "version": 1, "ts": 1734060000000}
```

### 9. `disconnect` (Bidirectional Clean Teardown)
```json
{"type": "disconnect", "version": 1, "reason": "user_disconnect"}
```
