package com.hexman1999.tapcraft.nfc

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
}
