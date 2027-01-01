package com.hexman1999.tapcraft.data.codec

import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskPayloadValidatorTest {

    private fun task(type: TaskType, p1: String = "", p2: String = "") =
        AutomationTask(type = type, param1 = p1, param2 = p2)

    private fun validate(vararg tasks: AutomationTask) = TaskPayloadValidator.validate(tasks.toList())

    @Test
    fun `plain stack passes validation`() {
        val result = validate(
            task(TaskType.SHOW_ALERT, "hello"),
            task(TaskType.OPEN_URL, "https://example.com"),
            task(TaskType.SET_MEDIA_VOLUME, "40")
        )
        assertEquals(0, result.rejected.size)
        assertEquals(3, result.accepted.size)
    }

    @Test
    fun `non http url is rejected`() {
        val result = validate(task(TaskType.OPEN_URL, "javascript:alert(1)"))
        assertTrue(result.isEmpty)
        assertEquals(1, result.rejected.size)
    }

    @Test
    fun `webhook with a file scheme is rejected`() {
        val result = validate(task(TaskType.HTTP_WEBHOOK, "file:///etc/passwd"))
        assertTrue(result.isEmpty)
    }

    @Test
    fun `package name cannot carry a class or a path`() {
        assertTrue(validate(task(TaskType.LAUNCH_APP, "com.android.settings")).accepted.size == 1)
        assertTrue(validate(task(TaskType.LAUNCH_APP, "com.android.settings/.Main")).isEmpty)
        assertTrue(validate(task(TaskType.LAUNCH_APP, "../../data")).isEmpty)
    }

    @Test
    fun `volume out of range is rejected`() {
        assertTrue(validate(task(TaskType.SET_RING_VOLUME, "140")).isEmpty)
        assertTrue(validate(task(TaskType.SET_RING_VOLUME, "abc")).isEmpty)
    }

    @Test
    fun `alarm time must be HH colon MM`() {
        assertTrue(validate(task(TaskType.SET_ALARM, "07:30")).accepted.size == 1)
        assertTrue(validate(task(TaskType.SET_ALARM, "7")).isEmpty)
    }

    @Test
    fun `control characters are stripped from parameters`() {
        val result = validate(task(TaskType.SPEAK_TEXT, "hello\u0000\u0007world"))
        assertEquals(1, result.accepted.size)
        assertEquals("hello  world", result.accepted.first().param1)
    }

    @Test
    fun `oversized parameter is rejected`() {
        val result = validate(task(TaskType.SPEAK_TEXT, "a".repeat(TaskPayloadValidator.MAX_PARAM_LENGTH + 1)))
        assertTrue(result.isEmpty)
    }

    @Test
    fun `stack larger than the cap is truncated with a rejection`() {
        val tasks = (0..TaskPayloadValidator.MAX_TASKS).map { task(TaskType.SHOW_ALERT, "msg $it") }
        val result = TaskPayloadValidator.validate(tasks)
        assertEquals(TaskPayloadValidator.MAX_TASKS, result.accepted.size)
        assertEquals(1, result.rejected.size)
    }

    @Test
    fun `payload larger than the byte cap is rejected`() {
        val huge = "a".repeat(TaskPayloadValidator.MAX_PAYLOAD_BYTES + 1)
        val result = TaskPayloadValidator.validate(huge, listOf(task(TaskType.SPEAK_TEXT, "hi")))
        assertTrue(result.isEmpty)
    }
}
