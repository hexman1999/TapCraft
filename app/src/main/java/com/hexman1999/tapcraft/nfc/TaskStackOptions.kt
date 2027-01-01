package com.hexman1999.tapcraft.nfc

/**
 * How a stack of tasks runs, as opposed to what it runs.
 *
 * A tag stack that opens settings screens needs a moment between steps or the screens fight each
 * other, and a stack whose first step failed usually should not carry on through the rest. Both
 * live here as pure functions so the behaviour can be tested without a device.
 */
object TaskStackOptions {

    /** The longest pause the settings offer between two tasks. */
    const val MAX_DELAY_MS = 3000

    /** Steps the delay chips offer, in milliseconds. */
    val DELAY_CHOICES = listOf(0, 250, 500, 1000, 2000)

    fun clampDelay(requestedMs: Int): Int = requestedMs.coerceIn(0, MAX_DELAY_MS)

    /** A log line is a failure when the executor marked it with a cross. */
    fun isFailure(logLine: String): Boolean = logLine.trimStart().startsWith("✗")

    /**
     * Whether the stack should stop before the next task: only when the user asked it to and the
     * previous line is a failure.
     */
    fun shouldStop(stopOnError: Boolean, lastLogLine: String?): Boolean =
        stopOnError && lastLogLine != null && isFailure(lastLogLine)

    /** The line added to a stopped stack so the reason is visible in the log. */
    fun stoppedLine(remaining: Int): String =
        if (remaining <= 0) "" else "Stopped after a failure · $remaining task(s) not run"
}
