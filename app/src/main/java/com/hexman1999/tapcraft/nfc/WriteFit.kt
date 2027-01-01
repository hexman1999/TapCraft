package com.hexman1999.tapcraft.nfc

/**
 * Whether a composed NDEF message fits the card in the user's hand.
 *
 * The answer is only allowed to come from a card that was actually read: guessing a capacity from
 * the message size made every queue look like it almost fit, which is how a write fails at the
 * last moment instead of before it starts.
 */
object WriteFit {

    data class Fit(
        val fits: Boolean,
        val capacityBytes: Int?,
        val freeBytes: Int?,
        /** Plain words for the user, or null when the message fits. */
        val problem: String?
    )

    fun check(payloadBytes: Int, capacityBytes: Int?, usedBytes: Int? = null): Fit {
        if (capacityBytes == null || capacityBytes <= 0) {
            return Fit(
                fits = false,
                capacityBytes = null,
                freeBytes = null,
                problem = "Read a card first: this app will not write without knowing how much room " +
                    "the card has. The message is $payloadBytes B."
            )
        }
        val used = usedBytes ?: 0
        val free = (capacityBytes - used).coerceAtLeast(0)
        return when {
            payloadBytes > capacityBytes -> Fit(
                fits = false,
                capacityBytes = capacityBytes,
                freeBytes = free,
                problem = "The message is $payloadBytes B and this card holds $capacityBytes B: " +
                    "${payloadBytes - capacityBytes} B too much."
            )
            payloadBytes > free -> Fit(
                fits = false,
                capacityBytes = capacityBytes,
                freeBytes = free,
                problem = "The card holds $capacityBytes B and $used B of it is already written, " +
                    "so only $free B is free. The message is $payloadBytes B."
            )
            else -> Fit(true, capacityBytes, free, null)
        }
    }
}
