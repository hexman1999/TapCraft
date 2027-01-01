package com.hexman1999.tapcraft.nfc

/**
 * A MIFARE Classic sector trailer, decoded.
 *
 * The 16 bytes are Key A (6), the three access bytes, the General Purpose Byte and Key B (6). The
 * access bytes hold one C1/C2/C3 triple per block, each condition bit stored twice, once direct and
 * once inverted, which is what lets a card reject an inconsistent trailer.
 *
 * Decoding is what makes a trailer from another app readable as a spec: it says what each block
 * allows and which key each operation needs, without knowing who wrote it.
 */
object MifareTrailer {

    data class BlockPermission(val block: Int, val c1: Int, val c2: Int, val c3: Int, val read: String, val write: String)

    data class Decoded(
        /** Always six zero bytes: the card blanks Key A when the trailer is read. Never the key. */
        val keyAHex: String,
        /** Key B when the card returns it, otherwise zeros because this configuration hides it. */
        val keyBHex: String,
        val keyBReadable: Boolean,
        val gpb: Int,
        val dataBlocks: List<BlockPermission>,
        val trailer: BlockPermission,
        /** False when the stored bits contradict their own complements: the card refuses such a trailer. */
        val consistent: Boolean,
        /** The C1/C2/C3 triple of the trailer block, which decides who may rewrite it. */
        val trailerBits: Int,
        /** True when the trailer bits themselves make Key B unreadable, so Key B can authenticate. */
        val keyBCanAuthenticate: Boolean,
        /** "A", "B" or null when nobody may write this trailer any more. */
        val trailerWriteKey: String?,
        val text: String
    )

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(it) }

    private fun dataPermission(bits: Int): Pair<String, String> = when (bits) {
        0b000 -> "read A or B" to "write A or B"
        0b010 -> "read A or B" to "never"
        0b100 -> "read A or B" to "write B"
        0b110 -> "read A or B" to "write B"
        0b001 -> "read A or B" to "never"
        0b011 -> "read B only" to "write B"
        0b101 -> "read B only" to "never"
        else -> "never" to "never"
    }

    private fun trailerPermission(bits: Int): Pair<String, String> = when (bits) {
        0b000, 0b001 -> "read A or B" to "write A"
        0b010, 0b101, 0b110, 0b111 -> "read A or B" to "never"
        else -> "read A or B" to "write B"
    }

    fun decode(block: ByteArray): Decoded? {
        if (block.size < 16) return null
        val b6 = block[6].toInt() and 0xFF
        val b7 = block[7].toInt() and 0xFF
        val b8 = block[8].toInt() and 0xFF
        // Each condition bit is stored twice, direct and inverted: where they disagree the card
        // treats the whole trailer as invalid.
        val c1 = (b7 shr 4) and 0x0F
        val c2 = b8 and 0x0F
        val c3 = (b8 shr 4) and 0x0F
        val consistent = (b6 and 0x0F) == (c1.inv() and 0x0F) &&
            (b6 shr 4) == (c2.inv() and 0x0F) &&
            (b7 and 0x0F) == (c3.inv() and 0x0F)

        val blocks = (0..2).map { i ->
            val bits = (((c1 shr i) and 1) shl 2) or (((c2 shr i) and 1) shl 1) or ((c3 shr i) and 1)
            val (read, write) = dataPermission(bits)
            BlockPermission(i, (c1 shr i) and 1, (c2 shr i) and 1, (c3 shr i) and 1, read, write)
        }
        val trailerBits = (((c1 shr 3) and 1) shl 2) or (((c2 shr 3) and 1) shl 1) or ((c3 shr 3) and 1)
        val (trailerRead, trailerWrite) = trailerPermission(trailerBits)
        val trailer = BlockPermission(3, (c1 shr 3) and 1, (c2 shr 3) and 1, (c3 shr 3) and 1, trailerRead, trailerWrite)

        val keyB = block.copyOfRange(10, 16)
        val keyBReadable = keyB.any { it != 0.toByte() }

        val text = buildString {
            append("Key A is write-only and reads back as zeros, so it is never shown as a value. ")
            append("GPB %02X. ".format(block[9]))
            append(
                if (keyBReadable) "Key B ${hex(keyB)}. "
                else "Key B is hidden by this access configuration, so it reads as zeros. "
            )
            if (!consistent) {
                append("The access bits contradict their own complements, so the card treats this trailer as invalid. ")
            }
            blocks.forEach { b ->
                append("Block ${b.block}: C1${b.c1} C2${b.c2} C3${b.c3} · ${b.read}, ${b.write}. ")
            }
            append("Trailer: C1${trailer.c1} C2${trailer.c2} C3${trailer.c3} · ${trailer.read}, ${trailer.write}.")
        }
        // MF1S50 Table 7: for trailer bits 000, 010 and 001 Key B may be read, and a readable Key B
        // cannot authenticate. Every other combination hides it, so it can.
        val keyBCanAuthenticate = trailerBits !in setOf(0b000, 0b010, 0b001)
        // Table 7 also says who may rewrite the trailer: Key A for 000 and 001, Key B for 011, 100
        // and 101, and nobody for 010, 110 and 111.
        val trailerWriteKey = when (trailerBits) {
            0b000, 0b001 -> "A"
            0b011, 0b100, 0b101 -> "B"
            else -> null
        }
        return Decoded(
            keyAHex = hex(block.copyOfRange(0, 6)),
            keyBHex = hex(keyB),
            keyBReadable = keyBReadable,
            gpb = block[9].toInt() and 0xFF,
            dataBlocks = blocks,
            trailer = trailer,
            consistent = consistent,
            trailerBits = trailerBits,
            keyBCanAuthenticate = keyBCanAuthenticate,
            trailerWriteKey = trailerWriteKey,
            text = text
        )
    }

    /**
     * Whether a sector already sits at the factory trailer.
     *
     * Only the bytes a card actually returns can decide this: Key A is blanked on every read, so
     * comparing it would make every sector look like it needs restoring, forever.
     */
    fun isFactoryTrailer(block: ByteArray): Boolean {
        if (block.size < 16) return false
        val access = block.copyOfRange(6, 10)
        val factoryAccess = byteArrayOf(0xFF.toByte(), 0x07, 0x80.toByte(), 0x69)
        if (!access.contentEquals(factoryAccess)) return false
        val keyB = block.copyOfRange(10, 16)
        // A hidden Key B reads as zeros: the trailer is then factory-shaped on everything visible.
        return keyB.all { it == 0xFF.toByte() } || keyB.all { it == 0.toByte() }
    }

    /**
     * What a readable Key B means for authentication, or null when Key B is hidden.
     *
     * The data sheet is explicit: a Key B that may be read from the sector trailer cannot be used to
     * authenticate. Reporting that is the difference between "wrong password" and "this card cannot
     * check that password at all".
     */
    fun keyBAuthenticationNote(block: ByteArray?): String? {
        if (block == null || block.size < 16) return null
        val keyB = block.copyOfRange(10, 16)
        if (keyB.all { it == 0.toByte() }) return null
        return "Key B reads back as ${hex(keyB)} in this configuration, and a readable Key B cannot " +
            "be used to authenticate, so only Key A could have answered."
    }

    /** The 16 bytes in labelled groups, so a wrapped line cannot be misread as more bytes. */
    fun labelled(block: ByteArray): String {
        if (block.size < 16) return ""
        return "Key A (blanked) ${hex(block.copyOfRange(0, 6))} | access ${hex(block.copyOfRange(6, 9))} | " +
            "GPB %02X | Key B ${hex(block.copyOfRange(10, 16))}".format(block[9])
    }
}
