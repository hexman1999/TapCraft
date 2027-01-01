package com.hexman1999.tapcraft.nfc

import android.nfc.tech.MifareClassic

/**
 * Per-sector key test and trailer repair for a MIFARE Classic.
 *
 * A MIFARE Classic is only unusable when a sector trailer holds a key or access bits nothing opens.
 * Every sector is therefore judged on its own: the ones a default key still opens can be put back
 * to the factory trailer, and the rest are reported as unrecoverable instead of guessed at.
 */
object MifareRepair {

    private const val FACTORY_TRAILER_HEX = "FFFFFFFFFFFF078069FFFFFFFFFFFF"

    /** The factory trailer: Key A FF.., access bits FF 07 80 69, Key B FF.. */
    val FACTORY_TRAILER: ByteArray = MifareClassicReader.parseKey(FACTORY_TRAILER_HEX.substring(0, 12))
        .let { keyA ->
            keyA!! + byteArrayOf(0xFF.toByte(), 0x07, 0x80.toByte(), 0x69) + keyA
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

    data class SectorState(
        val sector: Int,
        /** Every Key A in the list that authenticates. Key A is what a phone reads with. */
        val keysA: List<String>,
        /** Every Key B that authenticates. A card can answer both, and the row must say so. */
        val keysB: List<String>,
        val openedWith: String?,
        val readable: Boolean,
        val writable: Boolean,
        val trailer: String?,
        /** The decoded access bits of the trailer, so the row says what the sector allows. */
        val decoded: MifareTrailer.Decoded?,
        val verdict: String,
        /** False when the trailer bits themselves forbid a write with any key we hold. */
        val canRestore: Boolean,
        /** Plain words for why Restore is not offered, or null when it is. */
        val restoreBlockedReason: String?
    )

    data class Report(
        val sectors: List<SectorState>,
        val text: String
    )

    data class SectorResult(
        val sector: Int,
        val repaired: Boolean,
        val message: String
    )

    /** Which default key opens the sector, if any, and what its trailer looks like. */
    fun inspectSector(card: MifareClassic, sector: Int): SectorState {
        var readable = false
        var trailer: String? = null
        var decoded: MifareTrailer.Decoded? = null
        var trailerBytes: ByteArray? = null
        val keysA = ArrayList<String>()
        val keysB = ArrayList<String>()
        // Both key types are reported, not just the first that answers. A card usually answers Key B
        // as well as Key A, and reporting only the first made a readable card look like one that
        // refused its public read key.
        //
        // A failed authentication leaves a MIFARE Classic halted, so the card is re-selected before
        // every attempt: without that, one wrong key poisons the next test and the row can name the
        // wrong key entirely.
        for (hex in MifareClassicReader.DEFAULT_KEYS + MifareClassicReader.LEFTOVER_KEYS) {
            val key = MifareClassicReader.parseKey(hex) ?: continue
            if (keysA.isEmpty() && !MifareClassicReader.reselect(card)) continue
            if (keysA.isEmpty() && runCatching { card.authenticateSectorWithKeyA(sector, key) }.getOrDefault(false)) {
                keysA.add(hex)
                readable = true
            }
            if (keysB.isEmpty() && !MifareClassicReader.reselect(card)) continue
            if (keysB.isEmpty() && runCatching { card.authenticateSectorWithKeyB(sector, key) }.getOrDefault(false)) {
                keysB.add(hex)
                readable = true
            }
            if (keysA.isNotEmpty() && keysB.isNotEmpty()) break
        }
        val opened = when {
            keysA.isNotEmpty() -> "Key A ${keysA.first()}"
            keysB.isNotEmpty() -> "Key B ${keysB.first()}"
            else -> null
        }
        if (readable) {
            // The last thing the loop did was a refused authentication, which halts a MIFARE
            // Classic: reading now would fail for that reason alone. Select again and authenticate
            // with a key that is known to work before reading anything.
            val is4k = card.type == MifareClassic.TYPE_CLASSIC && card.size == 4096
            val trailerBlock = trailerBlockFor(sector, is4k)
            val readWith: () -> ByteArray? = {
                MifareClassicReader.reselect(card)
                val openedA = keysA.firstOrNull()?.let { hex ->
                    MifareClassicReader.parseKey(hex)?.let {
                        runCatching { card.authenticateSectorWithKeyA(sector, it) }.getOrDefault(false)
                    } ?: false
                } == true
                val openedB = !openedA && keysB.firstOrNull()?.let { hex ->
                    MifareClassicReader.parseKey(hex)?.let {
                        runCatching { card.authenticateSectorWithKeyB(sector, it) }.getOrDefault(false)
                    } ?: false
                } == true
                if (!openedA && !openedB) null else runCatching { card.readBlock(trailerBlock) }.getOrNull()
            }
            val raw = readWith()
            if (raw != null) {
                trailerBytes = raw
                trailer = MifareClassicReader.formatBlock(raw)
                decoded = MifareTrailer.decode(raw)
            }
        }
        // Restoring means writing the trailer, and the trailer bits decide who may: Key A, Key B or
        // nobody. Offering the button otherwise promises a write the card will refuse.
        val writeKey = decoded?.trailerWriteKey
        val canRestore = when (writeKey) {
            "A" -> keysA.isNotEmpty()
            "B" -> keysB.isNotEmpty()
            else -> false
        }
        val restoreBlockedReason = when {
            decoded == null -> "Restore needs the trailer, and it could not be read."
            writeKey == null -> "Restore is not possible: these access bits let nobody rewrite this trailer."
            writeKey == "A" && keysA.isEmpty() -> "Restore needs Key A, and no default Key A opens this sector."
            writeKey == "B" && keysB.isEmpty() ->
                "Restore needs Key B, and no default Key B opens this sector. Use Try key to find the key that does."
            else -> null
        }
        val verdict = when {
            opened == null -> "Unrecoverable: no default key opens this sector."
            trailer == null ->
                "Unknown: $opened opens this sector, but its trailer could not be read, so its protection " +
                    "state is not known and nothing should be assumed about it."
            trailerBytes?.let { MifareTrailer.isFactoryTrailer(it) } == true -> "Already factory default."
            else -> "Opens with $opened; the trailer can be put back to factory defaults."
        }
        return SectorState(
            sector = sector,
            keysA = keysA,
            keysB = keysB,
            openedWith = opened,
            readable = readable,
            writable = opened != null,
            trailer = trailer,
            decoded = decoded,
            verdict = verdict,
            canRestore = canRestore,
            restoreBlockedReason = restoreBlockedReason
        )
    }

    /** Reads every sector without changing anything. */
    fun diagnose(card: MifareClassic): Report {
        val count = runCatching { card.sectorCount }.getOrDefault(0)
        val states = (0 until count).map { inspectSector(card, it) }
        val open = states.count { it.writable }
        val locked = states.count { !it.writable }
        val text = buildString {
            append("$count sector(s): $open open with a default key, $locked unrecoverable. ")
            states.forEach { append("Sector ${it.sector}: ${it.verdict} ") }
        }.trim()
        return Report(states, text)
    }

    /**
     * Puts one sector trailer back to the factory defaults and proves it by reading the block back.
     * Refuses to touch a sector no default key opens: a blind write there cannot work anyway.
     */
    fun repairSector(card: MifareClassic, sector: Int): SectorResult {
        val state = inspectSector(card, sector)
        if (state.openedWith == null) {
            return SectorResult(sector, false, "Sector $sector: no default key opens it, so it was not touched.")
        }
        if (!state.canRestore) {
            return SectorResult(
                sector,
                false,
                "Sector $sector: " + (state.restoreBlockedReason ?: "the trailer cannot be rewritten with a key this app holds.")
            )
        }
        val is4k = card.type == MifareClassic.TYPE_CLASSIC && card.size == 4096
        val trailerBlock = trailerBlockFor(sector, is4k)
        val factoryKey = MifareClassicReader.parseKey("FFFFFFFFFFFF")!!
        // An all-zero key is not a default, but it is a real state: some tools leave it behind, and
        // a sector it opens can still be restored.
        val zeroKey = ByteArray(6)
        // The write goes through the retrying writer: a card that slips in the field gets another
        // try, and nothing counts as written until the block reads back.
        val outcome = MifareWriter.writeVerified(
            card = card,
            block = trailerBlock,
            data = FACTORY_TRAILER,
            sector = sector,
            label = "the factory trailer",
            authenticate = {
                runCatching { card.authenticateSectorWithKeyA(sector, factoryKey) }.getOrDefault(false) ||
                    runCatching { card.authenticateSectorWithKeyB(sector, factoryKey) }.getOrDefault(false) ||
                    runCatching { card.authenticateSectorWithKeyA(sector, zeroKey) }.getOrDefault(false) ||
                    runCatching { card.authenticateSectorWithKeyB(sector, zeroKey) }.getOrDefault(false) ||
                    state.openedWith!!.let { opened ->
                        val hex = opened.substringAfterLast(' ')
                        val key = MifareClassicReader.parseKey(hex)
                        if (key == null) false else if (opened.startsWith("Key A")) {
                            runCatching { card.authenticateSectorWithKeyA(sector, key) }.getOrDefault(false)
                        } else {
                            runCatching { card.authenticateSectorWithKeyB(sector, key) }.getOrDefault(false)
                        }
                    }
            },
            verify = { readBack ->
                MifareClassicReader.formatBlock(readBack).replace(" ", "")
                    .equals(FACTORY_TRAILER_HEX, ignoreCase = true) ||
                    MifareTrailer.isFactoryTrailer(readBack)
            }
        )
        return SectorResult(sector, outcome.ok, outcome.message)
    }

    /** Repairs every sector a default key opens, and reports the ones it left alone. */
    fun repairAll(card: MifareClassic): List<SectorResult> {
        val count = runCatching { card.sectorCount }.getOrDefault(0)
        return (0 until count).map { repairSector(card, it) }
    }
}
