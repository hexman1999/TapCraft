package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MifareKeyProbeTest {

    private fun key(label: String, password: String = "1234"): ByteArray =
        MifareKeyProbe.candidates(password).first { it.label.contains(label) }.key

    @Test
    fun `four characters padded with 00 and with FF`() {
        assertArrayEquals(byteArrayOf(0x31, 0x32, 0x33, 0x34, 0x00, 0x00), key("padded with 00"))
        assertArrayEquals(
            byteArrayOf(0x31, 0x32, 0x33, 0x34, 0xFF.toByte(), 0xFF.toByte()),
            key("padded with FF")
        )
    }

    @Test
    fun `characters can be repeated to six bytes`() {
        assertArrayEquals(byteArrayOf(0x31, 0x32, 0x33, 0x34, 0x31, 0x32), key("repeated"))
    }

    @Test
    fun `the number can be a word or a value in either byte order`() {
        assertArrayEquals(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x04, 0xD2.toByte()), key("big-endian word"))
        assertArrayEquals(byteArrayOf(0xD2.toByte(), 0x04, 0x00, 0x00, 0x00, 0x00), key("little-endian word"))
        assertArrayEquals(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x04, 0xD2.toByte()), key("big-endian integer"))
    }

    @Test
    fun `digits can be BCD or hex bytes`() {
        assertArrayEquals(byteArrayOf(0x12, 0x34, 0x00, 0x00, 0x00, 0x00), key("BCD"))
        assertArrayEquals(byteArrayOf(0x12, 0x34, 0x00, 0x00, 0x00, 0x00), key("hex bytes"))
    }

    @Test
    fun `a hash of the text is tried, and every candidate is six bytes`() {
        val hashed = MifareKeyProbe.candidates("1234").first { it.label.contains("MD5") }.key
        assertEquals(6, hashed.size)
        assertTrue(hashed.any { it != 0.toByte() })
        MifareKeyProbe.candidates("1234").forEach { assertEquals(6, it.key.size) }
    }

    @Test
    fun `twelve hex digits are also read as the key itself`() {
        assertArrayEquals(
            byteArrayOf(0x12, 0x34, 0x56, 0x78, 0x9A.toByte(), 0xBC.toByte()),
            key("twelve hex", "123456789abc")
        )
    }

    @Test
    fun `every candidate reports its bytes in hex`() {
        val first = MifareKeyProbe.candidates("1234").first()
        assertEquals("313233340000", first.keyHex)
    }

    @Test
    fun `an empty password has no candidates`() {
        assertTrue(MifareKeyProbe.candidates("   ").isEmpty())
    }

    @Test
    fun `a long password is truncated rather than refused`() {
        MifareKeyProbe.candidates("averylongpassword").forEach { assertEquals(6, it.key.size) }
    }

    @Test
    fun `each candidate becomes one report line with both key types`() {
        val trace = listOf(
            MifareKeyProbe.Trace("Key A", "characters, padded with 00", "313233340000", MifareKeyProbe.Outcome.REFUSED),
            MifareKeyProbe.Trace("Key B", "characters, padded with 00", "313233340000", MifareKeyProbe.Outcome.REFUSED),
            MifareKeyProbe.Trace("Key A", "digits as BCD", "123400000000", MifareKeyProbe.Outcome.REFUSED),
            MifareKeyProbe.Trace("Key B", "digits as BCD", "123400000000", MifareKeyProbe.Outcome.OPENED)
        )
        val lines = MifareKeyProbe.traceLines(trace)
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("characters, padded with 00"))
        assertTrue(lines[0].contains("313233340000"))
        assertTrue(lines[0].contains("Key A refused"))
        assertTrue(lines[0].contains("Key B refused"))
        assertTrue(lines[1].contains("Key B OPENED the sector"))
    }

    @Test
    fun `a try the card could not answer is reported as not tried`() {
        val trace = listOf(
            MifareKeyProbe.Trace("Key A", "digits as BCD", "123400000000", MifareKeyProbe.Outcome.NOT_TRIED)
        )
        val line = MifareKeyProbe.traceLines(trace).single()
        assertTrue(line.contains("not tried"))
        assertTrue(line.contains("card stopped answering"))
    }

    @Test
    fun `the report section names the sector and the number of tries`() {
        val result = MifareKeyProbe.Result(
            sector = 5,
            opened = null,
            attempts = 20,
            message = "nothing",
            trace = listOf(
                MifareKeyProbe.Trace("Key A", "digits as BCD", "123400000000", MifareKeyProbe.Outcome.REFUSED)
            )
        )
        val section = MifareKeyProbe.reportSection(result)
        assertTrue(section.first().contains("sector 5"))
        assertTrue(section.first().contains("20 tries"))
        assertEquals(2, section.size)
    }

    @Test
    fun `a probe that never reached the card has no report section`() {
        val result = MifareKeyProbe.Result(5, null, 0, "Type the password first.")
        assertTrue(MifareKeyProbe.reportSection(result).isEmpty())
    }
}
