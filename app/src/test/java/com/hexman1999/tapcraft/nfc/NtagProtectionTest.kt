package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The protection state a tag is in has to be read the same way the chip means it. */
class NtagProtectionTest {

    private fun cfg0(auth0: Int) = byteArrayOf(0x00, 0x00, 0x00, auth0.toByte())
    private fun cfg1(access: Int) = byteArrayOf(access.toByte(), 0x00, 0x00, 0x00)

    @Test
    fun `auth0 alone is not protection`() {
        val state = NtagProtection.decode(cfg0(0x04), cfg1(0x00))!!
        assertFalse(state.protected)
        assertFalse(state.dataNeedsPassword)
        assertTrue(NtagProtection.describe("NTAG213", state).contains("no password protection"))
    }

    @Test
    fun `prot with auth0 on the data pages protects the data`() {
        val state = NtagProtection.decode(cfg0(0x04), cfg1(0x80))!!
        assertTrue(state.protected)
        assertTrue(state.dataNeedsPassword)
        assertEquals(4, state.auth0)
        assertTrue(NtagProtection.describe("NTAG213", state).contains("password protection is ON"))
    }

    @Test
    fun `prot with auth0 FF still answers everyone`() {
        val state = NtagProtection.decode(cfg0(0xFF), cfg1(0x80))!!
        assertFalse(state.protected)
        assertTrue(NtagProtection.describe("NTAG213", state).contains("PROT bit is set"))
    }

    @Test
    fun `authlim is reported because it ends in a permanent lock`() {
        val state = NtagProtection.decode(cfg0(0x04), cfg1(0x83))!!
        assertEquals(3, state.authLim)
        val text = NtagProtection.describe("NTAG213", state)
        assertTrue(text.contains("after 3 wrong passwords"))
        assertTrue(text.contains("permanently"))
    }

    @Test
    fun `a short configuration read is not decoded`() {
        assertEquals(null, NtagProtection.decode(byteArrayOf(0, 0, 0), cfg1(0x80)))
    }

    @Test
    fun `a password text offers the hex reading and the character reading`() {
        val both = NtagProtection.passwordCandidates("12345678")
        assertEquals(2, both.size)
        assertEquals(listOf<Byte>(0x12, 0x34, 0x56, 0x78), both[0].map { it })
        assertEquals("1234", String(both[1]))

        val textOnly = NtagProtection.passwordCandidates("abcd")
        assertEquals(1, textOnly.size)
        assertEquals("abcd", String(textOnly[0]))

        assertTrue(NtagProtection.passwordCandidates("   ").isEmpty())
    }
}
