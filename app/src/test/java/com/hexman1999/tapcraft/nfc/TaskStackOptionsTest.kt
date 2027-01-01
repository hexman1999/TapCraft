package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskStackOptionsTest {

    @Test
    fun `delay is clamped to what the settings allow`() {
        assertEquals(0, TaskStackOptions.clampDelay(-500))
        assertEquals(500, TaskStackOptions.clampDelay(500))
        assertEquals(TaskStackOptions.MAX_DELAY_MS, TaskStackOptions.clampDelay(60_000))
    }

    @Test
    fun `only a marked failure counts as a failure`() {
        assertTrue(TaskStackOptions.isFailure("✗ Set volume: no audio stream"))
        assertFalse(TaskStackOptions.isFailure("✓ Launched com.example"))
        assertFalse(TaskStackOptions.isFailure("No enabled tasks in this stack."))
    }

    @Test
    fun `a stack stops only when the user asked and the step failed`() {
        assertTrue(TaskStackOptions.shouldStop(true, "✗ Open URL: bad address"))
        assertFalse(TaskStackOptions.shouldStop(false, "✗ Open URL: bad address"))
        assertFalse(TaskStackOptions.shouldStop(true, "✓ Launched app"))
        assertFalse(TaskStackOptions.shouldStop(true, null))
    }

    @Test
    fun `the stopped line says how many tasks were skipped`() {
        assertTrue(TaskStackOptions.stoppedLine(3).contains("3 task(s) not run"))
        assertEquals("", TaskStackOptions.stoppedLine(0))
    }
}
