package com.hexman1999.tapcraft.nfc

/**
 * The whole card check as plain text.
 *
 * Screenshots of this screen have been misread more than once, so the run can be copied or shared
 * as text: every number the screen shows, in the order the screen shows it, with nothing summarised
 * away.
 */
object MifareReport {

    data class Header(
        val uid: String,
        val atqa: String,
        val sak: String,
        val techs: List<String>,
        val capacityBytes: Int,
        val ndefState: String
    )

    fun build(
        header: Header,
        sectors: List<MifareRepair.SectorState>,
        probeLines: List<String> = emptyList()
    ): String = buildString {
        appendLine("TapCraft card report")
        appendLine("UID: ${header.uid}")
        appendLine("ATQA: ${header.atqa}   SAK: ${header.sak}")
        appendLine("Technologies: ${if (header.techs.isEmpty()) "—" else header.techs.joinToString(", ")}")
        appendLine("Capacity: ${header.capacityBytes} B   NDEF: ${header.ndefState}")
        appendLine("Sectors: ${sectors.size}")
        appendLine()
        sectors.forEach { sector ->
            appendLine("Sector ${sector.sector}")
            appendLine("  Key A: ${if (sector.keysA.isEmpty()) "no default key" else sector.keysA.joinToString(", ")}")
            appendLine("  Key B: ${if (sector.keysB.isEmpty()) "no default key" else sector.keysB.joinToString(", ")}")
            appendLine("  Trailer (16 bytes): ${sector.trailer ?: "unreadable"}")
            val decoded = sector.decoded
            if (decoded == null) {
                appendLine("  Access: NOT READ - the protection state of this sector is unknown")
            } else {
                appendLine(
                    "  Access bytes: " + (sector.trailer ?: "").split(" ")
                        .filter { it.isNotBlank() }
                        .drop(6).take(3).joinToString(" ")
                )
                appendLine("  GPB: %02X".format(decoded.gpb))
                decoded.dataBlocks.forEach { b ->
                    appendLine("  Block ${b.block}: C1=${b.c1} C2=${b.c2} C3=${b.c3} · ${b.read}, ${b.write}")
                }
                appendLine(
                    "  Trailer block ${decoded.trailer.block}: C1=${decoded.trailer.c1} C2=${decoded.trailer.c2} " +
                        "C3=${decoded.trailer.c3} · ${decoded.trailer.read}, ${decoded.trailer.write}"
                )
                appendLine("  Access bits consistent: ${if (decoded.consistent) "yes" else "no"}")
                appendLine("  Key B readable: ${if (decoded.keyBReadable) decoded.keyBHex else "no, reads as zeros"}")
            }
            appendLine("  Verdict: ${sector.verdict}")
            appendLine()
        }
        if (probeLines.isNotEmpty()) {
            probeLines.forEach { appendLine(it) }
        }
    }.trimEnd() + "\n"
}
