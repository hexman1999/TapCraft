package com.hexman1999.tapcraft.nfc

import android.nfc.TagLostException
import java.io.IOException

/**
 * Turns the failures the NFC stack throws into something a person can act on.
 *
 * A bare exception message ("transceive failed", "unknown error") tells neither the user nor
 * whoever they report it to what happened. Every message here names the operation, the command that
 * was sent and the technologies the tag advertises, so a failure can be diagnosed from the report.
 */
object NfcErrors {

    data class Context(
        val operation: String,
        val command: String? = null,
        val techs: List<String> = emptyList(),
        val chip: String? = null
    ) {
        val target: String
            get() = listOfNotNull(
                chip,
                if (techs.isEmpty()) null else techs.joinToString("/") { it.substringAfterLast('.') }
            )
                .joinToString(" · ")
                .ifEmpty { "unknown chip" }
    }

    fun describe(context: Context, error: Throwable?): String {
        val raw = error?.message?.trim().orEmpty()
        val text = raw.lowercase()
        val where = " (${context.operation} · ${context.target})"

        if (error is TagLostException || text.contains("tag was lost") || text.contains("tag lost")) {
            return "The tag left the reader's field during ${context.operation}. Nothing after that point " +
                "was written. Hold the tag still against the phone and try again$where."
        }
        if (text.contains("not supported") || text.contains("unsupported") || text.contains("no such command")) {
            return "This chip does not support ${context.command ?: "that command"}, so it was not performed$where."
        }
        if (text.contains("transceive failed") || text.contains("transceive")) {
            return buildString {
                append("The chip did not answer ")
                append(context.command ?: "the command")
                append(". That usually means the command is not one this chip understands, or the tag ")
                append("moved during the exchange$where.")
                if (context.command != null) append(" No page or block was changed by that command.")
            }
        }
        if (error is SecurityException) {
            return "Android refused NFC access during ${context.operation}. Check that NFC is on and the app " +
                "is allowed to use it$where."
        }
        if (error is IOException) {
            return "The connection to the tag dropped during ${context.operation}: " +
                "${raw.ifEmpty { "no answer from the tag" }}$where."
        }
        return "Could not finish ${context.operation}" +
            (if (raw.isEmpty()) "" else ": $raw") + where + "."
    }
}
