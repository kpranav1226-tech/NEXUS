# NOVAPAD Communication Protocol Specification v1.0

## Overview

NOVAPAD uses a dual-channel communication model:
- **TCP** — Reliable channel for pairing, session management, configuration, and control messages.
- **UDP** — Low-latency channel for high-frequency controller input updates.

Both channels operate over the local network (Wi-Fi or USB tethering).

## Port Assignments

| Channel | Port  | Purpose                    |
|---------|-------|----------------------------|
| TCP     | 19750 | Control & pairing          |
| UDP     | 19751 | Input data stream          |
| UDP     | 19752 | Discovery broadcast (optional) |

## Byte Order

All multi-byte values use **little-endian** byte order.

## Packet Structure

### Common Header (4 bytes)

```
Offset  Size  Field
0       1     Magic byte (0x4E = 'N' for NovaPad)
1       1     Protocol version (0x01)
2       1     Packet type (see table below)
3       1     Flags
```

### Packet Types

| Value | Name               | Channel | Direction      |
|-------|--------------------|---------|----------------|
| 0x01  | DISCOVERY_PING     | UDP     | Android → PC   |
| 0x02  | DISCOVERY_PONG     | UDP     | PC → Android   |
| 0x10  | PAIR_REQUEST       | TCP     | Android → PC   |
| 0x11  | PAIR_CHALLENGE     | TCP     | PC → Android   |
| 0x12  | PAIR_RESPONSE      | TCP     | Android → PC   |
| 0x13  | PAIR_ACK           | TCP     | PC → Android   |
| 0x14  | PAIR_REJECT        | TCP     | PC → Android   |
| 0x20  | SESSION_START      | TCP     | Android → PC   |
| 0x21  | SESSION_ACK        | TCP     | PC → Android   |
| 0x22  | SESSION_END        | TCP     | Either         |
| 0x30  | HEARTBEAT          | TCP     | Either         |
| 0x31  | HEARTBEAT_ACK      | TCP     | Either         |
| 0x40  | CONFIG_SYNC        | TCP     | Either         |
| 0x41  | CONFIG_ACK         | TCP     | Either         |
| 0x50  | INPUT_STATE        | UDP     | Android → PC   |
| 0x51  | INPUT_ACK          | UDP     | PC → Android   |
| 0x60  | MODE_CHANGE        | TCP     | Android → PC   |
| 0x61  | MODE_ACK           | TCP     | PC → Android   |

### Flags

| Bit | Meaning            |
|-----|--------------------|
| 0   | Requires ACK       |
| 1   | Encrypted          |
| 2   | Compressed         |
| 3-7 | Reserved           |

## Discovery Protocol

### DISCOVERY_PING (0x01)
Broadcast on UDP port 19752 to find Windows companions on the LAN.

```
Header (4 bytes)
+ Device name length (1 byte)
+ Device name (UTF-8, up to 64 bytes)
+ Android API level (1 byte)
```

### DISCOVERY_PONG (0x02)
Unicast response to the sender.

```
Header (4 bytes)
+ PC name length (1 byte)
+ PC name (UTF-8, up to 64 bytes)
+ TCP port (2 bytes, little-endian)
+ Session available (1 byte, 0 or 1)
```

## Pairing Protocol

### PAIR_REQUEST (0x10)
```
Header (4 bytes)
+ Device ID (16 bytes, UUID)
+ Device name length (1 byte)
+ Device name (UTF-8, up to 64 bytes)
+ App version (2 bytes: major, minor)
```

### PAIR_CHALLENGE (0x11)
```
Header (4 bytes)
+ Challenge nonce (16 bytes, random)
+ PIN display hint (1 byte): 0=show on PC, 1=show on phone
+ PIN (6 bytes, ASCII digits) — only sent if hint=0 (PC displays PIN)
```

### PAIR_RESPONSE (0x12)
```
Header (4 bytes)
+ Challenge nonce (16 bytes, echoed)
+ PIN (6 bytes, ASCII digits) — user-entered PIN
+ HMAC-SHA256 of (nonce + PIN) using a derived key (32 bytes)
```

### PAIR_ACK (0x13)
```
Header (4 bytes)
+ Session token (32 bytes, random)
+ Token expiry (8 bytes, Unix timestamp ms)
```

### PAIR_REJECT (0x14)
```
Header (4 bytes)
+ Reason code (1 byte): 0=wrong PIN, 1=already paired, 2=rejected by user
```

## Session Management

### SESSION_START (0x20)
```
Header (4 bytes)
+ Session token (32 bytes)
+ Controller mode (1 byte): 0=gamepad, 1=racing, 2=keyboard/mouse, 3=custom
+ UDP port hint (2 bytes)
```

### SESSION_ACK (0x21)
```
Header (4 bytes)
+ UDP input port (2 bytes)
+ Server timestamp (8 bytes, Unix ms)
+ Max input rate (1 byte, updates per 10ms, e.g. 12 = 120Hz)
```

### SESSION_END (0x22)
```
Header (4 bytes)
+ Reason (1 byte): 0=user, 1=timeout, 2=error
```

## Heartbeat

### HEARTBEAT (0x30) / HEARTBEAT_ACK (0x31)
```
Header (4 bytes)
+ Timestamp (8 bytes, Unix ms)
+ Sequence (4 bytes)
```

Heartbeats sent every 500ms. If 3 consecutive heartbeats are missed (1500ms), consider the connection lost.

## Input State Packet (0x50)

This is the high-frequency packet sent over UDP at 60-120 Hz.

### Binary Layout (fixed 48 bytes)

```
Offset  Size  Field                    Range / Notes
0       4     Header                   Magic + Version + Type + Flags
4       4     Sequence number          uint32, monotonically increasing
8       8     Timestamp                int64, Unix microseconds
16      4     Session token hash       First 4 bytes of session token (quick validation)
20      1     Controller mode          0=gamepad, 1=racing, 2=kb+mouse, 3=custom
21      1     Button bitfield low      A=0, B=1, X=2, Y=3, L1=4, R1=5, Start=6, Select=7
22      1     Button bitfield high     DUp=0, DDown=1, DLeft=2, DRight=3, L3=4, R3=5
23      1     Reserved
24      2     Left stick X             int16 (-32767 to 32767)
26      2     Left stick Y             int16 (-32767 to 32767)
28      2     Right stick X            int16 (-32767 to 32767)
30      2     Right stick Y            int16 (-32767 to 32767)
32      1     Left trigger             uint8 (0-255)
33      1     Right trigger            uint8 (0-255)
34      2     Gyro X (steering)        int16 (-32767 to 32767)
36      2     Gyro Y (tilt)            int16 (-32767 to 32767)
38      2     Gyro Z (roll)            int16 (-32767 to 32767)
40      2     Mouse delta X            int16 (pixels)
42      2     Mouse delta Y            int16 (pixels)
44      1     Mouse buttons            bit0=left, bit1=right, bit2=middle
45      1     Scroll delta             int8
46      2     Checksum                 CRC-16 of bytes 0-45
```

**Total: 48 bytes per packet** at 120 Hz = ~5.6 KB/s — extremely lightweight.

### Keyboard Mode Extension

When in keyboard/mouse mode (mode=2), the button bitfields are reinterpreted:

```
Byte 21 bits: W=0, A=1, S=2, D=3, Space=4, Shift=5, Ctrl=6, E=7
Byte 22 bits: R=0, Tab=1, Escape=2, Q=3, F=4, G=5, 1=6, 2=7
```

Additional keys beyond these use a supplementary TCP-based key event message.

## Input ACK (0x51)

Optional, sent every N packets or on request:
```
Header (4 bytes)
+ Last received sequence (4 bytes)
+ Server timestamp (8 bytes, Unix ms)
```

Used for latency measurement: `latency = (now - packet_timestamp) / 2` approximately.

## Mode Change (0x60)

```
Header (4 bytes)
+ New mode (1 byte): 0=gamepad, 1=racing, 2=kb+mouse, 3=custom
+ Profile ID (4 bytes, 0 = default)
```

## Security Notes

- MVP uses PIN-based pairing with HMAC validation.
- Session tokens should be regenerated on each new session.
- The 4-byte token hash in input packets is for quick validation, not security.
- Full encrypted transport (AES-GCM over the UDP channel) is a post-MVP goal.
- All communication is local-network only.

## Connection State Machine

```
DISCONNECTED
  → DISCOVERING (sending UDP pings)
  → PAIRING (TCP handshake with PIN)
  → PAIRED (token stored)
  → SESSION_ACTIVE (input streaming)
  → DISCONNECTED (on error/timeout/user action)
```

## Input Release Safety

When the Windows companion detects connection loss (missed heartbeats), it MUST:
1. Release all currently held keyboard keys.
2. Release all mouse buttons.
3. Center all gamepad axes.
4. Release all gamepad buttons.
5. Set all triggers to 0.

This prevents stuck keys/buttons in games.
