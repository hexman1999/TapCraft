package com.hexman1999.tapcraft.nfc

import android.nfc.tech.MifareClassic

/**
 * Write protection for a MIFARE Classic: the card keeps reading with the public key, and writing it
 * needs a key the user sets.
 *
 * Key A stays the public NFC Forum key, so the card is still an NDEF tag and tapping it still opens
 * what is on it. Key B becomes the user's key, and the access bits require Key B for every write,
 * the sector trailer included.
 *
 * The invariant that makes this safe: every trailer written here keeps the trailer itself writable
 * with a key that is known after the write (Key B), and never changes Key A away from the public
 * one. A forgotten key therefore costs write access, never the card: the data stays readable with
 * Key A and the protection can be undone by anyone holding Key B, which the app stores and shows.
 */
object MifareWriteProtect {

    /** Public NFC Forum Key A: kept on every sector so the card keeps reading. */
    const val NDEF_KEY_A = "D3F7D3F7D3F7"

    /**
     * MIFARE Classic access bits, from the three C1/C2/C3 masks (one bit per block in the sector).
     *
     * The bytes store each condition bit with its complement, which is why an inconsistent
     * combination is refused by the card itself. The two known-good settings are the checks:
     * FF 07 80 69 is the transport configuration and 7F 07 88 is the NFC Forum NDEF one.
     */
    fun accessBytes(c1: Int, c2: Int, c3: Int): ByteArray {
        val inv1 = c1.inv() and 0x0F
        val inv2 = c2.inv() and 0x0F
        val inv3 = c3.inv() and 0x0F
        return byteArrayOf(
            ((inv2 shl 4) or inv1).toByte(),
            ((c1 shl 4) or inv3).toByte(),
            ((c3 shl 4) or c2).toByte()
        )
    }

    /** Reads the three masks back out of the stored bytes. */
    fun masks(access: ByteArray): Triple<Int, Int, Int> {
        require(access.size >= 3)
        val b6 = access[0].toInt() and 0xFF
        val b7 = access[1].toInt() and 0xFF
        val b8 = access[2].toInt() and 0xFF
        return Triple((b7 shr 4) and 0x0F, b8 and 0x0F, (b8 shr 4) and 0x0F)
    }

    /**
     * Data blocks: read with Key A or B, write with Key B only. Trailer bits 011: the keys and the
     * access bits stay writable with Key B, which is what makes the protection removable.
     *
     * MF1S50 Table 7 gives the trailer bits 100 an access-bits write of "never": that setting
     * protects the data just as well, but the moment it is written the access bits can never be
     * changed again, so the protection could never be undone. It is not written here.
     */
    val WRITE_PROTECT_ACCESS: ByteArray = accessBytes(c1 = 0x7, c2 = 0x8, c3 = 0x8)

    /**
     * The one-way setting an earlier build of this app wrote (F0 FF 00, trailer bits 100). Kept only
     * so a card that carries it can be recognised and told the truth: it cannot be undone.
     */
    val ONE_WAY_ACCESS: ByteArray = byteArrayOf(0xF0.toByte(), 0xFF.toByte(), 0x00)

    /**
     * Who may rewrite the access bits of a trailer, or null when nobody ever may again.
     *
     * MF1S50 Table 7: only the trailer bits 001 (Key A), 011 and 101 (Key B) allow the access bits
     * to be written. Every other combination freezes them for the life of the card.
     */
    fun accessBitsWriter(trailerBits: Int): String? = when (trailerBits) {
        0b001 -> "A"
        0b011, 0b101 -> "B"
        else -> null
    }

    /** The NFC Forum trailer: readable and writable with either key, the state a card ships in. */
    val PUBLIC_ACCESS: ByteArray = accessBytes(c1 = 0x0, c2 = 0x8, c3 = 0x8)

    const val NDEF_GPB: Byte = 0x40

    /**
     * Everything a sector trailer is made of, in one place.
     *
     * Which key goes where and which access bits are written is a data decision, not code: matching
     * another app's bytes means adding a profile here, not editing the write path.
     */
    data class ProtectionProfile(
        val name: String,
        val keyAHex: String,
        /** Null means the user's key, which is the Key B of the protected profile. */
        val keyBHex: String?,
        val access: ByteArray,
        val gpb: Byte
    ) {
        fun keyA(): ByteArray = MifareClassicReader.parseKey(keyAHex)!!
    }

    /** The state a card is in when it reads and writes with the public key. */
    val PUBLIC_PROFILE = ProtectionProfile(
        name = "Public NDEF",
        keyAHex = NDEF_KEY_A,
        keyBHex = NDEF_KEY_A,
        access = PUBLIC_ACCESS,
        gpb = NDEF_GPB
    )

    /** Write protection: public Key A for reading, the user's key as Key B for writing. */
    val WRITE_PROTECT_PROFILE = ProtectionProfile(
        name = "Write protection",
        keyAHex = NDEF_KEY_A,
        keyBHex = null,
        access = WRITE_PROTECT_ACCESS,
        gpb = NDEF_GPB
    )

    /** Every profile this app may write. Matching another app is a new entry here. */
    val PROFILES: List<ProtectionProfile> = listOf(PUBLIC_PROFILE, WRITE_PROTECT_PROFILE)

    /** A password becomes a 6-byte MIFARE key: 12 hex digits, or text padded to six bytes. */
    fun parseKey(input: String): ByteArray? {
        val clean = input.trim()
        if (clean.isEmpty()) return null
        val hex = clean.replace(":", "").replace(" ", "").replace("-", "")
        if (hex.length == 12 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            return ByteArray(6) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        }
        val ascii = clean.toByteArray(Charsets.UTF_8)
        if (ascii.size > 6) return null
        return ascii + ByteArray(6 - ascii.size) { 0x20 }
    }

    /** Refuses keys that give no protection at all. */
    fun keyProblem(key: ByteArray): String? = when {
        key.size != 6 -> "A MIFARE key is 6 bytes."
        key.all { it == 0.toByte() } -> "An all-zero key protects nothing. Choose another."
        key.all { it == 0xFF.toByte() } -> "An all-FF key is the factory key. Choose another."
        key.contentEquals(MifareClassicReader.parseKey(NDEF_KEY_A)) ->
            "That is the public NFC key, which protects nothing. Choose another."
        key.contentEquals(MifareClassicReader.parseKey("A0A1A2A3A4A5")) ->
            "That is the public MAD key, which protects nothing. Choose another."
        else -> null
    }

    /**
     * The block a sector's trailer sits in, for the layout this card uses.
     *
     * A 4K card is not a uniform grid: sectors 0-31 hold four blocks each and sectors 32-39 hold
     * sixteen, so this path cannot work the block out from the sector number alone. The decision
     * lives in MifareClassicReader so every path and its test resolve the same block.
     */
    fun trailerBlockFor(sector: Int, is4k: Boolean): Int =
        MifareClassicReader.trailerBlockOf(sector, is4k)

    data class Step(val sector: Int, val ok: Boolean, val message: String)

    data class Result(val ok: Boolean, val steps: List<Step>, val message: String)

    private fun keyOpens(card: MifareClassic, sector: Int, key: ByteArray): Boolean =
        runCatching { card.authenticateSectorWithKeyA(sector, key) }.getOrDefault(false) ||
            runCatching { card.authenticateSectorWithKeyB(sector, key) }.getOrDefault(false)

    /**
     * The NDEF data sectors the MAD points at. A card without a readable MAD is refused rather
     * than guessed at: writing a trailer on the wrong sector is exactly how a card gets lost.
     */
    fun ndefSectors(card: MifareClassic): List<Int> {
        val madKey = MifareClassicReader.parseKey("A0A1A2A3A4A5") ?: return emptyList()
        if (!runCatching { card.authenticateSectorWithKeyA(0, madKey) }.getOrDefault(false)) return emptyList()
        val block1 = runCatching { card.readBlock(1) }.getOrNull() ?: return emptyList()
        val block2 = runCatching { card.readBlock(2) }.getOrNull() ?: return emptyList()
        val sectors = ArrayList<Int>()
        // Block 1 holds the AIDs of sectors 1..7, block 2 those of sectors 8..15, each as two bytes
        // with the application code first: E1 03 is the NFC Forum NDEF application.
        for (sector in 1..7) {
            val i = 2 + (sector - 1) * 2
            if (i + 1 < block1.size &&
                (block1[i].toInt() and 0xFF) == 0x03 && (block1[i + 1].toInt() and 0xFF) == 0xE1
            ) sectors.add(sector)
        }
        for (sector in 8..15) {
            val i = (sector - 8) * 2
            if (i + 1 < block2.size &&
                (block2[i].toInt() and 0xFF) == 0x03 && (block2[i + 1].toInt() and 0xFF) == 0xE1
            ) sectors.add(sector)
        }
        return sectors
    }

    /**
     * Puts write protection on, one sector at a time, verifying every sector before the next.
     *
     * Order per sector: keep the current trailer as a rollback image, write the protected trailer,
     * authenticate with the new Key B and read the trailer back, then authenticate with the public
     * Key A and read a data block to prove the card still reads. A failure rolls the sector back,
     * and a rollback that also fails stops everything with the sector named.
     */
    fun protect(card: MifareClassic, key: ByteArray): Result {
        val problem = keyProblem(key)
        if (problem != null) return Result(false, emptyList(), problem)
        val keyA = MifareClassicReader.parseKey(NDEF_KEY_A)!!
        val sectors = ndefSectors(card)
        if (sectors.isEmpty()) {
            return Result(
                false,
                emptyList(),
                "This card has no readable MIFARE directory, so there is no NDEF area to protect. " +
                    "Nothing was changed."
            )
        }
        val steps = ArrayList<Step>()
        for (sector in sectors) {
            val is4k = card.type == MifareClassic.TYPE_CLASSIC && card.size == 4096
            val trailerBlock = trailerBlockFor(sector, is4k)
            if (!keyOpens(card, sector, keyA)) {
                steps.add(Step(sector, false, "Sector $sector: the public key does not open it, so it was left alone."))
                return Result(false, steps, "Sector $sector cannot be opened with the public key. Stopped there; earlier sectors keep their new key.")
            }
            val rollback = runCatching { card.readBlock(trailerBlock) }.getOrNull()
            if (rollback == null || rollback.size != 16) {
                steps.add(Step(sector, false, "Sector $sector: the trailer could not be read, so it was left alone."))
                return Result(false, steps, "Sector $sector's trailer could not be read. Stopped there; nothing on it was changed.")
            }
            // Protecting writes a new set of access bits, so the trailer must still allow that.
            // Table 7: only 001 may be rewritten with Key A, which is the key this path holds.
            val decoded = MifareTrailer.decode(rollback)
            val writer = decoded?.let { accessBitsWriter(it.trailerBits) }
            if (decoded == null || writer == null) {
                steps.add(
                    Step(
                        sector,
                        false,
                        "Sector $sector: its access bits can never be rewritten again, so protecting it " +
                            "would be permanent. Left alone."
                    )
                )
                return Result(
                    false,
                    steps,
                    "Sector $sector is set so that its access bits can never change. Protecting it would " +
                        "lock that in for good, so nothing was written."
                )
            }
            if (writer != "A") {
                steps.add(
                    Step(
                        sector,
                        false,
                        "Sector $sector: only Key B may rewrite its access bits, and this app does not have that key."
                    )
                )
                return Result(
                    false,
                    steps,
                    "Sector $sector's access bits can only be rewritten with Key B, which this app does not " +
                        "have. Nothing was written."
                )
            }
            val gpb = rollback[9]
            val profile = WRITE_PROTECT_PROFILE
            val trailer = profile.keyA() + profile.access + byteArrayOf(gpb) + key
            val ok = runCatching {
                card.writeBlock(trailerBlock, trailer)
                // The proof of the write is taken with the key that was just set: on a protected
                // card Key A may no longer be allowed to read the trailer, so Key A cannot be the
                // witness for this.
                MifareClassicReader.reselect(card)
                val proved = card.authenticateSectorWithKeyB(sector, key) &&
                    card.readBlock(trailerBlock).copyOfRange(6, 10)
                        .contentEquals(profile.access + gpb)
                // Then the card must still read with the public key: that is the point of this
                // variant, and it is checked on a data block, which Key A can always read.
                MifareClassicReader.reselect(card)
                val stillReads = card.authenticateSectorWithKeyA(sector, keyA) &&
                    runCatching { card.readBlock(MifareClassicReader.firstBlockOf(sector, is4k)) }.isSuccess
                proved && stillReads
            }.getOrDefault(false)
            if (!ok) {
                val rolledBack = runCatching {
                    keyOpens(card, sector, key) || keyOpens(card, sector, keyA)
                }.getOrDefault(false) && runCatching {
                    card.writeBlock(trailerBlock, rollback)
                    keyOpens(card, sector, keyA) &&
                        card.readBlock(trailerBlock).copyOfRange(6, 10)
                            .contentEquals(rollback.copyOfRange(6, 10))
                }.getOrDefault(false)
                steps.add(
                    Step(
                        sector,
                        false,
                        if (rolledBack) "Sector $sector: verification failed and the original trailer was restored."
                        else "Sector $sector: verification failed and the restore did not confirm. Stop and check the card with a key you know."
                    )
                )
                return Result(
                    false,
                    steps,
                    if (rolledBack) "Sector $sector did not verify, so it was put back as it was. Stopped there."
                    else "Sector $sector did not verify and could not be confirmed as restored. Stopped there."
                )
            }
            steps.add(Step(sector, true, "Sector $sector: writes now need the key, reads still work with the public key."))
        }
        return Result(
            true,
            steps,
            "Write protection is on for ${sectors.size} NDEF sector(s). The card still reads and taps as before; " +
                "changing it needs the key."
        )
    }

    /** Puts the public NDEF trailer back on every NDEF sector, after proving the key opens it. */
    fun unprotect(card: MifareClassic, key: ByteArray): Result {
        val keyA = MifareClassicReader.parseKey(NDEF_KEY_A)!!
        val sectors = ndefSectors(card)
        if (sectors.isEmpty()) {
            return Result(false, emptyList(), "This card has no readable MIFARE directory, so there is no NDEF area to restore.")
        }
        val steps = ArrayList<Step>()
        for (sector in sectors) {
            val is4k = card.type == MifareClassic.TYPE_CLASSIC && card.size == 4096
            val trailerBlock = trailerBlockFor(sector, is4k)
            if (!runCatching { card.authenticateSectorWithKeyB(sector, key) }.getOrDefault(false)) {
                steps.add(Step(sector, false, "Sector $sector: the key was refused, so it was left alone."))
                return Result(false, steps, "That key does not open sector $sector. Nothing on it was changed.")
            }
            val current = runCatching { card.readBlock(trailerBlock) }.getOrNull()
            if (current == null || current.size != 16) {
                steps.add(Step(sector, false, "Sector $sector: the trailer could not be read, so it was left alone."))
                return Result(false, steps, "Sector $sector's trailer could not be read. Nothing on it was changed.")
            }
            // A card left by the earlier build carries F0 FF 00: trailer bits 100, whose access bits
            // MF1S50 Table 7 says can never be written again. Saying so is the only honest answer.
            if (current.copyOfRange(6, 9).contentEquals(ONE_WAY_ACCESS)) {
                steps.add(
                    Step(
                        sector,
                        false,
                        "Sector $sector: this sector carries the old one-way protection, which can never be undone."
                    )
                )
                return Result(
                    false,
                    steps,
                    "Sector $sector was protected by an earlier version of this app, which wrote access bits " +
                        "that can never be changed again. The protection cannot be removed, and nothing was " +
                        "written. The card still reads with the public key."
                )
            }
            val decoded = MifareTrailer.decode(current)
            if (decoded == null || accessBitsWriter(decoded.trailerBits) != "B") {
                steps.add(
                    Step(
                        sector,
                        false,
                        "Sector $sector: its access bits can no longer be written with Key B, so it cannot be restored."
                    )
                )
                return Result(
                    false,
                    steps,
                    "Sector $sector is set so that its access bits can no longer be rewritten. Nothing was changed."
                )
            }
            val gpb = current[9]
            // The public state is the NFC Forum one: public Key A, access bits 7F 07 88, GPB 40, and
            // the public Key B as well, so the card needs no key of ours to stay maintainable.
            val publicKeyB = MifareClassicReader.parseKey(NDEF_KEY_A)!!
            val trailer = PUBLIC_PROFILE.keyA() + PUBLIC_PROFILE.access + byteArrayOf(gpb) + publicKeyB
            val ok = runCatching {
                card.writeBlock(trailerBlock, trailer)
                MifareClassicReader.reselect(card)
                // Read the trailer back with the public Key A, then prove the card still reads a data
                // block with it: that is what "public again" has to mean.
                card.authenticateSectorWithKeyA(sector, keyA) &&
                    card.readBlock(trailerBlock).copyOfRange(6, 10)
                        .contentEquals(PUBLIC_PROFILE.access + gpb) &&
                    runCatching { card.readBlock(MifareClassicReader.firstBlockOf(sector, is4k)) }.isSuccess
            }.getOrDefault(false)
            if (!ok) {
                steps.add(Step(sector, false, "Sector $sector: the public trailer did not verify."))
                return Result(false, steps, "Sector $sector did not verify after the restore. Stopped there.")
            }
            steps.add(Step(sector, true, "Sector $sector: public trailer restored, and the card reads it with the public key."))
        }
        return Result(true, steps, "Write protection is off. The card writes with the public key again.")
    }
}
