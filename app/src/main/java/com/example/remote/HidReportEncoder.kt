package com.example.remote

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Standard USB/Bluetooth HID composite report descriptor & wire encoders for:
 * - Report ID 1: Mouse (3 buttons + relative X/Y + vertical scroll wheel)
 * - Report ID 2: Keyboard + Numpad (8 modifier bits + 6-key rollover)
 * - Report ID 3: Consumer Control (Smart TV / laptop media & navigation keys)
 * - Report ID 4: Dual-Stick Gamepad (LX, LY, RX, RY + 8-way Hat D-Pad + 12 buttons)
 */
object HidReportEncoder {
    const val REPORT_ID_MOUSE: Int = 1
    const val REPORT_ID_KEYBOARD: Int = 2
    const val REPORT_ID_CONSUMER: Int = 3
    const val REPORT_ID_GAMEPAD: Int = 4

    const val MOUSE_LEFT = 0x01
    const val MOUSE_RIGHT = 0x02
    const val MOUSE_MIDDLE = 0x04

    const val MOD_LEFT_CTRL = 0x01
    const val MOD_LEFT_SHIFT = 0x02
    const val MOD_LEFT_ALT = 0x04
    const val MOD_LEFT_META = 0x08

    const val GP_BTN_A = 1 shl 0
    const val GP_BTN_B = 1 shl 1
    const val GP_BTN_X = 1 shl 2
    const val GP_BTN_Y = 1 shl 3
    const val GP_BTN_L1 = 1 shl 4
    const val GP_BTN_R1 = 1 shl 5
    const val GP_BTN_L2 = 1 shl 6
    const val GP_BTN_R2 = 1 shl 7
    const val GP_BTN_SELECT = 1 shl 8
    const val GP_BTN_START = 1 shl 9
    const val GP_BTN_L3 = 1 shl 10
    const val GP_BTN_R3 = 1 shl 11

    // USB Consumer Control 16-bit Usages (Usage Page 0x0C)
    const val CONSUMER_POWER = 0x0030
    const val CONSUMER_MENU = 0x0040
    const val CONSUMER_CH_UP = 0x009C
    const val CONSUMER_CH_DOWN = 0x009D
    const val CONSUMER_NEXT_TRACK = 0x00B5
    const val CONSUMER_PREV_TRACK = 0x00B6
    const val CONSUMER_PLAY_PAUSE = 0x00CD
    const val CONSUMER_MUTE = 0x00E2
    const val CONSUMER_VOL_UP = 0x00E9
    const val CONSUMER_VOL_DOWN = 0x00EA
    const val CONSUMER_INPUT_SELECT = 0x0196
    const val CONSUMER_HOME = 0x0223
    const val CONSUMER_BACK = 0x0224

    // Common USB HID Keyboard / Keypad Usages (Usage Page 0x07)
    const val KEY_ENTER = 0x28
    const val KEY_ESC = 0x29
    const val KEY_BACKSPACE = 0x2A
    const val KEY_TAB = 0x2B
    const val KEY_SPACE = 0x2C
    const val KEY_CAPS_LOCK = 0x39
    const val KEY_F1 = 0x3A
    const val KEY_RIGHT = 0x4F
    const val KEY_LEFT = 0x50
    const val KEY_DOWN = 0x51
    const val KEY_UP = 0x52
    const val KEY_NUM_LOCK = 0x53
    const val KEY_KP_DIV = 0x54
    const val KEY_KP_MUL = 0x55
    const val KEY_KP_MINUS = 0x56
    const val KEY_KP_PLUS = 0x57
    const val KEY_KP_ENTER = 0x58
    const val KEY_KP_1 = 0x59
    const val KEY_KP_2 = 0x5A
    const val KEY_KP_3 = 0x5B
    const val KEY_KP_4 = 0x5C
    const val KEY_KP_5 = 0x5D
    const val KEY_KP_6 = 0x5E
    const val KEY_KP_7 = 0x5F
    const val KEY_KP_8 = 0x60
    const val KEY_KP_9 = 0x61
    const val KEY_KP_0 = 0x62
    const val KEY_KP_DOT = 0x63
    const val KEY_KP_EQUAL = 0x67

    /**
     * Composite HID descriptor combining Mouse (ID 1), Keyboard/Numpad (ID 2),
     * Consumer Control (ID 3), and Dual-Stick Gamepad (ID 4).
     */
    val COMPOSITE_DESCRIPTOR: ByteArray = intArrayOf(
        // ── Report ID 1: Mouse ──────────────────────────────────────────────
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x02,       // Usage (Mouse)
        0xA1, 0x01,       // Collection (Application)
        0x85, REPORT_ID_MOUSE,
        0x09, 0x01,       //   Usage (Pointer)
        0xA1, 0x00,       //   Collection (Physical)
        0x05, 0x09,       //     Usage Page (Buttons)
        0x19, 0x01,       //     Usage Minimum (Button 1)
        0x29, 0x03,       //     Usage Maximum (Button 3)
        0x15, 0x00,       //     Logical Minimum (0)
        0x25, 0x01,       //     Logical Maximum (1)
        0x95, 0x03,       //     Report Count (3)
        0x75, 0x01,       //     Report Size (1)
        0x81, 0x02,       //     Input (Data, Variable, Absolute)
        0x95, 0x01,       //     Report Count (1)
        0x75, 0x05,       //     Report Size (5)
        0x81, 0x03,       //     Input (Constant padding)
        0x05, 0x01,       //     Usage Page (Generic Desktop)
        0x09, 0x30,       //     Usage (X)
        0x09, 0x31,       //     Usage (Y)
        0x09, 0x38,       //     Usage (Wheel)
        0x15, 0x81,       //     Logical Minimum (-127)
        0x25, 0x7F,       //     Logical Maximum (127)
        0x75, 0x08,       //     Report Size (8)
        0x95, 0x03,       //     Report Count (3)
        0x81, 0x06,       //     Input (Data, Variable, Relative)
        0xC0,             //   End Collection
        0xC0,             // End Collection

        // ── Report ID 2: Keyboard + Numpad ──────────────────────────────────
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x06,       // Usage (Keyboard)
        0xA1, 0x01,       // Collection (Application)
        0x85, REPORT_ID_KEYBOARD,
        0x05, 0x07,       //   Usage Page (Keyboard/Keypad)
        0x19, 0xE0,       //   Usage Minimum (Left Control)
        0x29, 0xE7,       //   Usage Maximum (Right GUI)
        0x15, 0x00,       //   Logical Minimum (0)
        0x25, 0x01,       //   Logical Maximum (1)
        0x75, 0x01,       //   Report Size (1)
        0x95, 0x08,       //   Report Count (8)
        0x81, 0x02,       //   Input (Data, Variable, Absolute)
        0x95, 0x01,       //   Report Count (1)
        0x75, 0x08,       //   Report Size (8)
        0x81, 0x03,       //   Input (Constant reserved byte)
        0x95, 0x06,       //   Report Count (6)
        0x75, 0x08,       //   Report Size (8)
        0x15, 0x00,       //   Logical Minimum (0)
        0x26, 0xFF, 0x00, //   Logical Maximum (255)
        0x05, 0x07,       //   Usage Page (Keyboard/Keypad)
        0x19, 0x00,       //   Usage Minimum (0)
        0x29, 0xFF,       //   Usage Maximum (255)
        0x81, 0x00,       //   Input (Data, Array)
        0xC0,             // End Collection

        // ── Report ID 3: Consumer Control (Smart TV & Media) ────────────────
        0x05, 0x0C,       // Usage Page (Consumer)
        0x09, 0x01,       // Usage (Consumer Control)
        0xA1, 0x01,       // Collection (Application)
        0x85, REPORT_ID_CONSUMER,
        0x15, 0x00,       //   Logical Minimum (0)
        0x26, 0xFF, 0x03, //   Logical Maximum (0x03FF)
        0x19, 0x00,       //   Usage Minimum (0)
        0x2A, 0xFF, 0x03, //   Usage Maximum (0x03FF)
        0x75, 0x10,       //   Report Size (16)
        0x95, 0x01,       //   Report Count (1)
        0x81, 0x00,       //   Input (Data, Array)
        0xC0,             // End Collection

        // ── Report ID 4: Dual-Stick Gamepad ─────────────────────────────────
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x05,       // Usage (Game Pad)
        0xA1, 0x01,       // Collection (Application)
        0x85, REPORT_ID_GAMEPAD,
        0xA1, 0x00,       //   Collection (Physical)
        0x09, 0x30,       //     Usage (X - Left Stick X)
        0x09, 0x31,       //     Usage (Y - Left Stick Y)
        0x09, 0x32,       //     Usage (Z - Right Stick X)
        0x09, 0x35,       //     Usage (Rz - Right Stick Y)
        0x15, 0x81,       //     Logical Minimum (-127)
        0x25, 0x7F,       //     Logical Maximum (127)
        0x75, 0x08,       //     Report Size (8)
        0x95, 0x04,       //     Report Count (4)
        0x81, 0x02,       //     Input (Data, Variable, Absolute)
        0x09, 0x39,       //     Usage (Hat Switch)
        0x15, 0x00,       //     Logical Minimum (0)
        0x25, 0x07,       //     Logical Maximum (7)
        0x35, 0x00,       //     Physical Minimum (0)
        0x46, 0x3B, 0x01, //     Physical Maximum (315)
        0x65, 0x14,       //     Unit (Eng Rot: Angular Pos)
        0x75, 0x04,       //     Report Size (4)
        0x95, 0x01,       //     Report Count (1)
        0x81, 0x42,       //     Input (Data, Var, Abs, Null State)
        0x75, 0x04,       //     Report Size (4)
        0x95, 0x01,       //     Report Count (1)
        0x81, 0x03,       //     Input (Constant padding)
        0x05, 0x09,       //     Usage Page (Button)
        0x19, 0x01,       //     Usage Minimum (Button 1)
        0x29, 0x0C,       //     Usage Maximum (Button 12)
        0x15, 0x00,       //     Logical Minimum (0)
        0x25, 0x01,       //     Logical Maximum (1)
        0x75, 0x01,       //     Report Size (1)
        0x95, 0x0C,       //     Report Count (12)
        0x81, 0x02,       //     Input (Data, Variable, Absolute)
        0x75, 0x04,       //     Report Size (4)
        0x95, 0x01,       //     Report Count (1)
        0x81, 0x03,       //     Input (Constant padding)
        0xC0,             //   End Collection
        0xC0,             // End Collection
    ).map { it.toByte() }.toByteArray()

    fun encodeMouseReport(buttonsMask: Int, dx: Int, dy: Int, wheel: Int = 0): ByteArray = byteArrayOf(
        (buttonsMask and 0x07).toByte(),
        dx.coerceIn(-127, 127).toByte(),
        dy.coerceIn(-127, 127).toByte(),
        wheel.coerceIn(-127, 127).toByte(),
    )

    fun encodeKeyboardReport(modifiersMask: Int, keyCodes: List<Int> = emptyList()): ByteArray {
        val out = ByteArray(8)
        out[0] = (modifiersMask and 0xFF).toByte()
        out[1] = 0
        keyCodes.take(6).forEachIndexed { idx, code ->
            out[2 + idx] = (code and 0xFF).toByte()
        }
        return out
    }

    fun encodeConsumerReport(usage16: Int): ByteArray = byteArrayOf(
        (usage16 and 0xFF).toByte(),
        ((usage16 ushr 8) and 0xFF).toByte(),
    )

    /**
     * Encodes 4 analog axes [-1f..1f], hat switch (0..7 or 8 for neutral), and 12-bit buttons.
     */
    fun encodeGamepadReport(
        lx: Float,
        ly: Float,
        rx: Float,
        ry: Float,
        hat: Int = 8,
        buttonsMask: Int = 0,
    ): ByteArray {
        fun axisByte(v: Float): Byte = (v.coerceIn(-1f, 1f) * 127f).roundToInt().coerceIn(-127, 127).toByte()
        val safeHat = if (hat in 0..7) hat else 8
        val safeButtons = buttonsMask and 0x0FFF
        return byteArrayOf(
            axisByte(lx),
            axisByte(ly),
            axisByte(rx),
            axisByte(ry),
            (safeHat and 0x0F).toByte(),
            (safeButtons and 0xFF).toByte(),
            ((safeButtons ushr 8) and 0x0F).toByte(),
        )
    }

    fun applyStickDeadzone(raw: Float, deadzone: Float = 0.08f): Float {
        val clamped = raw.coerceIn(-1f, 1f)
        if (abs(clamped) < deadzone) return 0f
        val scaled = (abs(clamped) - deadzone) / (1f - deadzone)
        return if (clamped < 0f) -scaled else scaled
    }

    fun dpadToHatSwitch(up: Boolean, down: Boolean, left: Boolean, right: Boolean): Int = when {
        up && right -> 1
        right && down -> 3
        down && left -> 5
        left && up -> 7
        up -> 0
        right -> 2
        down -> 4
        left -> 6
        else -> 8
    }

    /**
     * Maps ASCII printable characters & whitespace to (hidUsageCode, modifiersMask) for US-ANSI layout.
     */
    fun charToHidKey(ch: Char): Pair<Int, Int>? = when (ch) {
        in 'a'..'z' -> (0x04 + (ch - 'a')) to 0
        in 'A'..'Z' -> (0x04 + (ch - 'A')) to MOD_LEFT_SHIFT
        in '1'..'9' -> (0x1E + (ch - '1')) to 0
        '0' -> 0x27 to 0
        '\n' -> KEY_ENTER to 0
        '\t' -> KEY_TAB to 0
        ' ' -> KEY_SPACE to 0
        '!' -> 0x1E to MOD_LEFT_SHIFT
        '@' -> 0x1F to MOD_LEFT_SHIFT
        '#' -> 0x20 to MOD_LEFT_SHIFT
        '$' -> 0x21 to MOD_LEFT_SHIFT
        '%' -> 0x22 to MOD_LEFT_SHIFT
        '^' -> 0x23 to MOD_LEFT_SHIFT
        '&' -> 0x24 to MOD_LEFT_SHIFT
        '*' -> 0x25 to MOD_LEFT_SHIFT
        '(' -> 0x26 to MOD_LEFT_SHIFT
        ')' -> 0x27 to MOD_LEFT_SHIFT
        '-' -> 0x2D to 0
        '_' -> 0x2D to MOD_LEFT_SHIFT
        '=' -> 0x2E to 0
        '+' -> 0x2E to MOD_LEFT_SHIFT
        '[' -> 0x2F to 0
        '{' -> 0x2F to MOD_LEFT_SHIFT
        ']' -> 0x30 to 0
        '}' -> 0x30 to MOD_LEFT_SHIFT
        '\\' -> 0x31 to 0
        '|' -> 0x31 to MOD_LEFT_SHIFT
        ';' -> 0x33 to 0
        ':' -> 0x33 to MOD_LEFT_SHIFT
        '\'' -> 0x34 to 0
        '"' -> 0x34 to MOD_LEFT_SHIFT
        '`' -> 0x35 to 0
        '~' -> 0x35 to MOD_LEFT_SHIFT
        ',' -> 0x36 to 0
        '<' -> 0x36 to MOD_LEFT_SHIFT
        '.' -> 0x37 to 0
        '>' -> 0x37 to MOD_LEFT_SHIFT
        '/' -> 0x38 to 0
        '?' -> 0x38 to MOD_LEFT_SHIFT
        else -> null
    }

    fun encodeLanMousePacket(dx: Int, dy: Int, wheel: Int = 0, buttonsMask: Int = 0): String =
        JSONObject().apply {
            put("t", "mouse")
            put("dx", dx)
            put("dy", dy)
            put("w", wheel)
            put("b", buttonsMask)
        }.toString()

    fun encodeLanKeyPacket(usageId: Int, modifiersMask: Int, action: String = "tap", label: String = ""): String =
        JSONObject().apply {
            put("t", "key")
            put("code", usageId)
            put("mod", modifiersMask)
            put("act", action)
            if (label.isNotEmpty()) put("lbl", label)
        }.toString()

    fun encodeLanConsumerPacket(usage16: Int, label: String = ""): String =
        JSONObject().apply {
            put("t", "media")
            put("usage", usage16)
            if (label.isNotEmpty()) put("lbl", label)
        }.toString()

    fun encodeLanGamepadPacket(
        lx: Float,
        ly: Float,
        rx: Float,
        ry: Float,
        hat: Int,
        buttonsMask: Int,
    ): String = JSONObject().apply {
        put("t", "pad")
        put("lx", (lx.coerceIn(-1f, 1f) * 1000).roundToInt() / 1000.0)
        put("ly", (ly.coerceIn(-1f, 1f) * 1000).roundToInt() / 1000.0)
        put("rx", (rx.coerceIn(-1f, 1f) * 1000).roundToInt() / 1000.0)
        put("ry", (ry.coerceIn(-1f, 1f) * 1000).roundToInt() / 1000.0)
        put("hat", hat)
        put("btn", buttonsMask)
    }.toString()

    fun encodeLanTextPacket(text: String): String =
        JSONObject().apply {
            put("t", "text")
            put("v", text)
        }.toString()

    const val COMPANION_PYTHON_RECEIVER_SNIPPET = """# Run on Laptop (Python 3): pip install pynput
import json, socket, threading
from pynput.mouse import Controller as MouseCtrl, Button
from pynput.keyboard import Controller as KbCtrl, Key
mouse, kb = MouseCtrl(), KbCtrl()
HOST, PORT = "0.0.0.0", 49321
def handle(pkt):
    t = pkt.get("t")
    if t == "mouse":
        mouse.move(pkt.get("dx", 0), pkt.get("dy", 0))
        if pkt.get("w"): mouse.scroll(0, -pkt["w"])
        b = pkt.get("b", 0)
        if b & 1: mouse.click(Button.left)
        if b & 2: mouse.click(Button.right)
    elif t == "text":
        kb.type(pkt.get("v", ""))
def udp_loop():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.bind((HOST, PORT))
    while True:
        data, _ = s.recvfrom(1024)
        handle(json.loads(data.decode()))
threading.Thread(target=udp_loop, daemon=True).start()
srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
srv.bind((HOST, PORT)); srv.listen(4)
print(f"KeyScribe Receiver listening on {PORT}")
while True:
    c, _ = srv.accept()
    threading.Thread(target=lambda conn: [handle(json.loads(l)) for l in conn.makefile() if l.strip()], args=(c,), daemon=True).start()"""
}
