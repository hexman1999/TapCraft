package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class TagFormatLabelsTest {

    private fun label(
        mifare: Boolean = false,
        nfcV: Boolean = false,
        nfcF: Boolean = false,
        isoDep: Boolean = false,
        nfcB: Boolean = false,
        nfcA: Boolean = false
    ) = TagFormatLabels.fallbackNdefLabel(mifare, nfcV, nfcF, isoDep, nfcB, nfcA)

    @Test
    fun `a mifare classic card carrying ndef is not labelled as iso 15693`() {
        val result = label(mifare = true, nfcA = true)
        assertFalse(result.contains("15693"))
        assertFalse(result.contains("Type 5"))
        assertEquals("NDEF on MIFARE Classic (ISO/IEC 14443-A)", result)
    }

    @Test
    fun `mifare wins even when other technologies are also present`() {
        val result = label(mifare = true, nfcA = true, isoDep = true)
        assertEquals("NDEF on MIFARE Classic (ISO/IEC 14443-A)", result)
    }

    @Test
    fun `iso 15693 is only claimed when the tag really is nfc v`() {
        assertEquals("ISO/IEC 15693 / Type 5", label(nfcV = true))
    }

    @Test
    fun `a plain type 2 tag falls back to iso 14443-3a`() {
        assertEquals("ISO/IEC 14443-3A (Type 2)", label(nfcA = true))
    }

    @Test
    fun `a tag with nothing recognisable says so`() {
        assertEquals("NDEF (unknown mapping)", label())
    }

    @Test
    fun `an empty data area is the empty NDEF message TLV, the terminator and zeros`() {
        val block = MifareClassicFormat.emptyNdefBlock()
        assertEquals(16, block.size)
        assertEquals(0x03, block[0].toInt())
        assertEquals(0x00, block[1].toInt())
        assertEquals(0xFE, block[2].toInt() and 0xFF)
        assertTrue(block.copyOfRange(3, 16).all { it == 0.toByte() })
    }
}
