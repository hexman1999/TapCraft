package com.hexman1999.tapcraft.nfc

import android.nfc.Tag
import android.nfc.tech.NfcA
import com.hexman1999.tapcraft.data.codec.NdefCodec
import com.hexman1999.tapcraft.data.model.MemoryPage
import com.hexman1999.tapcraft.data.model.Type2MemoryDump
import java.io.ByteArrayOutputStream

/**
 * Reads the raw memory of NFC Forum Type 2 tags (NTAG213/215/216, MIFARE Ultralight) through the
 * READ command (0x30, page), which returns 16 bytes = four pages at a time.
 */
object Type2MemoryReader {

    private const val READ_COMMAND = 0x30.toByte()
    private const val PAGE_SIZE = 4
    private const val MAX_PAGES = 256

    /** Splits a raw read into 4-byte pages. Pure, so it can be tested without a tag. */
    fun pagesFrom(raw: ByteArray, startPage: Int = 0, pageSize: Int = PAGE_SIZE): List<MemoryPage> {
        if (raw.isEmpty()) return emptyList()
        val pages = mutableListOf<MemoryPage>()
        var offset = 0
        var index = startPage
        while (offset < raw.size) {
            val end = minOf(offset + pageSize, raw.size)
            pages.add(MemoryPage(index = index, bytes = raw.copyOfRange(offset, end)))
            offset = end
            index++
        }
        return pages
    }

    /** Names the chip from how much memory answered, which is how the NTAG variants differ. */
    fun chipNameFor(pageCount: Int): String = when {
        pageCount <= 0 -> "Unknown Type 2"
        pageCount <= 20 -> "MIFARE Ultralight ($pageCount pages)"
        pageCount <= 45 -> "NTAG213 ($pageCount pages)"
        pageCount <= 135 -> "NTAG215 ($pageCount pages)"
        pageCount <= 231 -> "NTAG216 ($pageCount pages)"
        else -> "Type 2 tag ($pageCount pages)"
    }

    fun read(tag: Tag, maxPages: Int = MAX_PAGES): Type2MemoryDump {
        val uid = NdefCodec.bytesToHex(tag.id ?: ByteArray(0), ":")
        val nfcA = NfcA.get(tag)
            ?: return Type2MemoryDump(
                uidHex = uid,
                chip = "Unsupported tag",
                pages = emptyList(),
                error = "This tag does not expose NfcA. A memory dump needs an ISO 14443-A Type 2 tag."
            )

        val buffer = ByteArrayOutputStream()
        var note: String? = null
        try {
            nfcA.connect()
            var page = 0
            while (page < maxPages) {
                val response = try {
                    nfcA.transceive(byteArrayOf(READ_COMMAND, page.toByte()))
                } catch (e: Exception) {
                    note = if (buffer.size() == 0) {
                        "The tag refused the read: ${e.message ?: "no response"}"
                    } else {
                        "Read stopped at page $page (end of memory or a protected area)."
                    }
                    break
                }
                if (response == null || response.isEmpty()) {
                    note = "Read stopped at page $page: the tag returned no data."
                    break
                }
                // Some tags answer a READ with a NAK after the last page; a response that is not a
                // whole number of pages still gets kept, so nothing read is thrown away.
                buffer.write(response)
                page += maxOf(response.size / PAGE_SIZE, 1)
                if (response.size < PAGE_SIZE * 4) break
                if (response.all { it == 0.toByte() || it == 0xFF.toByte() } && buffer.size() > PAGE_SIZE * 4) break
            }
        } finally {
            runCatching { nfcA.close() }
        }

        val pages = pagesFrom(buffer.toByteArray())
        return Type2MemoryDump(
            uidHex = uid,
            chip = chipNameFor(pages.size),
            pages = pages,
            error = note
        )
    }
}
