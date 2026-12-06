#!/usr/bin/env python3
"""
NOVAPAD Windows Companion Server
Listens for Android NovaPad controller inputs via TCP (port 19750) and UDP (port 19751),
translates inputs to Windows keys/mouse using SendInput API, and renders a live gaming HUD.
"""

import socket
import struct
import threading
import time
import os
import sys
import ctypes
from ctypes import wintypes

# --- Windows SendInput Structures ---
class MOUSEINPUT(ctypes.Structure):
    _fields_ = [
        ("dx", wintypes.LONG),
        ("dy", wintypes.LONG),
        ("mouseData", wintypes.DWORD),
        ("dwFlags", wintypes.DWORD),
        ("time", wintypes.DWORD),
        ("dwExtraInfo", ctypes.c_void_p),
    ]

class KEYBDINPUT(ctypes.Structure):
    _fields_ = [
        ("wVk", wintypes.WORD),
        ("wScan", wintypes.WORD),
        ("dwFlags", wintypes.DWORD),
        ("time", wintypes.DWORD),
        ("dwExtraInfo", ctypes.c_void_p),
    ]

class HARDWAREINPUT(ctypes.Structure):
    _fields_ = [
        ("uMsg", wintypes.DWORD),
        ("wParamL", wintypes.WORD),
        ("wParamH", wintypes.WORD),
    ]

class INPUT_UNION(ctypes.Union):
    _fields_ = [
        ("mi", MOUSEINPUT),
        ("ki", KEYBDINPUT),
        ("hi", HARDWAREINPUT),
    ]

class INPUT(ctypes.Structure):
    _fields_ = [
        ("type", wintypes.DWORD),
        ("u", INPUT_UNION),
    ]

INPUT_MOUSE = 0
INPUT_KEYBOARD = 1

MOUSEEVENTF_MOVE = 0x0001
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004
MOUSEEVENTF_RIGHTDOWN = 0x0008
MOUSEEVENTF_RIGHTUP = 0x0010
MOUSEEVENTF_MIDDLEDOWN = 0x0020
MOUSEEVENTF_MIDDLEUP = 0x0040
MOUSEEVENTF_WHEEL = 0x0800

KEYEVENTF_KEYUP = 0x0002

# Virtual key codes
VK_W = 0x57
VK_A = 0x41
VK_S = 0x53
VK_D = 0x44
VK_SPACE = 0x20
VK_SHIFT = 0x10
VK_CONTROL = 0x11
VK_UP = 0x26
VK_DOWN = 0x28
VK_LEFT = 0x25
VK_RIGHT = 0x27
VK_RETURN = 0x0D
VK_ESCAPE = 0x1B
VK_TAB = 0x09
VK_E = 0x45
VK_R = 0x52

SendInput = ctypes.windll.user32.SendInput
SendInput.argtypes = [wintypes.UINT, ctypes.POINTER(INPUT), ctypes.c_int]
SendInput.restype = wintypes.UINT

held_keys = set()
held_mouse_buttons = set()

def send_key(vk, pressed):
    if pressed:
        if vk not in held_keys:
            held_keys.add(vk)
            inp = INPUT(type=INPUT_KEYBOARD)
            inp.u.ki.wVk = vk
            inp.u.ki.dwFlags = 0
            SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))
    else:
        if vk in held_keys:
            held_keys.discard(vk)
            inp = INPUT(type=INPUT_KEYBOARD)
            inp.u.ki.wVk = vk
            inp.u.ki.dwFlags = KEYEVENTF_KEYUP
            SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))

def send_mouse_move(dx, dy):
    if dx == 0 and dy == 0:
        return
    inp = INPUT(type=INPUT_MOUSE)
    inp.u.mi.dx = int(dx)
    inp.u.mi.dy = int(dy)
    inp.u.mi.dwFlags = MOUSEEVENTF_MOVE
    SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))

def send_mouse_btn(flag, btn_id, pressed):
    if pressed:
        if btn_id not in held_mouse_buttons:
            held_mouse_buttons.add(btn_id)
            inp = INPUT(type=INPUT_MOUSE)
            inp.u.mi.dwFlags = flag
            SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))
    else:
        if btn_id in held_mouse_buttons:
            held_mouse_buttons.discard(btn_id)
            inp = INPUT(type=INPUT_MOUSE)
            inp.u.mi.dwFlags = flag << 1
            SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))

def release_all():
    for vk in list(held_keys):
        send_key(vk, False)
    if 1 in held_mouse_buttons:
        send_mouse_btn(MOUSEEVENTF_LEFTDOWN, 1, False)
    if 2 in held_mouse_buttons:
        send_mouse_btn(MOUSEEVENTF_RIGHTDOWN, 2, False)

# --- Protocol Constants ---
MAGIC = 0x4E  # 'N'
VERSION = 0x01

DISCOVERY_PING = 0x01
DISCOVERY_PONG = 0x02
PAIR_REQUEST = 0x10
PAIR_CHALLENGE = 0x11
PAIR_RESPONSE = 0x12
PAIR_ACK = 0x13
PAIR_REJECT = 0x14
SESSION_START = 0x20
SESSION_ACK = 0x21
SESSION_END = 0x22
HEARTBEAT = 0x30
HEARTBEAT_ACK = 0x31
INPUT_STATE = 0x50

PORT_TCP = 19750
PORT_UDP = 19751
PORT_DISCOVERY = 19752

CURRENT_PIN = "123456"
session_token = os.urandom(32)
connected_client = None
last_input_time = time.time()
packet_count = 0

def get_local_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(('8.8.8.8', 1))
        ip = s.getsockname()[0]
    except Exception:
        ip = '127.0.0.1'
    finally:
        s.close()
    return ip

def discovery_listener():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(('', PORT_DISCOVERY))
    while True:
        try:
            data, addr = sock.recvfrom(256)
            if len(data) >= 4 and data[0] == MAGIC and data[1] == VERSION and data[2] == DISCOVERY_PING:
                pc_name = socket.gethostname().encode('utf-8')[:64]
                resp = bytearray([MAGIC, VERSION, DISCOVERY_PONG, 0])
                resp.append(len(pc_name))
                resp.extend(pc_name)
                resp.extend(struct.pack('<H', PORT_TCP))
                resp.append(1)  # session available
                sock.sendto(resp, addr)
        except Exception:
            pass

def udp_input_listener():
    global last_input_time, packet_count
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(('', PORT_UDP))
    sock.settimeout(0.5)

    last_print = time.time()
    last_rate_time = time.time()
    rate_counter = 0
    hz = 0

    while True:
        try:
            data, addr = sock.recvfrom(128)
            if len(data) == 48 and data[0] == MAGIC and data[1] == VERSION and data[2] == INPUT_STATE:
                last_input_time = time.time()
                packet_count += 1
                rate_counter += 1

                # Unpack 48-byte InputState
                # Offset:
                # 4: uint32 sequence
                # 8: int64 timestamp
                # 16: uint32 token_hash
                # 20: uint8 mode
                # 21: uint8 btn_low
                # 22: uint8 btn_high
                # 23: uint8 reserved
                # 24: int16 left_x, 26: int16 left_y
                # 28: int16 right_x, 30: int16 right_y
                # 32: uint8 left_trigger, 33: uint8 right_trigger
                # 34: int16 gyro_x, 36: int16 gyro_y, 38: int16 gyro_z
                # 40: int16 mouse_dx, 42: int16 mouse_dy
                # 44: uint8 mouse_btns, 45: int8 scroll
                fields = struct.unpack('<4sIQIBBBxhhhhBBhhhhhBbH', data)
                seq = fields[1]
                mode = fields[4]
                btn_low = fields[5]
                btn_high = fields[6]
                lx, ly = fields[7], fields[8]
                rx, ry = fields[9], fields[10]
                lt, rt = fields[11], fields[12]
                gx, gy, gz = fields[13], fields[14], fields[15]
                mdx, mdy = fields[16], fields[17]
                m_btns, scroll = fields[18], fields[19]

                # Button flags:
                btn_a = bool(btn_low & 0x01)
                btn_b = bool(btn_low & 0x02)
                btn_x = bool(btn_low & 0x04)
                btn_y = bool(btn_low & 0x08)
                btn_l1 = bool(btn_low & 0x10)
                btn_r1 = bool(btn_low & 0x20)
                btn_start = bool(btn_low & 0x40)
                btn_select = bool(btn_low & 0x80)

                d_up = bool(btn_high & 0x01)
                d_down = bool(btn_high & 0x02)
                d_left = bool(btn_high & 0x04)
                d_right = bool(btn_high & 0x08)

                # Send Windows Inputs based on mode:
                if mode == 0 or mode == 3:  # Gamepad / Custom
                    send_key(VK_W, ly > 12000)
                    send_key(VK_S, ly < -12000)
                    send_key(VK_A, lx < -12000)
                    send_key(VK_D, lx > 12000)
                    send_key(VK_SPACE, btn_a)
                    send_key(VK_E, btn_x)
                    send_key(VK_R, btn_y)
                    send_key(VK_ESCAPE, btn_select)
                    send_key(VK_TAB, btn_start)
                    send_key(VK_UP, d_up)
                    send_key(VK_DOWN, d_down)
                    send_key(VK_LEFT, d_left)
                    send_key(VK_RIGHT, d_right)
                elif mode == 1:  # Racing Mode (gyro steering)
                    send_key(VK_RIGHT, gx > 4000)
                    send_key(VK_LEFT, gx < -4000)
                    send_key(VK_UP, rt > 40 or btn_a)
                    send_key(VK_DOWN, lt > 40 or btn_x)
                    send_key(VK_SPACE, btn_x)
                elif mode == 2:  # Keyboard & Mouse
                    send_key(VK_W, btn_a)
                    send_key(VK_A, btn_b)
                    send_key(VK_S, btn_x)
                    send_key(VK_D, btn_y)
                    send_key(VK_SPACE, btn_start)
                    send_key(VK_SHIFT, btn_r1)
                    send_key(VK_CONTROL, btn_l1)
                    send_key(VK_E, btn_select)
                    send_key(VK_R, d_up)
                    send_key(VK_TAB, d_right)
                    send_key(VK_ESCAPE, d_left)

                    if mdx != 0 or mdy != 0:
                        send_mouse_move(mdx, mdy)
                    send_mouse_btn(MOUSEEVENTF_LEFTDOWN, 1, bool(m_btns & 0x01))
                    send_mouse_btn(MOUSEEVENTF_RIGHTDOWN, 2, bool(m_btns & 0x02))

                now = time.time()
                if now - last_rate_time >= 1.0:
                    hz = rate_counter / (now - last_rate_time)
                    rate_counter = 0
                    last_rate_time = now

                if now - last_print >= 0.15:
                    last_print = now
                    active_btns = []
                    if btn_a: active_btns.append("A")
                    if btn_b: active_btns.append("B")
                    if btn_x: active_btns.append("X")
                    if btn_y: active_btns.append("Y")
                    if btn_l1: active_btns.append("L1")
                    if btn_r1: active_btns.append("R1")
                    if btn_start: active_btns.append("START")
                    if btn_select: active_btns.append("SELECT")
                    if d_up: active_btns.append("▲")
                    if d_down: active_btns.append("▼")
                    if d_left: active_btns.append("◀")
                    if d_right: active_btns.append("▶")
                    btn_str = " ".join(active_btns) if active_btns else "None"

                    mode_names = ["GAMEPAD", "RACING", "KEYBOARD", "CUSTOM"]
                    m_name = mode_names[mode] if mode < len(mode_names) else f"MODE_{mode}"

                    sys.stdout.write(
                        f"\r\033[K🎮 [{m_name}] {hz:5.1f} Hz | L:({lx:+6d},{ly:+6d}) R:({rx:+6d},{ry:+6d}) | LT:{lt:3d} RT:{rt:3d} | GyroX:{gx:+6d} | Btns:[{btn_str}]"
                    )
                    sys.stdout.flush()

        except socket.timeout:
            if time.time() - last_input_time > 1.5:
                release_all()
        except Exception:
            pass

def tcp_server():
    global connected_client, session_token
    server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    server.bind(('0.0.0.0', PORT_TCP))
    server.listen(2)

    while True:
        client, addr = server.accept()
        connected_client = client
        print(f"\n[+] Incoming connection from {addr[0]}:{addr[1]}")

        try:
            while True:
                data = client.recv(256)
                if not data:
                    break

                if len(data) >= 4 and data[0] == MAGIC and data[1] == VERSION:
                    pkt_type = data[2]

                    if pkt_type == PAIR_REQUEST:
                        # Send Challenge with PIN
                        challenge_nonce = os.urandom(16)
                        resp = bytearray([MAGIC, VERSION, PAIR_CHALLENGE, 0])
                        resp.extend(challenge_nonce)
                        resp.append(0)  # Hint: PC displays PIN
                        resp.extend(CURRENT_PIN.encode('ascii'))
                        client.sendall(resp)
                        print(f"[*] Pairing requested. Enter PIN: {CURRENT_PIN} on phone.")

                    elif pkt_type == PAIR_RESPONSE:
                        # Send Pair ACK
                        resp = bytearray([MAGIC, VERSION, PAIR_ACK, 0])
                        resp.extend(session_token)
                        expiry = int(time.time() * 1000) + 86400000
                        resp.extend(struct.pack('<Q', expiry))
                        client.sendall(resp)
                        print("[+] Paired successfully! Session token granted.")

                    elif pkt_type == SESSION_START:
                        resp = bytearray([MAGIC, VERSION, SESSION_ACK, 0])
                        resp.extend(struct.pack('<H', PORT_UDP))
                        resp.extend(struct.pack('<q', int(time.time() * 1000)))
                        resp.append(10)  # 100 Hz
                        client.sendall(resp)
                        print("[+] Session started! Streaming inputs on UDP port 19751...")

                    elif pkt_type == HEARTBEAT:
                        hb_fields = struct.unpack('<4sQi', data[:16])
                        resp = bytearray([MAGIC, VERSION, HEARTBEAT_ACK, 0])
                        resp.extend(struct.pack('<Qi', hb_fields[1], hb_fields[2]))
                        client.sendall(resp)

                    elif pkt_type == SESSION_END:
                        release_all()
                        print("\n[-] Session ended by user.")
        except Exception as e:
            pass
        finally:
            release_all()
            connected_client = None
            print("\n[-] Client disconnected. Inputs safely released.")

if __name__ == '__main__':
    local_ip = get_local_ip()
    print("=" * 68)
    print("       N O V A P A D   W I N D O W S   C O M P A N I O N       ")
    print("=" * 68)
    print(f"  Local Network IP : {local_ip}")
    print(f"  TCP Control Port : {PORT_TCP}")
    print(f"  UDP Input Port   : {PORT_UDP}")
    print(f"  Security PIN     : {CURRENT_PIN}")
    print("=" * 68)
    print(f"  Enter '{local_ip}' and PIN '{CURRENT_PIN}' in NovaPad Android app.")
    print("=" * 68)

    t_disc = threading.Thread(target=discovery_listener, daemon=True)
    t_udp = threading.Thread(target=udp_input_listener, daemon=True)
    t_tcp = threading.Thread(target=tcp_server, daemon=True)

    t_disc.start()
    t_udp.start()
    t_tcp.start()

    try:
        while True:
            time.sleep(1)
    except KeyboardInterrupt:
        release_all()
        print("\nCompanion stopped.")
