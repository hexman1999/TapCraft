package com.hexman1999.tapcraft.nfc

import android.nfc.TagLostException
import android.nfc.tech.MifareClassic

/**
 * Block writes that survive a card moving in the field, and that never call a partial write a
 * success.
 *
 * A MIFARE block is written as one frame, and the card acknowledges it before programming the
 * EEPROM. A frame that is cut short is not written at all, but a field drop during the programming
 * can leave the block holding a mix of old and new bytes. There is no way to know which from the
 * protocol, so every write here is followed by a read-back, retried a bounded number of times, and
 * reported with the block, the attempt count and the state the sector is actually in.
 */
object MifareWriter {

    const val MAX_ATTEMPTS = 3

    data class Outcome(
        val ok: Boolean,
        val attempts: Int,
        val block: Int,
        /** True when the card left the field at some point: the user needs to hold it still. */
        val tagLost: Boolean,
        val message: String
    )

    /** The sentence a failed write ends with, kept pure so it can be tested and read. */
    fun failureMessage(
        sector: Int,
        block: Int,
        label: String,
        attempts: Int,
        problem: String,
        tagLost: Boolean
    ): String = buildString {
        append("Sector $sector: $label did not land on block $block after $attempts attempts ($problem). ")
        if (tagLost) append("Hold the card still against the phone until the app says it finished. ")
        append("Nothing is reported as written until it reads back, so treat this sector as unchanged until it is checked again.")
    }

    fun successMessage(sector: Int, block: Int, label: String, attempts: Int): String =
        "Sector $sector: $label written to block $block and read back" +
            (if (attempts > 1) " on attempt $attempts." else ".")

    private fun isTagLost(e: Throwable?): Boolean =
        e is TagLostException || (e?.message?.contains("lost", ignoreCase = true) == true)

    /**
     * Writes one block, then proves it by reading it back.
     *
     * [verify] receives the block read back and decides whether the write landed. The authentication
     * before each attempt is the caller's, because the key may have changed with the previous write.
     */
    fun writeVerified(
        card: MifareClassic,
        block: Int,
        data: ByteArray,
        sector: Int,
        label: String,
        authenticate: () -> Boolean,
        verify: (ByteArray) -> Boolean
    ): Outcome {
        var tagLost = false
        var lastProblem = "the card did not answer"
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                if (!authenticate()) {
                    return Outcome(
                        false,
                        attempt,
                        block,
                        tagLost,
                        "Sector $sector: the card refused authentication before writing $label, so nothing was written to block $block."
                    )
                }
                card.writeBlock(block, data)
                val readBack = card.readBlock(block)
                if (verify(readBack)) {
                    return Outcome(true, attempt, block, tagLost, successMessage(sector, block, label, attempt))
                }
                lastProblem = "the block read back as ${MifareClassicReader.formatBlock(readBack)}, which is not what was written"
            } catch (e: Exception) {
                if (isTagLost(e)) {
                    tagLost = true
                    lastProblem = "the card left the reader's field during the write"
                } else {
                    lastProblem = e.message ?: "the card stopped answering"
                }
            }
            if (attempt < MAX_ATTEMPTS) {
                // Give the field a moment and re-detect before trying again.
                runCatching { Thread.sleep(60L * attempt) }
                runCatching {
                    card.close()
                    card.connect()
                }
            }
        }
        return Outcome(
            false,
            MAX_ATTEMPTS,
            block,
            tagLost,
            failureMessage(sector, block, label, MAX_ATTEMPTS, lastProblem, tagLost)
        )
    }
}
