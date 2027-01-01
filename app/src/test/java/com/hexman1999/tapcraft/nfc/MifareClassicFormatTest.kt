package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MifareClassicFormatTest {

    @Test
    fun `trailer is key a then access then gpb then key b`() {
        val keyA = MifareClassicReader.parseKey(MifareClassicFormat.MAD_KEY_A)!!
        val keyB = MifareClassicReader.parseKey(MifareClassicFormat.NDEF_KEY_A)!!
        val t = MifareClassicFormat.trailer(keyA, MifareClassicFormat.MAD_ACCESS, MifareClassicFormat.MAD_GPB, keyB)
        assertEquals(16, t.size)
        assertArrayEquals(byteArrayOf(0xA0.toByte(), 0xA1.toByte(), 0xA2.toByte(), 0xA3.toByte(), 0xA4.toByte(), 0xA5.toByte()), t.copyOfRange(0, 6))
        assertArrayEquals(byteArrayOf(0x78, 0x77, 0x88.toByte(), 0xC1.toByte()), t.copyOfRange(6, 10))
        assertArrayEquals(keyB, t.copyOfRange(10, 16))
    }

    @Test
    fun `only the two NFC access settings may be written`() {
        assertTrue(MifareClassicFormat.isSafeAccess(MifareClassicFormat.MAD_ACCESS))
        assertTrue(MifareClassicFormat.isSafeAccess(MifareClassicFormat.NDEF_ACCESS))
        assertFalse(MifareClassicFormat.isSafeAccess(byteArrayOf(0x00, 0x00, 0x00)))
        assertFalse(MifareClassicFormat.isSafeAccess(byteArrayOf(0xFF.toByte(), 0x07, 0x80.toByte())))
    }

    @Test
    fun `the access settings match the NXP NFC mapping`() {
        assertArrayEquals(byteArrayOf(0x78, 0x77, 0x88.toByte()), MifareClassicFormat.MAD_ACCESS)
        assertArrayEquals(byteArrayOf(0x7F, 0x07, 0x88.toByte()), MifareClassicFormat.NDEF_ACCESS)
        assertEquals(0xC1.toByte(), MifareClassicFormat.MAD_GPB)
        assertEquals(0x40.toByte(), MifareClassicFormat.NDEF_GPB)
    }
}
