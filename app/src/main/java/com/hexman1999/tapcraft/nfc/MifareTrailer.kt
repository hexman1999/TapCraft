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
        val keyAHex: String,
        val keyBHex: String,
        val gpb: Int,
        val dataBlocks: List<BlockPermission>,
        val trailer: BlockPermission,
        /** False when the stored bits contradict their own complements: the card refuses such a trailer. */
        val consistent: Boolean,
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

        val text = buildString {
            append("Key A ${hex(block.copyOfRange(0, 6))} · GPB %02X · Key B ${hex(block.copyOfRange(10, 16))}. ".format(block[9]))
            if (!consistent) {
                append("The access bits contradict their own complements, so the card treats this trailer as invalid. ")
            }
            blocks.forEach { b ->
                append("Block ${b.block}: C1${b.c1} C2${b.c2} C3${b.c3} · ${b.read}, ${b.write}. ")
            }
            append("Trailer: C1${trailer.c1} C2${trailer.c2} C3${trailer.c3} · ${trailer.read}, ${trailer.write}.")
        }
        return Decoded(
            keyAHex = hex(block.copyOfRange(0, 6)),
            keyBHex = hex(block.copyOfRange(10, 16)),
            gpb = block[9].toInt() and 0xFF,
            dataBlocks = blocks,
            trailer = trailer,
            consistent = consistent,
            text = text
        )
    }

    /** A compact one-line form for a list row. */
    fun summary(decoded: Decoded): String =
        "A ${decoded.keyAHex} · B ${decoded.keyBHex} · GPB %02X · trailer %s".format(
            decoded.gpb,
            if (decoded.consistent) decoded.trailer.write else "invalid"
        )
}
