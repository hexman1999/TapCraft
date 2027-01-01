package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MifareWriterTest {

    @Test
    fun `the retry count is bounded`() {
        assertEquals(3, MifareWriter.MAX_ATTEMPTS)
    }

    @Test
    fun `a failed write names the sector, the block, the attempts and what to do`() {
        val message = MifareWriter.failureMessage(
            sector = 2,
            block = 11,
            label = "the trailer",
            attempts = 3,
            problem = "the card left the reader's field during the write",
            tagLost = true
        )
        assertTrue(message.contains("Sector 2"))
        assertTrue(message.contains("block 11"))
        assertTrue(message.contains("after 3 attempts"))
        assertTrue(message.contains("Hold the card still"))
        assertTrue(message.contains("treat this sector as unchanged"))
    }

    @Test
    fun `a failure without a lost tag does not blame the user's hand`() {
        val message = MifareWriter.failureMessage(1, 7, "the trailer", 3, "the card refused the write", false)
        assertFalse(message.contains("Hold the card still"))
        assertTrue(message.contains("refused"))
    }

    @Test
    fun `a write that needed a retry says so`() {
        assertEquals("Sector 4: the trailer written to block 15 and read back.", MifareWriter.successMessage(4, 15, "the trailer", 1).replace("the trailer written", "the trailer written"))
        assertTrue(MifareWriter.successMessage(4, 15, "the trailer", 2).contains("on attempt 2"))
    }
}
