package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The chip a Type 2 tag is, when GET_VERSION does not answer. The capability container in page 3 is
 * the second source of truth, and the page map follows the capacity it declares.
 */
class NtagIdentificationTest {

    private fun cc(magic: Int, version: Int, size: Int) =
        byteArrayOf(magic.toByte(), version.toByte(), size.toByte(), 0x00)

    @Test
    fun `an NTAG213 container maps to the NTAG213 pages`() {
        val chip = NtagPassword.chipFromCc(cc(0xE1, 0x10, 0x12))!!
        assertEquals("NTAG213", chip.name)
        assertEquals(0x29, chip.auth0Page)
        assertEquals(0x2B, chip.pwdPage)
        assertEquals(0x2C, chip.packPage)
    }

    @Test
    fun `an NTAG215 and an NTAG216 container map to their own pages`() {
        assertEquals("NTAG215", NtagPassword.chipFromCc(cc(0xE1, 0x10, 0x3E))!!.name)
        assertEquals(0x85, NtagPassword.chipFromCc(cc(0xE1, 0x10, 0x3E))!!.pwdPage)
        assertEquals("NTAG216", NtagPassword.chipFromCc(cc(0xE1, 0x10, 0x6D))!!.name)
        assertEquals(0xE5, NtagPassword.chipFromCc(cc(0xE1, 0x10, 0x6D))!!.pwdPage)
    }

    @Test
    fun `a container that is not a Type 2 NDEF container is refused`() {
        assertNull(NtagPassword.chipFromCc(cc(0x00, 0x10, 0x12)))
        assertNull(NtagPassword.chipFromCc(cc(0xE1, 0x20, 0x12)))
        assertNull(NtagPassword.chipFromCc(cc(0xE1, 0x10, 0x00)))
        assertNull(NtagPassword.chipFromCc(byteArrayOf(0xE1.toByte(), 0x10)))
    }

    @Test
    fun `a container larger than an NTAG216 is not claimed as one`() {
        assertNull(NtagPassword.chipFromCc(cc(0xE1, 0x10, 0xFF)))
    }
}
