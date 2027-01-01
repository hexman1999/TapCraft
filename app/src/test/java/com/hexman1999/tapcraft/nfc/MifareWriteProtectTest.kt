package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        // C1 set on the three data blocks only, C2 and C3 set on the trailer: read A|B and write B
        // on the data, and a trailer whose keys and access bits stay writable with Key B.
        assertEquals(Triple(0x7, 0x8, 0x8), MifareWriteProtect.masks(MifareWriteProtect.WRITE_PROTECT_ACCESS))
        assertArrayEquals(
            byteArrayOf(0x78, 0x77, 0x88.toByte()),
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

    @Test
    fun `the protected setting protects the data and stays reversible`() {
        val access = MifareWriteProtect.WRITE_PROTECT_ACCESS
        assertArrayEquals(byteArrayOf(0x78, 0x77, 0x88.toByte()), access)
        val block = ByteArray(16)
        access.copyInto(block, 6)
        val decoded = MifareTrailer.decode(block)!!
        decoded.dataBlocks.forEach { assertEquals("write B", it.write) }
        assertEquals(0b011, decoded.trailerBits)
        assertEquals("B", MifareWriteProtect.accessBitsWriter(decoded.trailerBits))
        assertTrue(decoded.keyBCanAuthenticate)
    }

    @Test
    fun `the one way setting is recognised and named as such`() {
        val block = ByteArray(16)
        MifareWriteProtect.ONE_WAY_ACCESS.copyInto(block, 6)
        val decoded = MifareTrailer.decode(block)!!
        decoded.dataBlocks.forEach { assertEquals("write B", it.write) }
        assertEquals(0b100, decoded.trailerBits)
        assertNull(MifareWriteProtect.accessBitsWriter(decoded.trailerBits))
    }

    @Test
    fun `only the settings that leave the access bits writable are reversible`() {
        assertEquals("A", MifareWriteProtect.accessBitsWriter(0b001))
        assertEquals("B", MifareWriteProtect.accessBitsWriter(0b011))
        assertEquals("B", MifareWriteProtect.accessBitsWriter(0b101))
        listOf(0b000, 0b010, 0b100, 0b110, 0b111).forEach {
            assertNull("bits $it", MifareWriteProtect.accessBitsWriter(it))
        }
    }
}
