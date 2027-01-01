package com.hexman1999.tapcraft.data.codec

import com.hexman1999.tapcraft.data.model.RecordType
import com.hexman1999.tapcraft.data.model.WriteRecord
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets

/**
 * Behaviour tests for the NDEF payloads TapCraft writes. They only use the public codec API so
 * the same test file runs against the code before and after the fixes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NdefCodecTest {

    private fun payloadOf(type: RecordType, p1: String, p2: String = "", p3: String = ""): ByteArray =
        NdefCodec.buildNdefMessage(
            listOf(WriteRecord(type = type, primaryValue = p1, secondaryValue = p2, extraValue = p3))
        ).records.first().payload

    private fun textPayloadOf(type: RecordType, p1: String, p2: String = "", p3: String = ""): String =
        String(payloadOf(type, p1, p2, p3), StandardCharsets.UTF_8)

    // --- vCard -------------------------------------------------------------------------------

    @Test
    fun `vCard carries a structured N field next to FN`() {
        val vcard = textPayloadOf(RecordType.CONTACT, "Alex Rivera", "+15551234567", "alex@example.com")
        assertTrue(vcard, vcard.contains("FN:Alex Rivera"))
        assertTrue(vcard, vcard.contains("N:Rivera;Alex;;;"))
    }

    @Test
    fun `vCard escapes separators inside the name`() {
        val vcard = textPayloadOf(RecordType.CONTACT, "Rivera; Alex", "", "")
        assertTrue(vcard, vcard.contains("Rivera\\;"))
        assertFalse(vcard, vcard.contains("N:Rivera; Alex"))
    }

    @Test
    fun `vCard of a single word name keeps it as the given name`() {
        val vcard = textPayloadOf(RecordType.CONTACT, "Madonna", "", "")
        assertTrue(vcard, vcard.contains("N:;Madonna;;;"))
    }

    // --- Bluetooth OOB -----------------------------------------------------------------------

    @Test
    fun `bluetooth OOB length field covers the whole payload`() {
        val payload = payloadOf(RecordType.BLUETOOTH, "00:0C:78:51:C4:06")
        val declared = (payload[0].toInt() and 0xFF) or ((payload[1].toInt() and 0xFF) shl 8)
        assertEquals("OOB Data Length must count the length field and the address", payload.size, declared)
        assertArrayEquals(
            byteArrayOf(0x06, 0xC4.toByte(), 0x51, 0x78, 0x0C, 0x00),
            payload.copyOfRange(2, 8)
        )
    }

    @Test
    fun `bluetooth OOB appends EIR data for the device name`() {
        val payload = payloadOf(RecordType.BLUETOOTH, "00:0C:78:51:C4:06", "TapCraft Tag")
        val declared = (payload[0].toInt() and 0xFF) or ((payload[1].toInt() and 0xFF) shl 8)
        assertEquals(payload.size, declared)
        assertEquals(8 + 1 + 1 + "TapCraft Tag".length, payload.size)
        assertEquals(("TapCraft Tag".length + 1).toByte(), payload[8])
        assertEquals(0x09.toByte(), payload[9])
        assertEquals("TapCraft Tag", String(payload.copyOfRange(10, payload.size), StandardCharsets.UTF_8))
    }

    @Test
    fun `bluetooth OOB parse reports the address and the name`() {
        val payload = payloadOf(RecordType.BLUETOOTH, "00:0C:78:51:C4:06", "TapCraft Tag")
        val parsed = NdefCodec.parseNdefMessage(
            NdefCodec.buildNdefMessage(
                listOf(
                    WriteRecord(
                        type = RecordType.BLUETOOTH,
                        primaryValue = "00:0C:78:51:C4:06",
                        secondaryValue = "TapCraft Tag"
                    )
                )
            )
        ).first()
        assertTrue(parsed.content, parsed.content.contains("00:0C:78:51:C4:06"))
        assertTrue(parsed.content, parsed.content.contains("TapCraft Tag"))
        assertTrue(payload.isNotEmpty())
    }

    // --- Wi-Fi WSC ---------------------------------------------------------------------------

    private fun wscTlv(payload: ByteArray, type: Int): ByteArray? {
        fun walk(start: Int, end: Int): ByteArray? {
            var i = start
            while (i + 4 <= end) {
                val t = ((payload[i].toInt() and 0xFF) shl 8) or (payload[i + 1].toInt() and 0xFF)
                val len = ((payload[i + 2].toInt() and 0xFF) shl 8) or (payload[i + 3].toInt() and 0xFF)
                val valueStart = i + 4
                val valueEnd = (valueStart + len).coerceAtMost(end)
                if (t == type) return payload.copyOfRange(valueStart, valueEnd)
                if (t == 0x100E) walk(valueStart, valueEnd)?.let { return it }
                i = valueEnd
            }
            return null
        }
        return walk(0, payload.size)
    }

    private fun wscValue(type: Int, auth: String): Int? {
        val payload = payloadOf(RecordType.WIFI, "MyHomeWiFi", "secret123")
            .let { bytes ->
                // Rebuild with the requested auth type.
                NdefCodec.buildNdefMessage(
                    listOf(
                        WriteRecord(
                            type = RecordType.WIFI,
                            primaryValue = "MyHomeWiFi",
                            secondaryValue = "secret123",
                            wifiAuth = auth
                        )
                    )
                ).records.first().payload
            }
        val value = wscTlv(payload, type) ?: return null
        if (value.size < 2) return null
        return ((value[0].toInt() and 0xFF) shl 8) or (value[1].toInt() and 0xFF)
    }

    @Test
    fun `wpa2 personal keeps the WSC WPA2 auth type`() {
        assertEquals(0x0020, wscValue(0x1003, "WPA2"))
        assertEquals(0x0008, wscValue(0x100F, "WPA2"))
    }

    @Test
    fun `wpa personal is not written as WPA2`() {
        assertEquals(0x0002, wscValue(0x1003, "WPA"))
    }

    @Test
    fun `wep uses the open auth type with WEP encryption`() {
        assertEquals(0x0001, wscValue(0x1003, "WEP"))
        assertEquals(0x0002, wscValue(0x100F, "WEP"))
    }

    @Test
    fun `open network uses the open auth type with no encryption`() {
        assertEquals(0x0001, wscValue(0x1003, "OPEN"))
        assertEquals(0x0001, wscValue(0x100F, "OPEN"))
    }

    @Test
    fun `wpa3 is refused instead of silently downgraded to WPA2`() {
        val result = runCatching {
            NdefCodec.buildNdefMessage(
                listOf(
                    WriteRecord(
                        type = RecordType.WIFI,
                        primaryValue = "MyHomeWiFi",
                        secondaryValue = "secret123",
                        wifiAuth = "WPA3"
                    )
                )
            )
        }
        assertTrue("WPA3 must not produce a WPA2 credential", result.isFailure)
    }

    // --- Task JSON ---------------------------------------------------------------------------

    @Test
    fun `task json with an unknown task type yields no tasks`() {
        val parsed = NdefCodec.parseTasksFromJson("""[{"type":"EXEC_SHELL","param1":"rm -rf /"}]""")
        assertTrue(parsed.toString(), parsed.isEmpty())
    }

    @Test
    fun `task json keeps known task types`() {
        val parsed = NdefCodec.parseTasksFromJson(
            """[{"type":"SHOW_ALERT","param1":"hello"},{"type":"OPEN_URL","param1":"https://example.com"}]"""
        )
        assertEquals(2, parsed.size)
    }
}
