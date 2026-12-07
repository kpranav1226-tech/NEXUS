"""
NEXUS Host Companion (Windows)
Provides authenticated true screen-center cursor recentering for NEXUS Air Mouse.
"""

import argparse
import ctypes
from ctypes import wintypes
import hmac
import json
import os
import secrets
import socket
import threading

DEFAULT_PORT = 51724
CONFIG_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "companion_config.json")


class MONITORINFO(ctypes.Structure):
    _fields_ = [
        ("cbSize", wintypes.DWORD),
        ("rcMonitor", wintypes.RECT),
        ("rcWork", wintypes.RECT),
        ("dwFlags", wintypes.DWORD),
    ]


def get_active_display_bounds():
    user32 = ctypes.windll.user32
    try:
        user32.SetProcessDPIAware()
    except Exception:
        pass

    pt = wintypes.POINT()
    if user32.GetCursorPos(ctypes.byref(pt)):
        # MONITOR_DEFAULTTONEAREST = 2
        hmon = user32.MonitorFromPoint(pt, 2)
        mi = MONITORINFO()
        mi.cbSize = ctypes.sizeof(MONITORINFO)
        if hmon and user32.GetMonitorInfoW(hmon, ctypes.byref(mi)):
            r = mi.rcMonitor
            return r.left, r.top, r.right, r.bottom

    w = user32.GetSystemMetrics(0)
    h = user32.GetSystemMetrics(1)
    return 0, 0, w, h


def recenter_system_cursor():
    left, top, right, bottom = get_active_display_bounds()
    cx = (left + right) // 2
    cy = (top + bottom) // 2
    ok = bool(ctypes.windll.user32.SetCursorPos(cx, cy))
    return {
        "ok": ok,
        "x": cx,
        "y": cy,
        "width": right - left,
        "height": bottom - top,
        "host": socket.gethostname(),
    }


def load_or_create_token(override_token: str | None) -> str:
    if override_token:
        return override_token
    if os.path.exists(CONFIG_PATH):
        try:
            with open(CONFIG_PATH, "r", encoding="utf-8") as f:
                tok = json.load(f).get("token", "")
                if tok:
                    return str(tok)
        except Exception:
            pass
    tok = f"{secrets.randbelow(900000) + 100000}"
    try:
        with open(CONFIG_PATH, "w", encoding="utf-8") as f:
            json.dump({"token": tok}, f, indent=2)
    except Exception:
        pass
    return tok


def get_local_ip() -> str:
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        return "127.0.0.1"


def handle_client(conn: socket.socket, addr, expected_token: str):
    try:
        conn.settimeout(3.0)
        raw = b""
        while b"\n" not in raw and len(raw) < 4096:
            chunk = conn.recv(1024)
            if not chunk:
                break
            raw += chunk

        line = raw.decode("utf-8", errors="ignore").strip()
        if not line:
            return
        req = json.loads(line)
        token = str(req.get("token", ""))
        if not hmac.compare_digest(token, expected_token):
            resp = {"ok": False, "error": "Invalid auth token"}
        else:
            cmd = req.get("cmd", "")
            if cmd == "STATUS":
                left, top, right, bottom = get_active_display_bounds()
                resp = {
                    "ok": True,
                    "host": socket.gethostname(),
                    "width": right - left,
                    "height": bottom - top,
                }
            elif cmd == "RECENTER_CURSOR":
                resp = recenter_system_cursor()
            else:
                resp = {"ok": False, "error": f"Unknown command: {cmd}"}

        conn.sendall((json.dumps(resp) + "\n").encode("utf-8"))
    except Exception as exc:
        try:
            conn.sendall((json.dumps({"ok": False, "error": str(exc)}) + "\n").encode("utf-8"))
        except Exception:
            pass
    finally:
        conn.close()


def main():
    parser = argparse.ArgumentParser(description="NEXUS Host Companion")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT)
    parser.add_argument("--token", type=str, default=None)
    args = parser.parse_args()

    token = load_or_create_token(args.token)
    ip = get_local_ip()

    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind(("0.0.0.0", args.port))
    srv.listen(8)

    print("==========================================")
    print("  NEXUS Host Companion Running")
    print(f"  PC Name : {socket.gethostname()}")
    print(f"  IP      : {ip}")
    print(f"  Port    : {args.port}")
    print(f"  Token   : {token}")
    print("==========================================")

    while True:
        conn, addr = srv.accept()
        threading.Thread(target=handle_client, args=(conn, addr, token), daemon=True).start()


if __name__ == "__main__":
    main()
