package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NtagPasswordTest {

    @Test
    fun `hex password is read as four bytes`() {
        assertArrayEquals(
            byteArrayOf(0x12, 0x34, 0x56, 0x78),
            NtagPassword.parsePassword("12345678")
        )
        assertArrayEquals(
            byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 0xEF.toByte(), 0x01),
            NtagPassword.parsePassword("ABCDEF01")
        )
    }

    @Test
    fun `text password is padded to four bytes`() {
        assertArrayEquals(
            byteArrayOf(0x31, 0x32, 0x33, 0x34),
            NtagPassword.parsePassword("1234")
        )
        assertArrayEquals(
            byteArrayOf(0x61, 0x62, 0x30, 0x30),
            NtagPassword.parsePassword("ab")
        )
    }

    @Test
    fun `a password that cannot be four bytes is refused`() {
        assertNull(NtagPassword.parsePassword(""))
        assertNull(NtagPassword.parsePassword("toolong"))
        assertNull(NtagPassword.parsePassword("ZZZZZZZZ"))
    }

    @Test
    fun `get version maps the three ntag21x chips`() {
        val ntag213 = byteArrayOf(0x00, 0x04, 0x04, 0x02, 0x01, 0x00, 0x0F, 0x03)
        val ntag215 = byteArrayOf(0x00, 0x04, 0x04, 0x02, 0x01, 0x00, 0x11, 0x03)
        val ntag216 = byteArrayOf(0x00, 0x04, 0x04, 0x02, 0x01, 0x00, 0x13, 0x03)
        assertEquals(0x2B, NtagPassword.chipForVersion(ntag213)?.pwdPage)
        assertEquals(0x85, NtagPassword.chipForVersion(ntag215)?.pwdPage)
        assertEquals(0xE5, NtagPassword.chipForVersion(ntag216)?.pwdPage)
        assertEquals("NTAG216", NtagPassword.chipForVersion(ntag216)?.name)
    }

    @Test
    fun `an unknown or short version answer yields no chip`() {
        assertNull(NtagPassword.chipForVersion(byteArrayOf(0x00, 0x04)))
        assertNull(NtagPassword.chipForVersion(byteArrayOf(0x00, 0x04, 0x04, 0x02, 0x01, 0x00, 0x22, 0x03)))
    }
}
