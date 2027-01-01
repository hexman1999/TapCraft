package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MifareTrailerTest {

    private fun bytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

    private fun trailer(keyA: String, access: String, gpb: String, keyB: String): ByteArray =
        bytes(keyA) + bytes(access) + bytes(gpb) + bytes(keyB)

    @Test
    fun `the NFC Forum trailer reads and writes with either key and its trailer with B`() {
        val d = MifareTrailer.decode(trailer("D3F7D3F7D3F7", "7F0788", "40", "D3F7D3F7D3F7"))!!
        assertTrue(d.consistent)
        assertEquals("D3F7D3F7D3F7", d.keyAHex)
        assertEquals(0x40, d.gpb)
        d.dataBlocks.forEach { b ->
            assertEquals("read A or B", b.read)
            assertEquals("write A or B", b.write)
        }
        assertEquals("write B", d.trailer.write)
    }

    @Test
    fun `the transport configuration says the trailer needs key A`() {
        val d = MifareTrailer.decode(trailer("FFFFFFFFFFFF", "FF0780", "69", "FFFFFFFFFFFF"))!!
        assertTrue(d.consistent)
        assertEquals("write A", d.trailer.write)
        d.dataBlocks.forEach { assertEquals("write A or B", it.write) }
    }

    @Test
    fun `write protection shows as write B on the data blocks`() {
        val d = MifareTrailer.decode(
            MifareClassicReader.parseKey("D3F7D3F7D3F7")!! +
                MifareWriteProtect.WRITE_PROTECT_ACCESS +
                byteArrayOf(0x40) +
                MifareClassicReader.parseKey("123456789abc")!!
        )!!
        assertTrue(d.consistent)
        assertEquals("123456789ABC", d.keyBHex)
        d.dataBlocks.forEach { b ->
            assertEquals("read A or B", b.read)
            assertEquals("write B", b.write)
        }
        assertEquals("write B", d.trailer.write)
    }

    @Test
    fun `a trailer whose bits contradict their complements is marked invalid`() {
        val block = trailer("FFFFFFFFFFFF", "FF0780", "69", "FFFFFFFFFFFF")
        block[8] = 0x00 // claims C2 = 0 while byte 6 says it is inverted
        val d = MifareTrailer.decode(block)!!
        assertFalse(d.consistent)
        assertTrue(d.text.contains("invalid"))
    }

    @Test
    fun `a short block is not a trailer`() {
        assertNull(MifareTrailer.decode(ByteArray(10)))
    }

    @Test
    fun `a factory trailer is recognised even though key A is blanked on read`() {
        // What a card actually returns for a factory sector: Key A blanked to zeros.
        val readBack = bytes("000000000000FF078069FFFFFFFFFFFF")
        assertTrue(MifareTrailer.isFactoryTrailer(readBack))
        val d = MifareTrailer.decode(readBack)!!
        assertEquals("000000000000", d.keyAHex)
        assertEquals("FFFFFFFFFFFF", d.keyBHex)
        assertTrue(d.keyBReadable)
    }

    @Test
    fun `an NDEF trailer with the MAD access bits is not factory`() {
        assertFalse(MifareTrailer.isFactoryTrailer(bytes("00000000000078778840000000000000")))
        assertFalse(MifareTrailer.isFactoryTrailer(bytes("0000000000007F078840000000000000")))
    }

    @Test
    fun `a hidden key B reads as zeros and is reported as hidden`() {
        val d = MifareTrailer.decode(bytes("00000000000078778840000000000000"))!!
        assertFalse(d.keyBReadable)
        assertTrue(d.text.contains("hidden"))
    }

    @Test
    fun `the decoded access bytes are the bytes the card returned`() {
        val block = bytes("00000000000078778840000000000000")
        val d = MifareTrailer.decode(block)!!
        assertArrayEquals(block.copyOfRange(6, 9), MifareWriteProtect.accessBytes(
            c1 = 0x7, c2 = 0x8, c3 = 0x8
        ))
        // Block 0 comes out as C1=1 C2=0 C3=0, which is what 78 77 88 means.
        assertEquals(1, d.dataBlocks[0].c1)
        assertEquals(0, d.dataBlocks[0].c2)
        assertEquals(0, d.dataBlocks[0].c3)
        assertEquals("write B", d.dataBlocks[0].write)
    }

    @Test
    fun `the labelled form names each field and shows sixteen bytes once`() {
        val text = MifareTrailer.labelled(bytes("000000000000FF078069FFFFFFFFFFFF"))
        assertTrue(text.contains("Key A (blanked) 000000000000"))
        assertTrue(text.contains("access FF0780"))
        assertTrue(text.contains("GPB 69"))
        assertTrue(text.contains("Key B FFFFFFFFFFFF"))
    }

    @Test
    fun `a readable key B is explained as unable to authenticate`() {
        val readable = MifareTrailer.keyBAuthenticationNote(bytes("000000000000FF078069FFFFFFFFFFFF"))
        assertTrue(readable!!.contains("cannot"))
        assertTrue(readable.contains("FFFFFFFFFFFF"))

        // A hidden Key B reads as zeros, so there is nothing to explain.
        assertEquals(null, MifareTrailer.keyBAuthenticationNote(bytes("00000000000078778840000000000000")))
        assertEquals(null, MifareTrailer.keyBAuthenticationNote(null))
    }

    @Test
    fun `the card's own trailer 78 77 88 decodes to read with either key and write with B`() {
        val d = MifareTrailer.decode(bytes("00000000000078778840000000000000"))!!
        assertTrue(d.consistent)
        // Blocks 0 to 2: C1=1 C2=0 C3=0, which is "read A or B, write B".
        d.dataBlocks.forEach { b ->
            assertEquals(1, b.c1)
            assertEquals(0, b.c2)
            assertEquals(0, b.c3)
            assertEquals("read A or B", b.read)
            assertEquals("write B", b.write)
        }
        // Trailer: C1=0 C2=1 C3=1.
        assertEquals(0, d.trailer.c1)
        assertEquals(1, d.trailer.c2)
        assertEquals(1, d.trailer.c3)
        assertEquals(0b011, d.trailerBits)
    }

    @Test
    fun `trailer bits 011 let Key B authenticate and require it to rewrite the trailer`() {
        val d = MifareTrailer.decode(bytes("00000000000078778840000000000000"))!!
        assertTrue(d.keyBCanAuthenticate)
        assertEquals("B", d.trailerWriteKey)
    }

    @Test
    fun `the transport trailer lets Key B be read, so it cannot authenticate there`() {
        val d = MifareTrailer.decode(bytes("000000000000FF078069FFFFFFFFFFFF"))!!
        assertFalse(d.keyBCanAuthenticate)
        assertEquals("A", d.trailerWriteKey)
    }

    @Test
    fun `a trailer nobody may write reports no write key`() {
        // Trailer bits 110: C1 and C2 set on the trailer block only.
        val access = MifareWriteProtect.accessBytes(c1 = 0x8, c2 = 0x8, c3 = 0x0)
        val block = ByteArray(6) + access + byteArrayOf(0x00) + ByteArray(6) { 0xFF.toByte() }
        val d = MifareTrailer.decode(block)!!
        assertTrue(d.consistent)
        assertEquals(0b110, d.trailerBits)
        assertEquals(null, d.trailerWriteKey)
    }
}
