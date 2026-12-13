# LAZY RAM SOLUTIONS — Reel Remote

Cross-device Instagram Reels remote suite consisting of:
- **Windows Floating Dock** ([reel_remote_phase1](reel_remote_phase1/)) — Python + PySide6 compact always-on-top glass remote with local-LAN WebSocket server, system tray, keyboard shortcuts, and connection settings.
- **Android Companion App** ([android](android/)) — Kotlin + Jetpack Compose app (`com.sriram.reelremote`) with OkHttp WebSocket client, 6-digit pairing authentication, and an Instagram-scoped Android Accessibility Service.

---

## Architecture Overview
- **Transport**: Local Wi-Fi WebSockets (`ws://<lan-ip>:<port>`), documented in [PROTOCOL.md](PROTOCOL.md).
- **Security**:
  - Windows binds strictly to the active private RFC1918 LAN IPv4 address (never `0.0.0.0` or public interfaces).
  - Android blocks public IPs and non-LAN hostnames before opening a socket.
  - Cryptographically random 6-digit pairing code (`secrets.randbelow`), constant-time checks (`hmac.compare_digest`), 5-attempt lockout with automatic code rotation, 10s unauthenticated timeout, per-session rate limiting, and in-memory session resume tokens.
  - Android Accessibility Service is strictly scoped to `com.instagram.android` and refuses commands when Instagram is not in the foreground.

---

## Windows Setup & Run

Requirements: Windows 10/11, Python 3.10+.

From the repository root (`e:\sriram intern\downloadsss\reel_remote_phase1`):
```powershell
.\reel_remote_phase1\.venv\Scripts\python.exe .\reel_remote_phase1\main.py
```

Or to create a fresh virtual environment inside `reel_remote_phase1\`:
```powershell
cd reel_remote_phase1
py -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe main.py
```

### Keyboard Shortcuts (when the floating dock is focused)
- `Left` / `Up`: Previous reel
- `Right` / `Down`: Next reel
- `Space` / `K`: Pause / resume
- `L`: Like / unlike
- `C`: Open comments
- `2` / `S`: Toggle 2× playback speed press-and-hold
- `M`: Mute / unmute
- `Ctrl+Shift+C`: Copy IP, port & 6-digit code
- `Ctrl+Shift+R`: Generate a new 6-digit code

Right-click the dock (or use the System Tray icon) for **Connection Settings...**, **Start/Stop Server**, **New Pairing Code**, **Disconnect Phone**, or **Quit**.

---

## Android Build (GitHub Actions — No Android Studio Required)

1. Push the repository to your GitHub `main` branch (or trigger **Actions → Android Debug APK Build → Run workflow**).
2. Wait for the `Build LAZY RAM SOLUTIONS Debug APK` job to finish (`./gradlew testDebugUnitTest assembleDebug`).
3. Download the `lazy-ram-solutions-reel-remote-debug-apk` artifact and install the `.apk` on your Android phone (Android 8.0 / API 26+).

---

## Phone Setup & Pairing Steps
1. Connect both your Windows PC and Android phone to the **same Wi-Fi network**.
2. Launch the Windows floating bar and note the **IP:Port** and **6-digit CODE** shown on the HUD strip.
3. Open **LAZY RAM SOLUTIONS** on Android → **Connect** tab:
   - Enter the Desktop **IP** and **Port** (default `8765`).
   - Tap **ENTER CODE →** (or switch to **Pairing**) and enter the **6-digit pairing code**.
   - Tap **CONNECT**.
4. Tap **OPEN ACCESSIBILITY SETTINGS** (in **Connect** or **Settings**):
   - Locate **LAZY RAM SOLUTIONS — Reel Control** under Downloaded/Installed Apps.
   - Enable the service and confirm the system prompt.
5. Open **Instagram Reels** on your phone and control playback from the Windows floating bar.

---

## Automated Tests

Run all Windows protocol, server, and UI tests:
```powershell
.\reel_remote_phase1\.venv\Scripts\python.exe -m unittest discover -s .\reel_remote_phase1\tests -v
```

Android JVM unit tests run automatically in GitHub Actions via `./gradlew testDebugUnitTest`.

See [TROUBLESHOOTING.md](TROUBLESHOOTING.md) for common Wi-Fi, firewall, pairing, and Instagram Accessibility notes.
