package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class MifareWriteProtectTest {

    @Test
    fun `the encoder reproduces the two known MIFARE configurations`() {
        // Transport configuration: data read/write with A or B, trailer writable with Key A.
        assertArrayEquals(
            byteArrayOf(0xFF.toByte(), 0x07, 0x80.toByte()),
            MifareWriteProtect.accessBytes(c1 = 0x0, c2 = 0x0, c3 = 0x8)
        )
        // NFC Forum NDEF: data read/write with A or B, trailer writable with Key B.
        assertArrayEquals(
            byteArrayOf(0x7F, 0x07, 0x88.toByte()),
            MifareWriteProtect.accessBytes(c1 = 0x0, c2 = 0x8, c3 = 0x8)
        )
    }

    @Test
    fun `the masks survive a round trip`() {
        val access = MifareWriteProtect.accessBytes(c1 = 0x0, c2 = 0x8, c3 = 0x8)
        assertEquals(Triple(0x0, 0x8, 0x8), MifareWriteProtect.masks(access))
    }

    @Test
    fun `write protection reads with the public key and writes with the key only`() {
        // C1 set on all four blocks, C2 and C3 clear: read A|B, write B, trailer writable with B.
        assertEquals(Triple(0xF, 0x0, 0x0), MifareWriteProtect.masks(MifareWriteProtect.WRITE_PROTECT_ACCESS))
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0xFF.toByte(), 0x00),
            MifareWriteProtect.WRITE_PROTECT_ACCESS
        )
    }

    @Test
    fun `a key is twelve hex digits or text padded to six bytes`() {
        assertArrayEquals(
            byteArrayOf(0x12, 0x34, 0x56, 0x78, 0x9A.toByte(), 0xBC.toByte()),
            MifareWriteProtect.parseKey("123456789abc")
        )
        assertEquals("abc   ", String(MifareWriteProtect.parseKey("abc")!!))
        assertNull(MifareWriteProtect.parseKey(""))
        assertNull(MifareWriteProtect.parseKey("far too long to be a key"))
    }

    @Test
    fun `keys that protect nothing are refused with a reason`() {
        assertNotNull(MifareWriteProtect.keyProblem(ByteArray(6) { 0 }))
        assertNotNull(MifareWriteProtect.keyProblem(ByteArray(6) { 0xFF.toByte() }))
        assertNotNull(MifareWriteProtect.keyProblem(MifareClassicReader.parseKey(MifareWriteProtect.NDEF_KEY_A)!!))
        assertNotNull(MifareWriteProtect.keyProblem(MifareClassicReader.parseKey("A0A1A2A3A4A5")!!))
        assertNull(MifareWriteProtect.keyProblem(MifareClassicReader.parseKey("123456789abc")!!))
    }
}
