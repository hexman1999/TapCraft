package com.hexman1999.tapcraft.data.codec

import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.TaskType

/**
 * Validates an automation stack that did not come from this app's own editor.
 *
 * A task payload can arrive from a scanned tag or an imported file, so its contents are
 * untrusted input. Nothing here executes anything: the caller decides what to do with the
 * accepted tasks after the user has seen them.
 */
object TaskPayloadValidator {

    /** Upper bound on how many tasks one external payload may contain. */
    const val MAX_TASKS = 25

    /** Upper bound on a single task parameter, in characters. */
    const val MAX_PARAM_LENGTH = 512

    /** Upper bound on the raw task payload, in bytes. */
    const val MAX_PAYLOAD_BYTES = 8 * 1024

    data class Rejection(val index: Int, val reason: String)

    data class Result(
        val accepted: List<AutomationTask>,
        val rejected: List<Rejection>
    ) {
        val isEmpty: Boolean get() = accepted.isEmpty()
    }

    private val PACKAGE_NAME = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    private val PHONE_NUMBER = Regex("^\\+?[0-9 ()\\-]{3,20}$")
    private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$")
    private val TIME_OF_DAY = Regex("^([01]?[0-9]|2[0-3]):[0-5][0-9]$")
    private val HTTP_URL = Regex("^https?://[^\\s]+$", RegexOption.IGNORE_CASE)
    private val CONTROL_CHARS = Regex("[\\u0000-\\u001F\\u007F]")

    fun validate(rawPayload: String, tasks: List<AutomationTask>): Result {
        if (rawPayload.toByteArray(Charsets.UTF_8).size > MAX_PAYLOAD_BYTES) {
            return Result(emptyList(), listOf(Rejection(0, "Payload is larger than $MAX_PAYLOAD_BYTES bytes")))
        }
        return validate(tasks)
    }

    fun validate(tasks: List<AutomationTask>): Result {
        val rejected = mutableListOf<Rejection>()
        val accepted = mutableListOf<AutomationTask>()
        tasks.forEachIndexed { index, task ->
            if (accepted.size >= MAX_TASKS) {
                rejected.add(Rejection(index, "More than $MAX_TASKS tasks in one payload"))
                return@forEachIndexed
            }
            val problem = problemWith(task)
            if (problem != null) {
                rejected.add(Rejection(index, problem))
            } else {
                accepted.add(
                    task.copy(
                        param1 = sanitize(task.param1),
                        param2 = sanitize(task.param2)
                    )
                )
            }
        }
        return Result(accepted, rejected)
    }

    private fun problemWith(task: AutomationTask): String? {
        if (task.param1.length > MAX_PARAM_LENGTH || task.param2.length > MAX_PARAM_LENGTH) {
            return "Parameter is longer than $MAX_PARAM_LENGTH characters"
        }
        val p1 = task.param1.trim()
        val p2 = task.param2.trim()
        return when (task.type) {
            TaskType.OPEN_URL ->
                if (HTTP_URL.matches(withScheme(p1))) null else "Only http and https links can be opened"
            TaskType.HTTP_WEBHOOK ->
                if (HTTP_URL.matches(p1)) null else "Webhook URL must start with http:// or https://"
            TaskType.LAUNCH_APP ->
                if (PACKAGE_NAME.matches(p1)) null else "Not a valid Android package name"
            TaskType.DIAL_NUMBER, TaskType.COMPOSE_SMS ->
                if (PHONE_NUMBER.matches(p1)) null else "Not a valid phone number"
            TaskType.COMPOSE_EMAIL ->
                if (EMAIL.matches(p1)) null else "Not a valid email address"
            TaskType.SET_MEDIA_VOLUME, TaskType.SET_RING_VOLUME, TaskType.SET_ALARM_VOLUME ->
                if (p1.toIntOrNull()?.let { it in 0..100 } == true) null else "Volume must be a number from 0 to 100"
            TaskType.VIBRATE ->
                if (p1.toLongOrNull()?.let { it in 40..2000 } == true) null else "Vibration must be 40-2000 ms"
            TaskType.DELAY ->
                if (p1.toLongOrNull()?.let { it in 50..10000 } == true) null else "Delay must be 50-10000 ms"
            TaskType.SET_TIMER ->
                if (p1.toIntOrNull()?.let { it in 1..86400 } == true) null else "Timer must be 1-86400 seconds"
            TaskType.SET_ALARM ->
                if (TIME_OF_DAY.matches(p1)) null else "Alarm time must be HH:MM"
            TaskType.TOGGLE_FLASHLIGHT ->
                if (p1.isEmpty() || p1.uppercase() in setOf("ON", "OFF", "TOGGLE")) null else "Flashlight mode must be ON, OFF or TOGGLE"
            TaskType.MEDIA_PLAY_PAUSE, TaskType.MEDIA_NEXT,
            TaskType.OPEN_WIFI_SETTINGS, TaskType.OPEN_BLUETOOTH_SETTINGS,
            TaskType.OPEN_DISPLAY_SETTINGS, TaskType.OPEN_SOUND_SETTINGS ->
                if (p1.length <= 64) null else "Parameter is too long for this task"
            TaskType.SPEAK_TEXT, TaskType.COPY_CLIPBOARD, TaskType.OPEN_MAPS, TaskType.SHOW_ALERT ->
                if (p2.isEmpty()) null else "This task takes one parameter"
        }
    }

    private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

    private fun withScheme(url: String): String =
        if (SCHEME.containsMatchIn(url)) url else "https://$url"

    private fun sanitize(value: String): String = CONTROL_CHARS.replace(value, " ").trim()
}
