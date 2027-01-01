package com.hexman1999.tapcraft.nfc

import com.hexman1999.tapcraft.data.model.Type2MemoryDump
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Type2MemoryReaderTest {

    @Test
    fun `a full read is split into four-byte pages`() {
        val raw = byteArrayOf(
            0x04, 0x8F.toByte(), 0x21, 0x3A, 0x44, 0x00, 0x00, 0x00,
            0xE1.toByte(), 0x10, 0x12, 0x00, 0x01, 0x03, 0xA0.toByte(), 0x0C
        )
        val pages = Type2MemoryReader.pagesFrom(raw)
        assertEquals(4, pages.size)
        assertEquals(0, pages[0].index)
        assertEquals("04 8F 21 3A", pages[0].hex)
        assertEquals(".!:", pages[0].ascii.drop(1))
        assertEquals(3, pages[3].index)
    }

    @Test
    fun `a short final page is kept rather than dropped`() {
        val pages = Type2MemoryReader.pagesFrom(byteArrayOf(1, 2, 3, 4, 5, 6))
        assertEquals(2, pages.size)
        assertEquals("01 02 03 04", pages[0].hex)
        assertEquals("05 06", pages[1].hex)
        assertEquals(1, pages[1].index)
    }

    @Test
    fun `an empty read has no pages`() {
        assertTrue(Type2MemoryReader.pagesFrom(ByteArray(0)).isEmpty())
    }

    @Test
    fun `chip is named from how much memory answered`() {
        assertEquals("MIFARE Ultralight (16 pages)", Type2MemoryReader.chipNameFor(16))
        assertEquals("NTAG213 (45 pages)", Type2MemoryReader.chipNameFor(45))
        assertEquals("NTAG215 (135 pages)", Type2MemoryReader.chipNameFor(135))
        assertEquals("NTAG216 (231 pages)", Type2MemoryReader.chipNameFor(231))
    }

    @Test
    fun `text rendering carries the uid chip and every page`() {
        val dump = Type2MemoryDump(
            uidHex = "04:8F:21:3A",
            chip = "NTAG213 (2 pages)",
            pages = Type2MemoryReader.pagesFrom(byteArrayOf(0x04, 0x8F.toByte(), 0x21, 0x3A, 0x00, 0x00, 0x00, 0x00))
        )
        val text = dump.toText()
        assertTrue(text.contains("UID: 04:8F:21:3A"))
        assertTrue(text.contains("NTAG213"))
        assertTrue(text.contains("0000  04 8F 21 3A"))
        assertTrue(text.contains("0001"))
    }
}
