package com.hexman1999.tapcraft.nfc

import android.nfc.tech.MifareClassic

/**
 * Works out how a password becomes a six-byte MIFARE key, without writing anything.
 *
 * Another app's password field is a text box: the bytes on the card are whatever that app made of
 * the text. Rather than guess, this tries the plausible readings of the text once each, on Key A and
 * then Key B, and stops at the first that authenticates. The winning reading is reported and
 * remembered, so setting or removing a password later uses the same scheme.
 */
object MifareKeyProbe {

    data class Candidate(val label: String, val key: ByteArray)

    /** A hard cap: a mistyped password gets a few tries, not an unlimited stream of them. */
    const val MAX_ATTEMPTS = 12

    private fun padAscii(input: String, pad: Byte): ByteArray {
        val ascii = input.toByteArray(Charsets.UTF_8)
        val six = if (ascii.size >= 6) ascii.copyOf(6) else ascii + ByteArray(6 - ascii.size) { pad }
        return six
    }

    private fun digitsAsHex(input: String): ByteArray? {
        val clean = input.trim()
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        if (!clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        val bytes = ByteArray(clean.length / 2) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        return if (bytes.size >= 6) bytes.copyOf(6) else bytes + ByteArray(6 - bytes.size)
    }

    /**
     * The readings of a typed password that a card could hold, in the order they are tried. The
     * order matters: the simplest interpretations first, the ones that need a longer string later.
     */
    fun candidates(input: String): List<Candidate> {
        val clean = input.trim()
        if (clean.isEmpty()) return emptyList()
        val out = ArrayList<Candidate>()
        out.add(Candidate("four characters, padded with FF", padAscii(clean, 0xFF.toByte())))
        out.add(Candidate("four characters, padded with 00", padAscii(clean, 0x00)))
        digitsAsHex(clean)?.let { out.add(Candidate("digits read as hex bytes, padded with 00", it)) }
        if (clean.replace(":", "").replace(" ", "").length == 12) {
            MifareClassicReader.parseKey(clean)?.let {
                out.add(Candidate("twelve hex digits read as the key", it))
            }
        }
        out.add(Candidate("characters, padded with spaces", padAscii(clean, 0x20)))
        return out
    }

    data class Attempt(val keyType: String, val label: String)

    data class Result(
        val sector: Int,
        val opened: Attempt?,
        val attempts: Int,
        val message: String
    )

    /**
     * Tries each reading once on Key A and once on Key B. Read-only: authenticating does not change
     * the card, and nothing here writes a block.
     */
    fun probe(card: MifareClassic, sector: Int, password: String): Result {
        val candidates = candidates(password)
        if (candidates.isEmpty()) {
            return Result(sector, null, 0, "Type the password first.")
        }
        var attempts = 0
        for (candidate in candidates) {
            for ((type, auth) in listOf(
                "Key A" to { key: ByteArray -> card.authenticateSectorWithKeyA(sector, key) },
                "Key B" to { key: ByteArray -> card.authenticateSectorWithKeyB(sector, key) }
            )) {
                if (attempts >= MAX_ATTEMPTS) {
                    return Result(
                        sector,
                        null,
                        attempts,
                        "Sector $sector: none of the first $attempts tries opened it. Nothing was written, and the card is unchanged."
                    )
                }
                attempts++
                // A refused authentication halts the card, so each try starts from a fresh
                // selection; otherwise the first wrong shape would poison every try after it.
                MifareClassicReader.reselect(card)
                val ok = runCatching { auth(candidate.key) }.getOrDefault(false)
                if (ok) {
                    val note = if (type == "Key A") {
                        MifareTrailer.keyBAuthenticationNote(
                            runCatching { card.readBlock(sector * MifareClassicReader.blocksInSector(sector, card.size == 4096) + 3) }.getOrNull()
                        )
                    } else null
                    return Result(
                        sector,
                        Attempt(type, candidate.label),
                        attempts,
                        "Sector $sector opened with $type when the password was read as ${candidate.label}. " +
                            "That is how this app will treat this password on this card from now on." +
                            (note?.let { " $it" } ?: "")
                    )
                }
            }
        }
        return Result(
            sector,
            null,
            attempts,
            "Sector $sector: none of the $attempts readings opened it with Key A or Key B. Either the " +
                "password on this card is not this text in any of the shapes this app tries, or the key is " +
                "Key B and this configuration hides it from being used. Nothing was changed."
        )
    }
}
