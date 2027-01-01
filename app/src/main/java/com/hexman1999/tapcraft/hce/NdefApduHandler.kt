package com.hexman1999.tapcraft.hce

import java.io.ByteArrayOutputStream

/**
 * Minimal NFC Forum Type 4 tag application served over ISO-DEP, which is the only kind of card
 * Android lets an app emulate. It speaks ISO 7816-4 APDUs, so a reader sees an NDEF tag: SELECT
 * the NDEF application, read the capability container, read (and optionally write) the NDEF file.
 *
 * This is deliberately not MIFARE Classic emulation: that needs Crypto1 in the NFC controller,
 * which Android does not expose to apps at all.
 */
class NdefApduHandler(
    private val maxNdefSize: Int = 0x0FFE,
    initialMessage: ByteArray = ByteArray(0)
) {

    @Volatile
    private var ndefMessage: ByteArray = initialMessage

    fun currentMessage(): ByteArray = ndefMessage

    /**
     * Starts a reader session with the message that is current now.
     *
     * The service outlives a tap, so the message must be taken from the queue at the start of each
     * session rather than once when the service happened to be created: otherwise a second tap
     * serves whatever the queue held the first time.
     */
    fun beginSession(message: ByteArray) {
        ndefMessage = message.copyOf(message.size.coerceAtMost(maxNdefSize))
        reset()
    }

    /**
     * Forgets which file was selected. A reader session always starts at the default file: without
     * this, a second reader that reads before selecting gets whatever the previous one left behind.
     */
    fun reset() {
        selectedFile = CC_FILE_ID
    }

    fun replaceMessage(message: ByteArray) {
        ndefMessage = message.copyOf(message.size.coerceAtMost(maxNdefSize))
    }

    fun handle(command: ByteArray): ByteArray {
        if (command.size < 4) return status(SW_WRONG_LENGTH)
        val cla = command[0].toInt() and 0xFF
        val ins = command[1].toInt() and 0xFF
        val p1 = command[2].toInt() and 0xFF
        val p2 = command[3].toInt() and 0xFF
        val hasData = command.size >= 5
        val lc = if (hasData) command[4].toInt() and 0xFF else 0
        val dataStart = 5
        val dataEnd = (dataStart + lc).coerceAtMost(command.size)
        val data = if (hasData && lc > 0) command.copyOfRange(dataStart, dataEnd) else ByteArray(0)

        return when {
            cla == 0x00 && ins == 0xA4 -> select(p1, p2, data)
            cla == 0x00 && ins == 0xB0 -> readBinary(p1, p2, command)
            cla == 0x00 && ins == 0xD6 -> writeBinary(p1, p2, data)
            else -> status(SW_INS_NOT_SUPPORTED)
        }
    }

    private fun select(p1: Int, p2: Int, data: ByteArray): ByteArray = when {
        // Select by name: the NDEF application AID.
        p1 == 0x04 && data.contentEquals(NDEF_AID) -> status(SW_OK)
        // Select by name: anything else is not on this card.
        p1 == 0x04 -> status(SW_FILE_NOT_FOUND)
        // Select an elementary file by its two-byte id.
        data.size >= 2 -> when {
            data[0] == CC_FILE_ID[0] && data[1] == CC_FILE_ID[1] -> {
                selectedFile = CC_FILE_ID
                status(SW_OK)
            }
            data[0] == NDEF_FILE_ID[0] && data[1] == NDEF_FILE_ID[1] -> {
                selectedFile = NDEF_FILE_ID
                status(SW_OK)
            }
            else -> status(SW_FILE_NOT_FOUND)
        }
        else -> status(SW_WRONG_LENGTH)
    }

    private var selectedFile: ByteArray = CC_FILE_ID

    private fun readBinary(p1: Int, p2: Int, command: ByteArray): ByteArray {
        val offset = (p1 shl 8) or p2
        val source = when {
            selectedFile.contentEquals(CC_FILE_ID) -> capabilityContainer()
            else -> ndefFile()
        }
        if (offset >= source.size) return status(SW_WRONG_LENGTH)
        val requested = if (command.size >= 5) command[4].toInt() and 0xFF else 0
        val length = if (requested == 0) source.size - offset else requested.coerceAtMost(source.size - offset)
        val body = source.copyOfRange(offset, offset + length)
        return body + status(SW_OK)
    }

    private fun writeBinary(p1: Int, p2: Int, data: ByteArray): ByteArray {
        if (!selectedFile.contentEquals(NDEF_FILE_ID)) return status(SW_FILE_NOT_FOUND)
        val offset = (p1 shl 8) or p2
        // Only whole-message writes are supported: offset 0 with a two-byte length prefix.
        if (offset != 0 || data.size < 2) return status(SW_WRONG_LENGTH)
        val declared = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
        if (declared > maxNdefSize || data.size < declared + 2) return status(SW_WRONG_LENGTH)
        replaceMessage(data.copyOfRange(2, declared + 2))
        return status(SW_OK)
    }

    /** Capability container: NDEF file id, max NDEF size and read/write access. */
    private fun capabilityContainer(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x00); out.write(0x0F) // CCLEN
        out.write(0x20) // mapping version 2.0
        out.write((MAX_RAPDU shr 8) and 0xFF); out.write(MAX_RAPDU and 0xFF) // MLe
        out.write((maxNdefSize shr 8) and 0xFF); out.write(maxNdefSize and 0xFF) // MLc
        out.write(0x04); out.write(0x06) // NDEF file control TLV
        out.write(NDEF_FILE_ID[0].toInt()); out.write(NDEF_FILE_ID[1].toInt())
        out.write((maxNdefSize shr 8) and 0xFF); out.write(maxNdefSize and 0xFF)
        out.write(0x00) // read access granted
        out.write(0xFF) // write access granted
        return out.toByteArray()
    }

    private fun ndefFile(): ByteArray {
        val message = ndefMessage
        val out = ByteArrayOutputStream()
        out.write((message.size shr 8) and 0xFF)
        out.write(message.size and 0xFF)
        out.write(message)
        return out.toByteArray()
    }

    private fun status(sw: Int): ByteArray =
        byteArrayOf(((sw shr 8) and 0xFF).toByte(), (sw and 0xFF).toByte())

    companion object {
        const val SW_OK = 0x9000
        const val SW_WRONG_LENGTH = 0x6700
        const val SW_FILE_NOT_FOUND = 0x6A82
        const val SW_INS_NOT_SUPPORTED = 0x6D00
        const val MAX_RAPDU = 0x003B

        val NDEF_AID = byteArrayOf(0xD2.toByte(), 0x76, 0x00, 0x00, 0x85.toByte(), 0x01, 0x01)
        val CC_FILE_ID = byteArrayOf(0xE1.toByte(), 0x03)
        val NDEF_FILE_ID = byteArrayOf(0xE1.toByte(), 0x04)
    }
}
