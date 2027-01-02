package com.example.remote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteControllerTest {

    @Test
    fun encodesMouseReportWithClampedDeltasAndButtons() {
        val report = HidReportEncoder.encodeMouseReport(
            buttonsMask = HidReportEncoder.MOUSE_LEFT or HidReportEncoder.MOUSE_RIGHT,
            dx = 250,
            dy = -200,
            wheel = -3,
        )
        assertEquals(4, report.size)
        assertEquals(0x03.toByte(), report[0])
        assertEquals(127.toByte(), report[1])
        assertEquals((-127).toByte(), report[2])
        assertEquals((-3).toByte(), report[3])
    }

    @Test
    fun encodesKeyboardAndNumpadSixKeyRollover() {
        val report = HidReportEncoder.encodeKeyboardReport(
            modifiersMask = HidReportEncoder.MOD_LEFT_CTRL or HidReportEncoder.MOD_LEFT_ALT,
            keyCodes = listOf(0x04, 0x05, 0x06, 0x07, 0x08, 0x09, 0x0A),
        )
        assertArrayEquals(
            byteArrayOf(0x05, 0x00, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09),
            report,
        )
    }

    @Test
    fun encodesConsumerControlLittleEndianUsages() {
        val home = HidReportEncoder.encodeConsumerReport(HidReportEncoder.CONSUMER_HOME)
        assertArrayEquals(byteArrayOf(0x23, 0x02), home)

        val volUp = HidReportEncoder.encodeConsumerReport(HidReportEncoder.CONSUMER_VOL_UP)
        assertArrayEquals(byteArrayOf(0xE9.toByte(), 0x00), volUp)
    }

    @Test
    fun encodesGamepadAxesHatAndButtonsAndAppliesDeadzone() {
        assertEquals(0f, HidReportEncoder.applyStickDeadzone(0.05f), 0.001f)
        assertEquals(1f, HidReportEncoder.applyStickDeadzone(1f), 0.001f)
        assertEquals(-1f, HidReportEncoder.applyStickDeadzone(-1f), 0.001f)

        val hatNE = HidReportEncoder.dpadToHatSwitch(up = true, down = false, left = false, right = true)
        assertEquals(1, hatNE)
        assertEquals(8, HidReportEncoder.dpadToHatSwitch(up = false, down = false, left = false, right = false))

        val buttons = HidReportEncoder.GP_BTN_A or HidReportEncoder.GP_BTN_START
        val report = HidReportEncoder.encodeGamepadReport(
            lx = -1f,
            ly = 0.5f,
            rx = 0f,
            ry = 1f,
            hat = hatNE,
            buttonsMask = buttons,
        )
        assertEquals(7, report.size)
        assertEquals((-127).toByte(), report[0])
        assertEquals(64.toByte(), report[1])
        assertEquals(0.toByte(), report[2])
        assertEquals(127.toByte(), report[3])
        assertEquals(1.toByte(), report[4])
        assertEquals((buttons and 0xFF).toByte(), report[5])
        assertEquals(((buttons ushr 8) and 0x0F).toByte(), report[6])
    }

    @Test
    fun mapsAsciiCharactersToHidUsagesAndModifiers() {
        assertEquals(0x04 to 0, HidReportEncoder.charToHidKey('a'))
        assertEquals(0x04 to HidReportEncoder.MOD_LEFT_SHIFT, HidReportEncoder.charToHidKey('A'))
        assertEquals(HidReportEncoder.KEY_ENTER to 0, HidReportEncoder.charToHidKey('\n'))
        assertEquals(0x1F to HidReportEncoder.MOD_LEFT_SHIFT, HidReportEncoder.charToHidKey('@'))
    }

    @Test
    fun roundTripsRemoteTargetProfilesAndSelectsCategoryMacros() {
        val custom = RemoteTargetProfile(
            id = "tv_office",
            name = "Office TV",
            category = TargetDeviceCategory.SMART_TV,
            transport = RemoteTransportType.WIFI_LAN,
            lanHost = "192.168.1.99",
            lanPort = 49321,
            defaultMode = RemoteControllerMode.DPAD,
            mouseSensitivity = 1.5f,
        )
        val encoded = RemoteTargetProfile.encodeList(listOf(custom))
        val decoded = RemoteTargetProfile.decodeList(encoded)
        assertEquals(1, decoded.size)
        assertEquals(custom.id, decoded[0].id)
        assertEquals(custom.lanHost, decoded[0].lanHost)
        assertEquals(RemoteControllerMode.DPAD, decoded[0].defaultMode)

        val fallback = RemoteTargetProfile.decodeList("")
        assertEquals(2, fallback.size)
        assertNotNull(fallback.find { it.category == TargetDeviceCategory.LAPTOP })
        assertNotNull(fallback.find { it.category == TargetDeviceCategory.SMART_TV })

        assertTrue(RemoteMacroAction.forCategory(TargetDeviceCategory.LAPTOP).any { it.id == "alt_tab" })
        assertTrue(RemoteMacroAction.forCategory(TargetDeviceCategory.SMART_TV).any { it.id == "tv_home" })
    }
}
