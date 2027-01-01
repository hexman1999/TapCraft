package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WriteFitTest {

    @Test
    fun `no card read means no write and no guessed capacity`() {
        val fit = WriteFit.check(payloadBytes = 40, capacityBytes = null)
        assertFalse(fit.fits)
        assertNull(fit.capacityBytes)
        assertTrue(fit.problem!!.contains("Read a card first"))
    }

    @Test
    fun `a message bigger than the card names both numbers and the excess`() {
        val fit = WriteFit.check(payloadBytes = 900, capacityBytes = 716)
        assertFalse(fit.fits)
        assertTrue(fit.problem!!.contains("900 B"))
        assertTrue(fit.problem!!.contains("716 B"))
        assertTrue(fit.problem!!.contains("184 B too much"))
    }

    @Test
    fun `a message that fits only into a full card is refused with the used bytes`() {
        val fit = WriteFit.check(payloadBytes = 40, capacityBytes = 100, usedBytes = 80)
        assertFalse(fit.fits)
        assertEquals(20, fit.freeBytes)
        assertTrue(fit.problem!!.contains("20 B is free"))
    }

    @Test
    fun `a message that fits has no problem to report`() {
        val fit = WriteFit.check(payloadBytes = 40, capacityBytes = 716, usedBytes = 0)
        assertTrue(fit.fits)
        assertEquals(716, fit.freeBytes)
        assertNull(fit.problem)
    }
}
