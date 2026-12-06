package com.novapad.bthid.bluetooth

/**
 * Standard USB/Bluetooth HID Report Descriptors.
 *
 * GAMEPAD_PS5_DESCRIPTOR (9 bytes, reportId = 0):
 *   Byte 0: Buttons 1..8   (Square, Cross, Circle, Triangle, L1, R1, L2_btn, R2_btn)
 *   Byte 1: Buttons 9..14  (Create, Options, L3, R3, PS, Touchpad) + 2 bits padding
 *   Byte 2: Hat Switch D-Pad (bits 0..3: 0..7 directions, 8 = centered) + 4 bits padding
 *   Byte 3: Left Stick X   (0..255, center = 128) [X]
 *   Byte 4: Left Stick Y   (0..255, center = 128) [Y]
 *   Byte 5: Right Stick X  (0..255, center = 128) [Z]
 *   Byte 6: Right Stick Y  (0..255, center = 128) [Rz]
 *   Byte 7: Left Trigger   (0..255)               [Rx]
 *   Byte 8: Right Trigger  (0..255)               [Ry]
 *
 * MOUSE_AND_KEYBOARD_DESCRIPTOR:
 *   Composite device with Report ID 1 (Mouse, 4 bytes) and Report ID 2 (Keyboard, 8 bytes).
 */
object HidDescriptors {
    const val GAMEPAD_REPORT_ID = 0
    const val MOUSE_REPORT_ID = 1
    const val KEYBOARD_REPORT_ID = 2

    val GAMEPAD_PS5_DESCRIPTOR = byteArrayOf(
        0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
        0x09.toByte(), 0x05.toByte(), // Usage (Game Pad)
        0xA1.toByte(), 0x01.toByte(), // Collection (Application)

        // 14 Buttons (Bits 0..13) + 2 Padding Bits = 2 Bytes
        0x05.toByte(), 0x09.toByte(), //   Usage Page (Button)
        0x19.toByte(), 0x01.toByte(), //   Usage Minimum (Button 1)
        0x29.toByte(), 0x0E.toByte(), //   Usage Maximum (Button 14)
        0x15.toByte(), 0x00.toByte(), //   Logical Minimum (0)
        0x25.toByte(), 0x01.toByte(), //   Logical Maximum (1)
        0x75.toByte(), 0x01.toByte(), //   Report Size (1)
        0x95.toByte(), 0x0E.toByte(), //   Report Count (14)
        0x81.toByte(), 0x02.toByte(), //   Input (Data, Variable, Absolute)
        0x75.toByte(), 0x01.toByte(), //   Report Size (1)
        0x95.toByte(), 0x02.toByte(), //   Report Count (2)
        0x81.toByte(), 0x03.toByte(), //   Input (Constant) - 2 bit padding

        // Hat Switch / D-Pad (4 bits) + 4 Padding Bits = 1 Byte
        0x05.toByte(), 0x01.toByte(), //   Usage Page (Generic Desktop)
        0x09.toByte(), 0x39.toByte(), //   Usage (Hat switch)
        0x15.toByte(), 0x00.toByte(), //   Logical Minimum (0)
        0x25.toByte(), 0x07.toByte(), //   Logical Maximum (7)
        0x35.toByte(), 0x00.toByte(), //   Physical Minimum (0)
        0x46.toByte(), 0x3B.toByte(), 0x01.toByte(), // Physical Maximum (315)
        0x65.toByte(), 0x14.toByte(), //   Unit (Degrees)
        0x75.toByte(), 0x04.toByte(), //   Report Size (4)
        0x95.toByte(), 0x01.toByte(), //   Report Count (1)
        0x81.toByte(), 0x42.toByte(), //   Input (Data, Var, Abs, Null State)
        0x75.toByte(), 0x04.toByte(), //   Report Size (4)
        0x95.toByte(), 0x01.toByte(), //   Report Count (1)
        0x81.toByte(), 0x03.toByte(), //   Input (Constant) - 4 bit padding

        // Left & Right Analog Sticks: X, Y, Z, Rz (0..255, center = 128)
        0x05.toByte(), 0x01.toByte(), //   Usage Page (Generic Desktop)
        0x09.toByte(), 0x30.toByte(), //   Usage (X)  - Left Stick X
        0x09.toByte(), 0x31.toByte(), //   Usage (Y)  - Left Stick Y
        0x09.toByte(), 0x32.toByte(), //   Usage (Z)  - Right Stick X
        0x09.toByte(), 0x35.toByte(), //   Usage (Rz) - Right Stick Y
        0x15.toByte(), 0x00.toByte(), //   Logical Minimum (0)
        0x26.toByte(), 0xFF.toByte(), 0x00.toByte(), // Logical Maximum (255)
        0x75.toByte(), 0x08.toByte(), //   Report Size (8)
        0x95.toByte(), 0x04.toByte(), //   Report Count (4)
        0x81.toByte(), 0x02.toByte(), //   Input (Data, Variable, Absolute)

        // Analog Triggers: Rx (L2), Ry (R2) (0..255)
        0x09.toByte(), 0x33.toByte(), //   Usage (Rx) - L2 Trigger
        0x09.toByte(), 0x34.toByte(), //   Usage (Ry) - R2 Trigger
        0x15.toByte(), 0x00.toByte(), //   Logical Minimum (0)
        0x26.toByte(), 0xFF.toByte(), 0x00.toByte(), // Logical Maximum (255)
        0x75.toByte(), 0x08.toByte(), //   Report Size (8)
        0x95.toByte(), 0x02.toByte(), //   Report Count (2)
        0x81.toByte(), 0x02.toByte(), //   Input (Data, Variable, Absolute)

        0xC0.toByte()                 // End Collection (Application)
    )

    val MOUSE_AND_KEYBOARD_DESCRIPTOR = byteArrayOf(
        // ── Mouse (Report ID 1) ───────────────────────────────────────────
        0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
        0x09.toByte(), 0x02.toByte(), // Usage (Mouse)
        0xA1.toByte(), 0x01.toByte(), // Collection (Application)
        0x85.toByte(), 0x01.toByte(), //   Report ID (1)
        0x09.toByte(), 0x01.toByte(), //   Usage (Pointer)
        0xA1.toByte(), 0x00.toByte(), //   Collection (Physical)
        0x05.toByte(), 0x09.toByte(), //     Usage Page (Button)
        0x19.toByte(), 0x01.toByte(), //     Usage Minimum (Button 1)
        0x29.toByte(), 0x03.toByte(), //     Usage Maximum (Button 3)
        0x15.toByte(), 0x00.toByte(), //     Logical Minimum (0)
        0x25.toByte(), 0x01.toByte(), //     Logical Maximum (1)
        0x95.toByte(), 0x03.toByte(), //     Report Count (3)
        0x75.toByte(), 0x01.toByte(), //     Report Size (1)
        0x81.toByte(), 0x02.toByte(), //     Input (Data, Variable, Absolute)
        0x95.toByte(), 0x01.toByte(), //     Report Count (1)
        0x75.toByte(), 0x05.toByte(), //     Report Size (5)
        0x81.toByte(), 0x03.toByte(), //     Input (Constant) - 5 bit padding
        0x05.toByte(), 0x01.toByte(), //     Usage Page (Generic Desktop)
        0x09.toByte(), 0x30.toByte(), //     Usage (X)
        0x09.toByte(), 0x31.toByte(), //     Usage (Y)
        0x09.toByte(), 0x38.toByte(), //     Usage (Wheel)
        0x15.toByte(), 0x81.toByte(), //     Logical Minimum (-127)
        0x25.toByte(), 0x7F.toByte(), //     Logical Maximum (127)
        0x75.toByte(), 0x08.toByte(), //     Report Size (8)
        0x95.toByte(), 0x03.toByte(), //     Report Count (3)
        0x81.toByte(), 0x06.toByte(), //     Input (Data, Variable, Relative)
        0xC0.toByte(),                //   End Collection (Physical)
        0xC0.toByte(),                // End Collection (Application)

        // ── Keyboard (Report ID 2) ────────────────────────────────────────
        0x05.toByte(), 0x01.toByte(), // Usage Page (Generic Desktop)
        0x09.toByte(), 0x06.toByte(), // Usage (Keyboard)
        0xA1.toByte(), 0x01.toByte(), // Collection (Application)
        0x85.toByte(), 0x02.toByte(), //   Report ID (2)
        0x05.toByte(), 0x07.toByte(), //   Usage Page (Keyboard/Keypad)
        0x19.toByte(), 0xE0.toByte(), //   Usage Minimum (Left Control)
        0x29.toByte(), 0xE7.toByte(), //   Usage Maximum (Right GUI)
        0x15.toByte(), 0x00.toByte(), //   Logical Minimum (0)
        0x25.toByte(), 0x01.toByte(), //   Logical Maximum (1)
        0x75.toByte(), 0x01.toByte(), //   Report Size (1)
        0x95.toByte(), 0x08.toByte(), //   Report Count (8)
        0x81.toByte(), 0x02.toByte(), //   Input (Data, Variable, Absolute) - Modifier byte
        0x95.toByte(), 0x01.toByte(), //   Report Count (1)
        0x75.toByte(), 0x08.toByte(), //   Report Size (8)
        0x81.toByte(), 0x03.toByte(), //   Input (Constant, Variable, Absolute) - Reserved byte
        0x95.toByte(), 0x06.toByte(), //   Report Count (6)
        0x75.toByte(), 0x08.toByte(), //   Report Size (8)
        0x15.toByte(), 0x00.toByte(), //   Logical Minimum (0)
        0x25.toByte(), 0x65.toByte(), //   Logical Maximum (101)
        0x05.toByte(), 0x07.toByte(), //   Usage Page (Keyboard/Keypad)
        0x19.toByte(), 0x00.toByte(), //   Usage Minimum (0)
        0x29.toByte(), 0x65.toByte(), //   Usage Maximum (101)
        0x81.toByte(), 0x00.toByte(), //   Input (Data, Array) - 6 key slots
        0xC0.toByte()                 // End Collection (Application)
    )
}
