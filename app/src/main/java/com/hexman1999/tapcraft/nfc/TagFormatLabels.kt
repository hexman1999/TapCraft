package com.hexman1999.tapcraft.nfc

/**
 * Human labels for the NDEF mapping of a tag.
 *
 * `Ndef.getType()` only knows the four NFC Forum types, and cards that carry NDEF without being
 * one of them (MIFARE Classic, most notably) fall through. Deciding the label from the tag's
 * technology list keeps the subtitle consistent with the chip name instead of asserting a
 * specific wrong standard.
 */
object TagFormatLabels {

    fun fallbackNdefLabel(
        hasMifareClassic: Boolean,
        hasNfcV: Boolean,
        hasNfcF: Boolean,
        hasIsoDep: Boolean,
        hasNfcB: Boolean,
        hasNfcA: Boolean
    ): String = when {
        hasMifareClassic -> "NDEF on MIFARE Classic (ISO/IEC 14443-A)"
        hasNfcV -> "ISO/IEC 15693 / Type 5"
        hasNfcF -> "FeliCa (NFC Forum Type 3)"
        hasIsoDep -> "ISO/IEC 14443-4 (Type 4)"
        hasNfcB -> "ISO/IEC 14443-3B"
        hasNfcA -> "ISO/IEC 14443-3A (Type 2)"
        else -> "NDEF (unknown mapping)"
    }
}
