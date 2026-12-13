# LAZY RAM SOLUTIONS — Reel Remote (Windows Desktop)

Compact `260px` dark-glass always-on-top Windows remote with local-LAN WebSocket server, 6-digit pairing authentication, system tray, keyboard shortcuts, and connection settings.

See the root [README.md](../README.md), [PROTOCOL.md](../PROTOCOL.md), and [TROUBLESHOOTING.md](../TROUBLESHOOTING.md) for full cross-device setup and troubleshooting.

## Quick Run
From the repository root:
```powershell
.\reel_remote_phase1\.venv\Scripts\python.exe .\reel_remote_phase1\main.py
```

Or from this directory:
```powershell
py -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe main.py
```

## Run Automated Tests
```powershell
.\.venv\Scripts\python.exe -m unittest discover -s tests -v
```
