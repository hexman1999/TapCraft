package com.hexman1999.tapcraft.nfc

import android.nfc.tech.MifareClassic

/**
 * Makes a MIFARE Classic readable by phones again.
 *
 * A MIFARE Classic is only an NFC tag when sector 0 is the MIFARE Application Directory with the
 * public MAD Key A, and the NDEF data sectors carry the NFC Forum public Key A with the NDEF access
 * bits. A card whose trailers were restored to the NXP factory keys cannot be read or formatted by
 * Android at all, which is the state a repaired card is in.
 *
 * The access bits and keys here are the two configurations NXP's AN1305 mandates for the NFC
 * mapping (MAD sector: access 78 77 88, GPB C1; NFC sectors: access 7F 07 88, GPB 40), so this
 * never writes a trailer that would make a sector read-only.
 *
 * The MAD, the capability container and the NDEF TLV are left to Android's own formatter: it is the
 * implementation that has to read them back, and it writes them as soon as the keys are right.
 */
object MifareClassicFormat {

    const val MAD_KEY_A = "A0A1A2A3A4A5"
    const val NDEF_KEY_A = "D3F7D3F7D3F7"

    /** AN1305: sector trailer access bits for the MAD sector and for the NFC data sectors. */
    val MAD_ACCESS = byteArrayOf(0x78, 0x77, 0x88.toByte())
    val NDEF_ACCESS = byteArrayOf(0x7F, 0x07, 0x88.toByte())

    const val MAD_GPB: Byte = 0xC1.toByte()
    const val NDEF_GPB: Byte = 0x40

    /**
     * The only access-bit settings this code is allowed to write. Both grant read and write on the
     * data blocks and a writable trailer, so a mistake here cannot turn a sector read-only.
     */
    fun isSafeAccess(access: ByteArray): Boolean =
        access.contentEquals(MAD_ACCESS) || access.contentEquals(NDEF_ACCESS)

    /**
     * The first block of a formatted data area: the empty NDEF Message TLV (tag 03, length 00), the
     * Terminator TLV (FE) and zeros, which is AN1305 Figure 10's empty NFC sector.
     */
    fun emptyNdefBlock(): ByteArray = ByteArray(16).also {
        it[0] = 0x03
        it[1] = 0x00
        it[2] = 0xFE.toByte()
    }

    /** Key A | access bits | GPB | Key B, the 16 bytes of a sector trailer. */
    fun trailer(keyA: ByteArray, access: ByteArray, gpb: Byte, keyB: ByteArray): ByteArray {
        require(keyA.size == 6 && keyB.size == 6 && access.size == 3)
        return keyA + access + byteArrayOf(gpb) + keyB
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

    private fun keyFor(sector: Int): ByteArray =
        MifareClassicReader.parseKey(if (sector == 0) MAD_KEY_A else NDEF_KEY_A)!!

    /**
     * Rewrites every sector trailer to the NFC mapping, verifying each one by authenticating with
     * the new Key A and reading the trailer back. A sector no default key opens stops the run:
     * the card cannot be made fully readable, and the sectors already changed are reported.
     */
    fun prepare(card: MifareClassic): Result {
        val steps = ArrayList<Step>()
        val sectorCount = runCatching { card.sectorCount }.getOrDefault(0)
        if (sectorCount == 0) {
            return Result(false, emptyList(), "This card did not report its sector count, so it was not touched.")
        }
        val is4k = card.type == MifareClassic.TYPE_CLASSIC && card.size == 4096
        val ndefKeyA = MifareClassicReader.parseKey(NDEF_KEY_A)!!
        val refused = "The card refused a write with the public key, which means it is write protected: " +
            "its data can only be written with its own key. Nothing more was written."

        // Trailers first, because they carry the public keys the data pass needs, and only where the
        // bytes are actually wrong: a card that already is the NFC configuration costs no trailer
        // write at all, which is what a protected card needs. Key B is not compared, because a
        // readable-trailer configuration hides it and a hidden key does not need to change.
        for (sector in 0 until sectorCount) {
            val trailerBlock = trailerBlockFor(sector, is4k)
            val opened = MifareClassicReader.DEFAULT_KEYS.firstOrNull { hex ->
                val key = MifareClassicReader.parseKey(hex) ?: return@firstOrNull false
                runCatching { card.authenticateSectorWithKeyA(sector, key) }.getOrDefault(false) ||
                    runCatching { card.authenticateSectorWithKeyB(sector, key) }.getOrDefault(false)
            }
            if (opened == null) {
                steps.add(Step(sector, false, "Sector $sector: no default key opens it, so it was left alone."))
                return Result(
                    false,
                    steps,
                    "Sector $sector does not open with a default key, so the card cannot be made readable. " +
                        "Nothing more was written."
                )
            }
            val access = if (sector == 0) MAD_ACCESS else NDEF_ACCESS
            val gpb = if (sector == 0) MAD_GPB else NDEF_GPB
            val wantedKeyA = keyFor(sector)
            if (!isSafeAccess(access)) {
                steps.add(Step(sector, false, "Sector $sector: refused, the access bits are not one of the NFC settings."))
                continue
            }
            val existing = runCatching { card.readBlock(trailerBlock) }.getOrNull()
            if (existing != null && existing.size == 16 &&
                existing.copyOfRange(0, 6).contentEquals(wantedKeyA) &&
                existing.copyOfRange(6, 9).contentEquals(access) &&
                existing[9] == gpb
            ) {
                steps.add(Step(sector, true, "Sector $sector: already the NFC configuration, so its trailer was left alone."))
                continue
            }
            // Keep the card's own Key B when it has one: it is the key the owner may still hold.
            val keyB = existing?.copyOfRange(10, 16)?.takeIf { b -> b.any { it != 0.toByte() } }
                ?: MifareClassicReader.parseKey(NDEF_KEY_A)!!
            // The write retries a card that slips in the field, and proves itself by reading back
            // with the new key before anything is reported as done.
            val outcome = MifareWriter.writeVerified(
                card = card,
                block = trailerBlock,
                data = trailer(wantedKeyA, access, gpb, keyB),
                sector = sector,
                label = "the NFC trailer",
                authenticate = {
                    val current = opened.substringAfterLast(' ')
                    val key = MifareClassicReader.parseKey(current)
                    when {
                        key == null -> false
                        opened.startsWith("Key A") -> runCatching { card.authenticateSectorWithKeyA(sector, key) }.getOrDefault(false)
                        else -> runCatching { card.authenticateSectorWithKeyB(sector, key) }.getOrDefault(false)
                    }
                },
                verify = { readBack ->
                    runCatching { card.authenticateSectorWithKeyA(sector, wantedKeyA) }.getOrDefault(false) &&
                        readBack.copyOfRange(6, 10).contentEquals(access + gpb)
                }
            )
            steps.add(Step(sector, outcome.ok, outcome.message))
            if (!outcome.ok) {
                return Result(false, steps, outcome.message)
            }
        }

        // The data, with the public Key A: the empty NDEF Message TLV (03 00 FE) in the first NFC
        // sector, zeros everywhere else in the data area. A protected card refuses this write, and
        // that refusal is the answer: this app cannot format a card whose key it does not have, and
        // it will not report one as formatted.
        val firstNfcSector = 1
        if (sectorCount <= firstNfcSector) {
            return Result(false, steps, "This card has no data sector to write the NDEF message into.")
        }
        val tlvBlock = MifareClassicReader.firstBlockOf(firstNfcSector, is4k)
        val tlv = emptyNdefBlock()
        if (!runCatching { card.authenticateSectorWithKeyA(firstNfcSector, ndefKeyA) }.getOrDefault(false)) {
            steps.add(Step(firstNfcSector, false, "Sector $firstNfcSector: the public key does not open it."))
            return Result(
                false,
                steps,
                "Sector $firstNfcSector does not open with the public key, so the card could not be written. " +
                    "Nothing more was written."
            )
        }
        if (!runCatching { card.writeBlock(tlvBlock, tlv) }.isSuccess) {
            steps.add(Step(firstNfcSector, false, "Sector $firstNfcSector: the card refused the write."))
            return Result(false, steps, refused)
        }
        for (sector in firstNfcSector until sectorCount) {
            if (!runCatching { card.authenticateSectorWithKeyA(sector, ndefKeyA) }.getOrDefault(false)) {
                steps.add(Step(sector, false, "Sector $sector: the public key does not open it."))
                return Result(
                    false,
                    steps,
                    "Sector $sector does not open with the public key. The card is part written; nothing more was changed."
                )
            }
            val first = MifareClassicReader.firstBlockOf(sector, is4k)
            val blocks = MifareClassicReader.blocksInSector(sector, is4k) - 1
            for (i in 0 until blocks) {
                val block = first + i
                if (block == tlvBlock) continue
                if (!runCatching { card.writeBlock(block, ByteArray(16)) }.isSuccess) {
                    steps.add(Step(sector, false, "Sector $sector block $block: the card refused the write."))
                    return Result(false, steps, refused)
                }
            }
            steps.add(Step(sector, true, "Sector $sector: data area cleared with the public key."))
        }

        // Success has to mean the card changed: read the empty NDEF message back.
        MifareClassicReader.reselect(card)
        val readBack = runCatching {
            if (!card.authenticateSectorWithKeyA(firstNfcSector, ndefKeyA)) return@runCatching null
            card.readBlock(tlvBlock)
        }.getOrNull()
        if (readBack == null ||
            !readBack.copyOfRange(0, 3).contentEquals(byteArrayOf(0x03, 0x00, 0xFE.toByte()))
        ) {
            return Result(
                false,
                steps,
                "The empty NDEF message could not be read back, so the format is not confirmed. " +
                    "The card may be part written."
            )
        }
        return Result(
            true,
            steps,
            "Card formatted: the empty NDEF message is written and reads back, and the card reads with " +
                "the public key."
        )
    }
}
