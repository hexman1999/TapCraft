package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertTrue
import org.junit.Test

class MifareReportTest {

    private fun bytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

    private val header = MifareReport.Header(
        uid = "5D:0C:D2:EE",
        atqa = "04 00",
        sak = "0x08",
        techs = listOf("MifareClassic", "NfcA", "Ndef"),
        capacityBytes = 716,
        ndefState = "readable, 10 of 716 B"
    )

    @Test
    fun `the report carries the header and every number the screen shows`() {
        val trailer = bytes("0000000000007F078840000000000000")
        val state = MifareRepair.SectorState(
            sector = 2,
            keysA = listOf("D3F7D3F7D3F7"),
            keysB = listOf("FFFFFFFFFFFF"),
            openedWith = "Key A D3F7D3F7D3F7",
            readable = true,
            writable = true,
            trailer = MifareClassicReader.formatBlock(trailer),
            decoded = MifareTrailer.decode(trailer),
            verdict = "Opens with Key A D3F7D3F7D3F7; the trailer can be put back to factory defaults.",
            canRestore = true,
            restoreBlockedReason = null
        )
        val report = MifareReport.build(header, listOf(state))
        assertTrue(report.contains("UID: 5D:0C:D2:EE"))
        assertTrue(report.contains("SAK: 0x08"))
        assertTrue(report.contains("MifareClassic, NfcA, Ndef"))
        assertTrue(report.contains("Capacity: 716 B"))
        assertTrue(report.contains("Sector 2"))
        assertTrue(report.contains("Key A: D3F7D3F7D3F7"))
        assertTrue(report.contains("Key B: FFFFFFFFFFFF"))
        assertTrue(report.contains("00 00 00 00 00 00 7F 07 88 40 00 00 00 00 00 00"))
        assertTrue(report.contains("Access bytes: 7F 07 88"))
        assertTrue(report.contains("GPB: 40"))
        assertTrue(report.contains("Block 0: C1=0 C2=0 C3=0"))
        assertTrue(report.contains("Trailer block 3: C1=0 C2=1 C3=1"))
        assertTrue(report.contains("Verdict:"))
    }

    @Test
    fun `a sector no key opens is reported as such rather than skipped`() {
        val state = MifareRepair.SectorState(
            sector = 9,
            keysA = emptyList(),
            keysB = emptyList(),
            openedWith = null,
            readable = false,
            writable = false,
            trailer = null,
            decoded = null,
            verdict = "Unrecoverable: no default key opens this sector.",
            canRestore = false,
            restoreBlockedReason = "Restore needs the trailer, and it could not be read."
        )
        val report = MifareReport.build(header, listOf(state))
        assertTrue(report.contains("Key A: no default key"))
        assertTrue(report.contains("Trailer (16 bytes): unreadable"))
        assertTrue(report.contains("Unrecoverable"))
    }

    @Test
    fun `the probe lines are appended to the card report`() {
        val report = MifareReport.build(
            header,
            emptyList(),
            listOf("Probe of sector 5 with a typed password (read-only, 4 tries):", "  \"digits as BCD\" (123400000000): Key A refused")
        )
        assertTrue(report.contains("Probe of sector 5"))
        assertTrue(report.contains("digits as BCD"))
        assertTrue(report.trimEnd().lines().last().contains("Key A refused"))
    }
}
