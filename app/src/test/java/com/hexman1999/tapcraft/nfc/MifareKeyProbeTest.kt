package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MifareKeyProbeTest {

    @Test
    fun `four characters become two candidates, FF padding and 00 padding`() {
        val candidates = MifareKeyProbe.candidates("1234")
        assertArrayEquals(
            byteArrayOf(0x31, 0x32, 0x33, 0x34, 0xFF.toByte(), 0xFF.toByte()),
            candidates[0].key
        )
        assertArrayEquals(
            byteArrayOf(0x31, 0x32, 0x33, 0x34, 0x00, 0x00),
            candidates[1].key
        )
        assertTrue(candidates[0].label.contains("FF"))
    }

    @Test
    fun `digits can also be read as hex bytes`() {
        val hex = MifareKeyProbe.candidates("1234").first { it.label.contains("hex bytes") }
        assertArrayEquals(byteArrayOf(0x12, 0x34, 0x00, 0x00, 0x00, 0x00), hex.key)
    }

    @Test
    fun `twelve hex digits are also read as the key itself`() {
        val key = MifareKeyProbe.candidates("123456789abc").first { it.label.contains("twelve hex") }
        assertArrayEquals(
            byteArrayOf(0x12, 0x34, 0x56, 0x78, 0x9A.toByte(), 0xBC.toByte()),
            key.key
        )
    }

    @Test
    fun `every candidate is six bytes and none is empty`() {
        MifareKeyProbe.candidates("pass").forEach { assertEquals(6, it.key.size) }
        assertTrue(MifareKeyProbe.candidates("   ").isEmpty())
    }

    @Test
    fun `a long password is truncated rather than refused`() {
        val candidates = MifareKeyProbe.candidates("averylongpassword")
        assertTrue(candidates.isNotEmpty())
        candidates.forEach { assertEquals(6, it.key.size) }
    }
}
