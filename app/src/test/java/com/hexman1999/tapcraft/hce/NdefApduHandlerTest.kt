package com.hexman1999.tapcraft.hce

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NdefApduHandlerTest {

    private val message = byteArrayOf(0xD1.toByte(), 0x01, 0x05, 0x55, 0x04, 0x68, 0x69, 0x21, 0x00)

    private fun handler() = NdefApduHandler(initialMessage = message)

    private fun selectAid() = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, 0x07) + NdefApduHandler.NDEF_AID

    private fun selectFile(id: ByteArray) = byteArrayOf(0x00, 0xA4.toByte(), 0x00, 0x0C, 0x02) + id

    private fun readBinary(offset: Int, length: Int) =
        byteArrayOf(0x00, 0xB0.toByte(), (offset shr 8).toByte(), (offset and 0xFF).toByte(), length.toByte())

    @Test
    fun `selecting the ndef application succeeds`() {
        assertArrayEquals(byteArrayOf(0x90.toByte(), 0x00), handler().handle(selectAid()))
    }

    @Test
    fun `selecting an unknown application is refused`() {
        val other = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, 0x02, 0x12, 0x34)
        assertArrayEquals(byteArrayOf(0x6A, 0x82.toByte()), handler().handle(other))
    }

    @Test
    fun `the capability container describes an ndef file`() {
        val h = handler()
        h.handle(selectAid())
        h.handle(selectFile(NdefApduHandler.CC_FILE_ID))
        val response = h.handle(readBinary(0, 0x0F))
        assertEquals(15 + 2, response.size)
        assertEquals(0x00, response[0].toInt())
        assertEquals(0x0F, response[1].toInt())
        assertEquals(0x20, response[2].toInt())
        assertEquals(0x04, response[7].toInt()) // NDEF file control TLV
        assertEquals(0x06, response[8].toInt())
        assertEquals(0xE1.toByte(), response[9])
        assertEquals(0x04.toByte(), response[10])
        assertArrayEquals(byteArrayOf(0x90.toByte(), 0x00), response.copyOfRange(15, 17))
    }

    @Test
    fun `reading the ndef file returns the length prefix and the message`() {
        val h = handler()
        h.handle(selectAid())
        h.handle(selectFile(NdefApduHandler.NDEF_FILE_ID))
        val response = h.handle(readBinary(0, 0x20))
        assertEquals(message.size + 2 + 2, response.size)
        assertEquals(0x00, response[0].toInt())
        assertEquals(message.size, response[1].toInt())
        assertArrayEquals(message, response.copyOfRange(2, 2 + message.size))
        assertArrayEquals(byteArrayOf(0x90.toByte(), 0x00), response.copyOfRange(response.size - 2, response.size))
    }

    @Test
    fun `a written message replaces the served one`() {
        val h = handler()
        h.handle(selectAid())
        h.handle(selectFile(NdefApduHandler.NDEF_FILE_ID))
        val replacement = byteArrayOf(0x01, 0x02, 0x03)
        val write = byteArrayOf(0x00, 0xD6.toByte(), 0x00, 0x00, (replacement.size + 2).toByte(), 0x00, 0x03) + replacement
        assertArrayEquals(byteArrayOf(0x90.toByte(), 0x00), h.handle(write))
        assertArrayEquals(replacement, h.currentMessage())

        val response = h.handle(readBinary(0, 0x10))
        assertEquals(0x00, response[0].toInt())
        assertEquals(3, response[1].toInt())
        assertArrayEquals(replacement, response.copyOfRange(2, 5))
    }

    @Test
    fun `an unsupported instruction is rejected`() {
        val unknown = byteArrayOf(0x00, 0xCA.toByte(), 0x00, 0x00)
        assertArrayEquals(byteArrayOf(0x6D, 0x00), handler().handle(unknown))
    }

    @Test
    fun `a truncated apdu does not crash`() {
        val response = handler().handle(byteArrayOf(0x00))
        assertTrue(response.contentEquals(byteArrayOf(0x67, 0x00)))
    }

    @Test
    fun `a new session serves the message it was started with`() {
        val h = handler()
        h.handle(selectAid())
        h.handle(selectFile(NdefApduHandler.NDEF_FILE_ID))
        val replacement = byteArrayOf(0xD1.toByte(), 0x01, 0x03, 0x55, 0x01, 0x41)
        h.beginSession(replacement)
        assertArrayEquals(replacement, h.currentMessage())
        // A session starts at the default file, so the NDEF file is selected again first.
        h.handle(selectFile(NdefApduHandler.NDEF_FILE_ID))
        val response = h.handle(readBinary(0, 0x20))
        // Two-byte length prefix, then the new message.
        assertEquals(0x00, response[0].toInt())
        assertEquals(replacement.size, response[1].toInt())
        assertArrayEquals(replacement, response.copyOfRange(2, 2 + replacement.size))
    }

    @Test
    fun `a session started with an empty queue serves an empty ndef file`() {
        val h = handler()
        h.beginSession(ByteArray(0))
        assertEquals(0, h.currentMessage().size)
    }
}
