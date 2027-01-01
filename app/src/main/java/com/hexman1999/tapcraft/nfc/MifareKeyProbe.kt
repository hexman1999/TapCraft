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

    data class Candidate(val label: String, val key: ByteArray) {
        val keyHex: String get() = key.joinToString("") { "%02X".format(it) }
    }

    /** A hard cap: a mistyped password gets a few tries, not an unlimited stream of them. */
    const val MAX_ATTEMPTS = 56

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
     * The readings of a typed password that a card could hold, in the order they are tried.
     *
     * A password field is a text box and the card stores bytes, so every plausible transform is
     * here: the text itself in several paddings and orders, the hashes an app is likely to run it
     * through, the number it spells, its BCD form, the hex digits read as bytes, and the text
     * complemented or terminated differently. Whichever one authenticates is reported in hex, so
     * the transform is learned rather than assumed.
     *
     * NFC Tools' author has said publicly that the app uses the first bytes of the MD5 of the
     * password (it needs four for an NTAG21x), so the MD5 readings come right after the plain text.
     */
    fun candidates(input: String): List<Candidate> {
        val clean = input.trim()
        if (clean.isEmpty()) return emptyList()
        val ascii = clean.toByteArray(Charsets.UTF_8)
        val out = ArrayList<Candidate>()
        out.add(Candidate("characters, padded with 00", padTo6(ascii, 0x00)))
        out.add(Candidate("characters, padded with FF", padTo6(ascii, 0xFF.toByte())))
        out.add(Candidate("characters repeated to six bytes", ByteArray(6) { ascii[it % ascii.size] }))

        val md5 = digest("MD5", ascii)
        out.add(Candidate("first six bytes of the MD5 of the text", md5.copyOf(6)))
        out.add(Candidate("first four bytes of the MD5, padded with 00", padTo6(md5.copyOf(4), 0x00)))
        out.add(Candidate("first four bytes of the MD5, padded with FF", padTo6(md5.copyOf(4), 0xFF.toByte())))
        out.add(Candidate("last six bytes of the MD5 of the text", md5.copyOfRange(md5.size - 6, md5.size)))
        out.add(
            Candidate(
                "first six bytes of the MD5 of the text as UTF-16",
                digest("MD5", clean.toByteArray(Charsets.UTF_16LE)).copyOf(6)
            )
        )
        out.add(Candidate("first six bytes of the SHA-1 of the text", digest("SHA-1", ascii).copyOf(6)))
        out.add(Candidate("first six bytes of the SHA-256 of the text", digest("SHA-256", ascii).copyOf(6)))
        val md5Text = md5.joinToString("") { "%02X".format(it) }
        out.add(Candidate("the MD5 as text, first six characters", md5Text.substring(0, 6).toByteArray(Charsets.UTF_8)))

        val number = clean.toLongOrNull()
        if (number != null && number >= 0) {
            out.add(Candidate("number as a 32-bit big-endian word", word32(number, littleEndian = false)))
            out.add(Candidate("number as a 32-bit little-endian word", word32(number, littleEndian = true)))
            out.add(Candidate("digits as a big-endian integer", bigEndian6(number)))
            bcd(clean)?.let { out.add(Candidate("digits as BCD", it)) }
        }
        digitsAsHex(clean)?.let { out.add(Candidate("digits read as hex bytes, padded with 00", it)) }
        if (clean.replace(":", "").replace(" ", "").length == 12) {
            MifareClassicReader.parseKey(clean)?.let {
                out.add(Candidate("twelve hex digits read as the key", it))
            }
        }

        out.add(Candidate("characters, padded with spaces", padTo6(ascii, 0x20)))
        val rightAligned = ByteArray(6)
        val tail = if (ascii.size > 6) ascii.copyOfRange(ascii.size - 6, ascii.size) else ascii
        tail.copyInto(rightAligned, 6 - tail.size)
        out.add(Candidate("characters right-aligned, padded with 00", rightAligned))
        out.add(Candidate("characters reversed", padTo6(ascii.reversedArray(), 0x00)))
        out.add(Candidate("characters as UTF-16 big-endian", padTo6(clean.toByteArray(Charsets.UTF_16BE), 0x00)))
        out.add(Candidate("characters as UTF-16 little-endian", padTo6(clean.toByteArray(Charsets.UTF_16LE), 0x00)))
        out.add(
            Candidate(
                "characters complemented",
                padTo6(ByteArray(ascii.size) { (ascii[it].toInt().inv() and 0xFF).toByte() }, 0x00)
            )
        )
        out.add(Candidate("characters, padded with 0D", padTo6(ascii, 0x0D)))
        out.add(Candidate("characters, padded with AA", padTo6(ascii, 0xAA.toByte())))
        return out
    }

    private fun padTo6(bytes: ByteArray, pad: Byte): ByteArray =
        if (bytes.size >= 6) bytes.copyOf(6) else bytes + ByteArray(6 - bytes.size) { pad }

    /** The number a password spells, as a six-byte big-endian value. */
    private fun bigEndian6(value: Long): ByteArray {
        val out = ByteArray(6)
        var v = value
        for (i in 5 downTo 0) {
            out[i] = (v and 0xFF).toByte()
            v = v shr 8
        }
        return out
    }

    /** The same number as a 32-bit word, big-endian and little-endian, in a six-byte key. */
    private fun word32(value: Long, littleEndian: Boolean): ByteArray {
        val out = ByteArray(6)
        val v = value and 0xFFFFFFFFL
        val bytes = byteArrayOf(
            ((v shr 24) and 0xFF).toByte(), ((v shr 16) and 0xFF).toByte(),
            ((v shr 8) and 0xFF).toByte(), (v and 0xFF).toByte()
        )
        if (littleEndian) out[0] = bytes[3]
        if (littleEndian) out[1] = bytes[2]
        if (littleEndian) out[2] = bytes[1]
        if (littleEndian) out[3] = bytes[0]
        if (!littleEndian) {
            out[2] = bytes[0]
            out[3] = bytes[1]
            out[4] = bytes[2]
            out[5] = bytes[3]
        }
        return out
    }

    /** Each decimal digit as one nibble: "1234" becomes 12 34. */
    private fun bcd(input: String): ByteArray? {
        if (input.isEmpty() || input.length % 2 != 0 || !input.all { it.isDigit() }) return null
        val out = ByteArray(input.length / 2) { i ->
            (((input[i * 2] - '0') shl 4) or (input[i * 2 + 1] - '0')).toByte()
        }
        return padTo6(out, 0x00)
    }

    private fun digest(algorithm: String, bytes: ByteArray): ByteArray =
        java.security.MessageDigest.getInstance(algorithm).digest(bytes)


    data class Attempt(val keyType: String, val label: String, val keyHex: String)

    /** What the card said to one candidate on one key type. */
    enum class Outcome { OPENED, REFUSED, NOT_TRIED }

    /** One try: which candidate, as which key, and what came back. */
    data class Trace(val keyType: String, val label: String, val keyHex: String, val outcome: Outcome)

    data class Result(
        val sector: Int,
        val opened: Attempt?,
        val attempts: Int,
        val message: String,
        val trace: List<Trace> = emptyList()
    )

    /**
     * The tries as report lines: one per candidate, with its label, its six bytes and the answer
     * from each key type. A report that only says "nothing opened it" leaves the reader guessing
     * which shapes were actually tried, which is the one thing worth knowing here.
     */
    fun traceLines(trace: List<Trace>): List<String> =
        trace.groupBy { it.label to it.keyHex }.map { (candidate, tries) ->
            val answers = tries.joinToString(", ") { tried ->
                "${tried.keyType} " + when (tried.outcome) {
                    Outcome.OPENED -> "OPENED the sector"
                    Outcome.REFUSED -> "refused"
                    Outcome.NOT_TRIED -> "not tried, the card stopped answering"
                }
            }
            "  \"${candidate.first}\" (${candidate.second}): $answers"
        }

    /** The whole probe as report text: a heading, then one line per candidate. */
    fun reportSection(result: Result): List<String> {
        if (result.trace.isEmpty()) return emptyList()
        return listOf(
            "Probe of sector ${result.sector} with a typed password (read-only, ${result.attempts} tries):"
        ) + traceLines(result.trace)
    }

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
        var inconclusive = 0
        val trace = ArrayList<Trace>()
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
                        "Sector $sector: none of the first $attempts tries opened it. Nothing was written, and the card is unchanged.",
                        trace
                    )
                }
                // A refused authentication halts the card, so each try starts from a fresh
                // selection; otherwise the first wrong shape would poison every try after it.
                // One retry covers a card that slipped out of the field for a moment. If it still
                // does not come back, this try says nothing about the password: it is counted as
                // inconclusive, and nothing is authenticated into a card that is not selected.
                if (!MifareClassicReader.reselect(card) && !MifareClassicReader.reselect(card)) {
                    inconclusive++
                    trace.add(Trace(type, candidate.label, candidate.keyHex, Outcome.NOT_TRIED))
                    continue
                }
                attempts++
                val ok = runCatching { auth(candidate.key) }.getOrDefault(false)
                trace.add(
                    Trace(
                        type,
                        candidate.label,
                        candidate.keyHex,
                        if (ok) Outcome.OPENED else Outcome.REFUSED
                    )
                )
                if (ok) {
                    val note = if (type == "Key A") {
                        MifareTrailer.keyBAuthenticationNote(
                            runCatching { card.readBlock(MifareClassicReader.trailerBlockOf(sector, card.size == 4096)) }.getOrNull()
                        )
                    } else null
                    return Result(
                        sector,
                        Attempt(type, candidate.label, candidate.keyHex),
                        attempts,
                        "Sector $sector opened with $type when the password was read as ${candidate.label} " +
                            "(${candidate.keyHex}). That is how this app will treat this password on this card " +
                            "from now on." +
                            (note?.let { " $it" } ?: ""),
                        trace
                    )
                }
            }
        }
        if (attempts == 0) {
            return Result(
                sector,
                null,
                0,
                "Sector $sector: the card stopped answering before any reading could be tried. " +
                    "This is not a verdict on the password. Tap the card again to run the check.",
                trace
            )
        }
        val missed = if (inconclusive == 0) "" else
            " $inconclusive of the tries could not run because the card stopped answering, so this " +
                "is not a complete answer: tap it again."
        return Result(
            sector,
            null,
            attempts,
            "Sector $sector: none of the $attempts readings opened it with Key A or Key B. Either the " +
                "password on this card is not this text in any of the shapes this app tries, or the key is " +
                "Key B and this configuration hides it from being used. Nothing was changed.$missed",
            trace
        )
    }
}
