package com.hexman1999.tapcraft.nfc

import android.nfc.Tag
import android.nfc.tech.MifareClassic
import com.hexman1999.tapcraft.data.codec.NdefCodec
import com.hexman1999.tapcraft.data.model.MifareBlock
import com.hexman1999.tapcraft.data.model.MifareCard
import com.hexman1999.tapcraft.data.model.MifareSector

/**
 * MIFARE Classic access.
 *
 * Android exposes MIFARE Classic only when the phone's NFC controller is an NXP part; on other
 * controllers the same card enumerates as NfcA and [MifareClassic.get] returns null. That is a
 * property of the hardware, not of this app, so it is modelled as a support state the UI can
 * explain rather than an error that looks like a bug.
 */
object MifareClassicReader {

    /** Keys tried on every sector: NXP default, MIFARE application directory, NFC Forum. */
    val DEFAULT_KEYS = listOf("FFFFFFFFFFFF", "A0A1A2A3A4A5", "D3F7D3F7D3F7")

    /**
     * Keys that are not defaults but are common leftovers: an all-zero key is what some tools write
     * when a password field is left empty. Reported separately so the screen never calls one of
     * these a factory key.
     */
    val LEFTOVER_KEYS = listOf("000000000000")

    /** Parses a 6-byte key from hex. Returns null when the text is not a 6-byte key. */
    fun parseKey(hex: String): ByteArray? {
        val clean = hex.replace(":", "").replace(" ", "").replace("-", "")
        if (clean.length != 12) return null
        if (!clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return ByteArray(6) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    /**
     * Selects the card again after a failed authentication.
     *
     * A MIFARE Classic that refuses an authentication stops answering until it is selected again,
     * so every attempt has to start from a fresh selection or the next test fails for the wrong
     * reason and the screen names the wrong key.
     */
    fun reselect(card: MifareClassic): Boolean = runCatching {
        card.close()
        card.connect()
        card.isConnected
    }.getOrDefault(false)

    fun formatBlock(bytes: ByteArray): String = bytes.joinToString(" ") { "%02X".format(it) }

    fun asciiOf(bytes: ByteArray): String = bytes.map { b ->
        val c = b.toInt() and 0xFF
        if (c in 32..126) c.toChar() else '.'
    }.joinToString("")

    /** How many blocks a sector holds, which differs between the 1K/2K and the 4K layout. */
    fun blocksInSector(sector: Int, is4k: Boolean): Int =
        if (is4k && sector >= 32) 16 else 4

    /** A sector's last block holds the keys and access bits, not user data. */
    fun isSectorTrailer(sector: Int, blockInSector: Int, is4k: Boolean): Boolean =
        blockInSector == blocksInSector(sector, is4k) - 1

    /**
     * The block number of a sector's trailer.
     *
     * A 4K card is not a uniform grid: sectors 0-31 hold four blocks each, blocks 0-127, and
     * sectors 32-39 hold sixteen each, blocks 128-255. Multiplying a sector number by its own block
     * count is right only for the first 32 sectors, so the sixteen-block sectors are offset here.
     */
    fun trailerBlockOf(sector: Int, is4k: Boolean): Int =
        if (is4k && sector >= 32) 128 + (sector - 32) * 16 + 15 else sector * 4 + 3

    /** The first block of a sector, for the same non-uniform 4K grid. */
    fun firstBlockOf(sector: Int, is4k: Boolean): Int =
        if (is4k && sector >= 32) 128 + (sector - 32) * 16 else sector * 4

    fun readCard(tag: Tag, keys: List<String> = DEFAULT_KEYS): MifareCard? {
        val uid = NdefCodec.bytesToHex(tag.id ?: ByteArray(0), ":")
        val classic = MifareClassic.get(tag) ?: return null
        val parsedKeys = keys.mapNotNull { parseKey(it) }
        val is4k = classic.size >= MifareClassic.SIZE_4K
        val typeName = when (classic.type) {
            MifareClassic.TYPE_CLASSIC -> if (is4k) "MIFARE Classic 4K" else "MIFARE Classic ${classic.size / 1024}K"
            MifareClassic.TYPE_PLUS -> "MIFARE Plus"
            MifareClassic.TYPE_PRO -> "MIFARE Pro"
            else -> "MIFARE (unknown type)"
        }

        var note: String? = null
        val sectors = mutableListOf<MifareSector>()
        try {
            classic.connect()
            for (sector in 0 until classic.sectorCount) {
                var openedWith: ByteArray? = null
                for (key in parsedKeys) {
                    if (runCatching { classic.authenticateSectorWithKeyA(sector, key) }.getOrDefault(false)) {
                        openedWith = key
                        break
                    }
                }
                if (openedWith == null) {
                    sectors.add(MifareSector(index = sector, authenticated = false))
                    continue
                }
                val blockCount = classic.getBlockCountInSector(sector)
                val firstBlock = classic.sectorToBlock(sector)
                val blocks = mutableListOf<MifareBlock>()
                for (i in 0 until blockCount) {
                    val index = firstBlock + i
                    val data = runCatching { classic.readBlock(index) }.getOrNull() ?: continue
                    blocks.add(
                        MifareBlock(
                            index = index,
                            hex = formatBlock(data),
                            ascii = asciiOf(data),
                            isSectorTrailer = isSectorTrailer(sector, i, is4k)
                        )
                    )
                }
                sectors.add(
                    MifareSector(
                        index = sector,
                        authenticated = true,
                        keyUsed = formatBlock(openedWith).replace(" ", ""),
                        blocks = blocks
                    )
                )
            }
        } catch (e: Exception) {
            note = "Read stopped: ${e.message ?: "the card stopped responding"}"
        } finally {
            runCatching { classic.close() }
        }

        return MifareCard(
            uidHex = uid,
            typeName = typeName,
            sizeBytes = classic.size,
            sectors = sectors,
            error = note
        )
    }

    /** Writes one block after authenticating its sector with the given key. */
    fun writeBlock(tag: Tag, sector: Int, block: Int, data: ByteArray, keyHex: String): String? {
        val classic = MifareClassic.get(tag) ?: return "This phone cannot access MIFARE Classic cards."
        val key = parseKey(keyHex) ?: return "That is not a 6-byte key."
        if (data.size != MifareClassic.BLOCK_SIZE) return "A block is exactly 16 bytes."
        if (sector !in 0 until classic.sectorCount) return "Sector $sector is out of range."
        val firstBlock = classic.sectorToBlock(sector)
        val blockCount = classic.getBlockCountInSector(sector)
        if (block < firstBlock || block >= firstBlock + blockCount) return "Block $block is not in sector $sector."
        val blockInSector = block - firstBlock
        if (isSectorTrailer(sector, blockInSector, classic.size >= MifareClassic.SIZE_4K)) {
            return "Block $block holds the sector keys and access bits. Writing it can brick the sector, so TapCraft will not."
        }
        return try {
            classic.connect()
            if (!classic.authenticateSectorWithKeyA(sector, key)) {
                "Key A ${keyHex.uppercase()} was rejected for sector $sector."
            } else {
                classic.writeBlock(block, data)
                null
            }
        } catch (e: Exception) {
            "Write failed: ${e.message ?: "the card stopped responding"}"
        } finally {
            runCatching { classic.close() }
        }
    }

    fun unsupportedReason(): String =
        "This phone's NFC controller does not expose MIFARE Classic. Only phones with an NXP " +
            "controller can read these cards; on this device the card shows up as plain NfcA."
}
