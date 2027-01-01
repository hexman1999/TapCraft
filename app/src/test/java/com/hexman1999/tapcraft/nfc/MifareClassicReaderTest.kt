package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MifareClassicReaderTest {

    @Test
    fun `a six byte key is parsed from hex`() {
        assertArrayEquals(
            byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()),
            MifareClassicReader.parseKey("FFFFFFFFFFFF")
        )
        assertArrayEquals(
            byteArrayOf(0xA0.toByte(), 0xA1.toByte(), 0xA2.toByte(), 0xA3.toByte(), 0xA4.toByte(), 0xA5.toByte()),
            MifareClassicReader.parseKey("A0:A1:A2:A3:A4:A5")
        )
    }

    @Test
    fun `a key that is not six bytes is refused`() {
        assertNull(MifareClassicReader.parseKey("FFFFFFFF"))
        assertNull(MifareClassicReader.parseKey("ZZZZZZZZZZZZ"))
        assertNull(MifareClassicReader.parseKey(""))
    }

    @Test
    fun `blocks are rendered as hex and ascii`() {
        val block = byteArrayOf(0x48, 0x69, 0x00, 0x41)
        assertEquals("48 69 00 41", MifareClassicReader.formatBlock(block))
        assertEquals("Hi.A", MifareClassicReader.asciiOf(block))
    }

    @Test
    fun `the 4K layout has 16-block sectors above sector 31`() {
        assertEquals(4, MifareClassicReader.blocksInSector(0, is4k = true))
        assertEquals(4, MifareClassicReader.blocksInSector(31, is4k = true))
        assertEquals(16, MifareClassicReader.blocksInSector(32, is4k = true))
        assertEquals(4, MifareClassicReader.blocksInSector(39, is4k = false))
    }

    @Test
    fun `the last block of a sector is the trailer that holds the keys`() {
        assertFalse(MifareClassicReader.isSectorTrailer(0, 2, is4k = false))
        assertTrue(MifareClassicReader.isSectorTrailer(0, 3, is4k = false))
        assertTrue(MifareClassicReader.isSectorTrailer(32, 15, is4k = true))
        assertFalse(MifareClassicReader.isSectorTrailer(32, 14, is4k = true))
    }

    @Test
    fun `the unsupported message says it is the phone, not the app`() {
        val reason = MifareClassicReader.unsupportedReason()
        assertTrue(reason.contains("NXP"))
        assertTrue(reason.contains("NfcA"))
    }

    @Test
    fun `a trailer block is the last block of its sector`() {
        assertEquals(3, MifareClassicReader.trailerBlockOf(0, is4k = false))
        assertEquals(63, MifareClassicReader.trailerBlockOf(15, is4k = false))
        assertEquals(255, MifareClassicReader.trailerBlockOf(63, is4k = false))
    }

    @Test
    fun `a 4K card puts the sixteen block sectors after block 127`() {
        assertEquals(127, MifareClassicReader.trailerBlockOf(31, is4k = true))
        assertEquals(143, MifareClassicReader.trailerBlockOf(32, is4k = true))
        assertEquals(159, MifareClassicReader.trailerBlockOf(33, is4k = true))
        assertEquals(255, MifareClassicReader.trailerBlockOf(39, is4k = true))
    }
}
