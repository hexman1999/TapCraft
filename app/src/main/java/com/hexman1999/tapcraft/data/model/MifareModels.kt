package com.hexman1999.tapcraft.data.model

/** One block (16 bytes) of a MIFARE Classic card. */
data class MifareBlock(
    val index: Int,
    val hex: String,
    val ascii: String,
    val isSectorTrailer: Boolean
)

/** One sector: whether a key opened it, which key, and the blocks that were readable. */
data class MifareSector(
    val index: Int,
    val authenticated: Boolean,
    val keyUsed: String? = null,
    val blocks: List<MifareBlock> = emptyList()
)

/** A read of a MIFARE Classic card, sector by sector. */
data class MifareCard(
    val uidHex: String,
    val typeName: String,
    val sizeBytes: Int,
    val sectors: List<MifareSector>,
    val error: String? = null
) {
    val readableSectors: Int get() = sectors.count { it.authenticated }

    fun toText(): String = buildString {
        appendLine("TapCraft MIFARE Classic dump")
        appendLine("UID: $uidHex")
        appendLine("Type: $typeName")
        appendLine("Size: $sizeBytes bytes")
        appendLine("Sectors opened: $readableSectors of ${sectors.size}")
        if (error != null) appendLine("Note: $error")
        sectors.forEach { sector ->
            appendLine()
            if (!sector.authenticated) {
                appendLine("Sector ${sector.index}: locked (no default key matched)")
            } else {
                appendLine("Sector ${sector.index}: key A ${sector.keyUsed}")
                sector.blocks.forEach { block ->
                    appendLine("  %02X  %s  %s".format(block.index, block.hex, block.ascii))
                }
            }
        }
    }
}

/** Whether this device can talk to MIFARE Classic at all, and why not when it cannot. */
sealed class MifareSupport {
    data class Supported(val card: MifareCard) : MifareSupport()
    data class Unsupported(val reason: String) : MifareSupport()
}
