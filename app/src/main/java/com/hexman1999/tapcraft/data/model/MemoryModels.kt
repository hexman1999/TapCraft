package com.hexman1999.tapcraft.data.model

/** One 4-byte page of Type 2 tag memory (NTAG / MIFARE Ultralight). */
data class MemoryPage(
    val index: Int,
    val bytes: ByteArray
) {
    val hex: String get() = bytes.joinToString(" ") { "%02X".format(it) }
    val ascii: String get() = bytes.map { b ->
        val c = b.toInt() and 0xFF
        if (c in 32..126) c.toChar() else '.'
    }.joinToString("")

    override fun equals(other: Any?): Boolean =
        other is MemoryPage && other.index == index && other.bytes.contentEquals(bytes)

    override fun hashCode(): Int = 31 * index + bytes.contentHashCode()
}

/** A full read of a Type 2 tag's memory, page by page. */
data class Type2MemoryDump(
    val uidHex: String,
    val chip: String,
    val pages: List<MemoryPage>,
    val error: String? = null
) {
    val isEmpty: Boolean get() = pages.isEmpty()

    /** Plain-text rendering used by copy and share. */
    fun toText(): String = buildString {
        appendLine("TapCraft memory dump")
        appendLine("UID: $uidHex")
        appendLine("Chip: $chip")
        appendLine("Pages: ${pages.size} (${pages.size * 4} bytes)")
        if (error != null) appendLine("Note: $error")
        appendLine()
        appendLine("Page  Hex              ASCII")
        pages.forEach { page ->
            appendLine("%04X  %-16s %s".format(page.index, page.hex, page.ascii))
        }
    }
}
