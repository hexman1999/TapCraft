package com.hexman1999.tapcraft.hce

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a reader actually meets when it selects our tag: nothing at all when emulation is off, and
 * the queued message when it is on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NdefHostApduServiceTest {

    private val selectAid = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, 0x07) + NdefApduHandler.NDEF_AID
    private val message = byteArrayOf(0xD1.toByte(), 0x01, 0x03, 0x55, 0x01, 0x41)

    @After
    fun tearDown() {
        EmulatedNdef.stop()
    }

    private fun service() = Robolectric.buildService(NdefHostApduService::class.java).create().get()

    @Test
    fun `with emulation off a select is refused, so a reader sees no tag`() {
        EmulatedNdef.stop()
        assertArrayEquals(byteArrayOf(0x6A, 0x82.toByte()), service().processCommandApdu(selectAid, null))
    }

    @Test
    fun `with emulation on a select succeeds and the message is served`() {
        EmulatedNdef.start(message)
        val service = service()
        assertArrayEquals(byteArrayOf(0x90.toByte(), 0x00), service.processCommandApdu(selectAid, null))
        val selectFile = byteArrayOf(0x00, 0xA4.toByte(), 0x00, 0x0C, 0x02) + NdefApduHandler.NDEF_FILE_ID
        assertArrayEquals(byteArrayOf(0x90.toByte(), 0x00), service.processCommandApdu(selectFile, null))
        val read = byteArrayOf(0x00, 0xB0.toByte(), 0x00, 0x00, 0x20)
        val response = service.processCommandApdu(read, null)
        assertEquals(0x00, response[0].toInt())
        assertEquals(message.size, response[1].toInt())
        assertArrayEquals(message, response.copyOfRange(2, 2 + message.size))
    }

    @Test
    fun `a second session serves the message that is current now`() {
        EmulatedNdef.start(message)
        val service = service()
        service.processCommandApdu(selectAid, null)
        service.onDeactivated(0)

        val next = byteArrayOf(0xD1.toByte(), 0x01, 0x05, 0x55, 0x03, 0x62, 0x61, 0x72)
        EmulatedNdef.start(next)
        service.processCommandApdu(selectAid, null)
        val selectFile = byteArrayOf(0x00, 0xA4.toByte(), 0x00, 0x0C, 0x02) + NdefApduHandler.NDEF_FILE_ID
        service.processCommandApdu(selectFile, null)
        val response = service.processCommandApdu(byteArrayOf(0x00, 0xB0.toByte(), 0x00, 0x00, 0x20), null)
        assertArrayEquals(next, response.copyOfRange(2, 2 + next.size))
    }

    @Test
    fun `the file selected by one reader is not kept for the next`() {
        EmulatedNdef.start(message)
        val service = service()
        service.processCommandApdu(selectAid, null)
        val selectFile = byteArrayOf(0x00, 0xA4.toByte(), 0x00, 0x0C, 0x02) + NdefApduHandler.NDEF_FILE_ID
        service.processCommandApdu(selectFile, null)
        service.onDeactivated(0)

        // A second reader reads straight away: it must get the capability container, not the NDEF file.
        service.processCommandApdu(selectAid, null)
        val response = service.processCommandApdu(byteArrayOf(0x00, 0xB0.toByte(), 0x00, 0x00, 0x0F), null)
        assertEquals(0x00, response[0].toInt())
        assertEquals(0x0F, response[1].toInt())
    }
}
