# Troubleshooting — LAZY RAM SOLUTIONS (Reel Remote)

## 1. Android cannot connect to Windows (`Connection failed` / timeout)
- **Same Wi-Fi subnet**: Confirm both devices are on the same router/Wi-Fi network (avoid Guest Wi-Fi or AP/client isolation, which blocks device-to-device LAN traffic).
- **Windows Firewall**: When Windows prompts for network access on first run, allow **Private networks** for Python (`python.exe`). If previously blocked, allow inbound TCP on port `8765` (or your configured port) for Private networks in *Windows Defender Firewall*.
- **VPN / Virtual Adapters**: Disable active VPNs if they intercept local subnet routing, or verify the IP shown on the Windows HUD strip matches your actual Wi-Fi adapter (`ipconfig`).
- **Loopback-only setting**: Right-click the dock → **Connection Settings...** and make sure **Restrict to localhost only (127.0.0.1)** is unchecked for real Wi-Fi phones.

## 2. Pairing rejected (`Invalid 6-digit pairing code` or `Pairing locked`)
- **Rotated code**: After `5` consecutive wrong codes, the desktop locks pairing for `30` seconds and automatically generates a new 6-digit code. Wait 30 seconds or right-click the dock → **New Pairing Code** to reset immediately.
- **Already paired**: Only one Android client may be paired at a time. Use **Disconnect Phone** on desktop or **DISCONNECT** on Android before pairing another device.

## 3. Connected, but Reel buttons fail on Android
- **`Enable Accessibility Service on phone`**: Open **LAZY RAM SOLUTIONS** → **Settings** → **ENABLE ACCESSIBILITY SERVICE**, then turn on **LAZY RAM SOLUTIONS — Reel Control**. Some Android OEMs (Xiaomi/MIUI, Samsung, Oppo/ColorOS, Vivo) require allowing *Restricted Settings* in App Info (`⋮ → Allow restricted settings`) for sideloaded APKs before Accessibility can be toggled on.
- **`Open Instagram on phone first`**: For safety, commands are rejected unless Instagram (`com.instagram.android`) is currently open in the foreground.
- **`Control not found on current Reel screen` (Like / Mute)**: Instagram periodically updates its UI resource IDs and content descriptions across app versions/A/B tests. Next/Previous swipe, Pause/Resume, and 2× speed hold rely on screen gestures and continue working even if Like or Mute node labels change.
- **2× speed hold cancels early**: Touching the phone screen or switching away from Instagram automatically releases the 2× press-and-hold gesture to avoid interfering with other apps.
