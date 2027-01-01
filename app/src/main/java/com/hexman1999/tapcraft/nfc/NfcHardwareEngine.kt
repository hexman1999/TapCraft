package com.hexman1999.tapcraft.nfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.nfc.tech.NfcA
import android.nfc.tech.NfcB
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import com.hexman1999.tapcraft.data.codec.NdefCodec
import com.hexman1999.tapcraft.data.model.RawCommandLog
import com.hexman1999.tapcraft.data.model.ScannedTagInfo
import java.io.IOException

sealed class NfcOperationResult {
    data class Success(val message: String, val tagInfo: ScannedTagInfo? = null, val rawMessage: NdefMessage? = null) : NfcOperationResult()
    data class Error(val message: String) : NfcOperationResult()
}

object NfcHardwareEngine {

    fun inspectTag(tag: Tag): Pair<ScannedTagInfo, NdefMessage?> {
        val uidHex = NdefCodec.bytesToHex(tag.id ?: ByteArray(0), ":")
        val techNames = tag.techList.map { it.substringAfterLast('.') }

        var atqaHex = "—"
        var sakHex = "—"
        var maxTransceive = 0
        var memoryMax = 0
        var memoryUsed = 0
        var isWritable = false
        var canMakeReadOnly = false
        var isFormatted = false
        var dataFormat = "Unformatted"
        var ndefMessage: NdefMessage? = null

        val nfcA = NfcA.get(tag)
        if (nfcA != null) {
            atqaHex = NdefCodec.bytesToHex(nfcA.atqa ?: ByteArray(0), " ")
            sakHex = "0x%02X".format(nfcA.sak.toInt() and 0xFF)
            maxTransceive = maxOf(maxTransceive, nfcA.maxTransceiveLength)
        }
        val isoDep = IsoDep.get(tag)
        if (isoDep != null) {
            maxTransceive = maxOf(maxTransceive, isoDep.maxTransceiveLength)
        }
        val nfcV = NfcV.get(tag)
        if (nfcV != null) {
            maxTransceive = maxOf(maxTransceive, nfcV.maxTransceiveLength)
        }
        val nfcB = NfcB.get(tag)
        if (nfcB != null) {
            maxTransceive = maxOf(maxTransceive, nfcB.maxTransceiveLength)
        }
        val nfcF = NfcF.get(tag)
        if (nfcF != null) {
            maxTransceive = maxOf(maxTransceive, nfcF.maxTransceiveLength)
        }

        val ndef = Ndef.get(tag)
        if (ndef != null) {
            isFormatted = true
            isWritable = ndef.isWritable
            canMakeReadOnly = ndef.canMakeReadOnly()
            memoryMax = ndef.maxSize
            // ndef.type only knows the four NFC Forum types. Anything else (MIFARE Classic
            // carrying NDEF, for one) is labelled from the technology list, so the subtitle can
            // never contradict the chip name above it.
            dataFormat = when (ndef.type) {
                Ndef.NFC_FORUM_TYPE_1 -> "NFC Forum Type 1"
                Ndef.NFC_FORUM_TYPE_2 -> "NFC Forum Type 2"
                Ndef.NFC_FORUM_TYPE_3 -> "NFC Forum Type 3"
                Ndef.NFC_FORUM_TYPE_4 -> "NFC Forum Type 4"
                else -> TagFormatLabels.fallbackNdefLabel(
                    hasMifareClassic = MifareClassic.get(tag) != null,
                    hasNfcV = nfcV != null,
                    hasNfcF = nfcF != null,
                    hasIsoDep = isoDep != null,
                    hasNfcB = nfcB != null,
                    hasNfcA = nfcA != null
                )
            }
            try {
                ndef.connect()
                ndefMessage = ndef.ndefMessage ?: ndef.cachedNdefMessage
                memoryUsed = ndefMessage?.toByteArray()?.size ?: 0
            } catch (_: Exception) {
                ndefMessage = ndef.cachedNdefMessage
                memoryUsed = ndefMessage?.toByteArray()?.size ?: 0
            } finally {
                runCatching { ndef.close() }
            }
        } else if (NdefFormatable.get(tag) != null) {
            isWritable = true
            dataFormat = "NDEF Formatable (Blank)"
        }

        val tagType = detectChipName(tag, memoryMax, sakHex)
        val parsedRecords = NdefCodec.parseNdefMessage(ndefMessage)

        val info = ScannedTagInfo(
            uidHex = uidHex.ifBlank { "Unknown UID" },
            tagType = tagType,
            technologies = techNames,
            atqaHex = atqaHex,
            sakHex = sakHex,
            maxTransceive = maxTransceive,
            dataFormat = dataFormat,
            memoryUsedBytes = memoryUsed,
            memoryMaxBytes = memoryMax,
            isWritable = isWritable,
            canMakeReadOnly = canMakeReadOnly,
            isFormatted = isFormatted,
            records = parsedRecords
        )
        return info to ndefMessage
    }

    private fun detectChipName(tag: Tag, ndefMaxBytes: Int, sakHex: String): String {
        val mifareClassic = MifareClassic.get(tag)
        if (mifareClassic != null) {
            return when (mifareClassic.type) {
                MifareClassic.TYPE_CLASSIC -> "MIFARE Classic ${mifareClassic.size / 1024}K"
                MifareClassic.TYPE_PLUS -> "MIFARE Plus"
                MifareClassic.TYPE_PRO -> "MIFARE Pro"
                else -> "MIFARE Classic"
            }
        }
        val mifareUltralight = MifareUltralight.get(tag)
        if (mifareUltralight != null) {
            return when (ndefMaxBytes) {
                in 130..160 -> "NXP NTAG213"
                in 480..520 -> "NXP NTAG215"
                in 860..900 -> "NXP NTAG216"
                in 40..64 -> "MIFARE Ultralight"
                else -> if (mifareUltralight.type == MifareUltralight.TYPE_ULTRALIGHT_C) {
                    "MIFARE Ultralight C"
                } else {
                    "ISO 14443-3A · Type 2"
                }
            }
        }
        if (IsoDep.get(tag) != null) {
            return if (sakHex == "0x20") "ISO 14443-4 / DESFire" else "ISO-DEP Smart Tag"
        }
        if (NfcV.get(tag) != null) return "ISO 15693 (ICODE / Type 5)"
        if (NfcF.get(tag) != null) return "FeliCa (JIS X 6319-4)"
        if (NfcB.get(tag) != null) return "ISO 14443-3B"
        return "NFC Tag"
    }

    fun writeMessage(tag: Tag, message: NdefMessage): NfcOperationResult {
        val payloadSize = message.toByteArray().size
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            return try {
                ndef.connect()
                if (!ndef.isWritable) {
                    NfcOperationResult.Error("This tag is read-only and cannot be written.")
                } else if (ndef.maxSize < payloadSize) {
                    NfcOperationResult.Error("Tag capacity (${ndef.maxSize} B) is smaller than payload ($payloadSize B).")
                } else {
                    ndef.writeNdefMessage(message)
                    NfcOperationResult.Success("Successfully wrote $payloadSize bytes to tag.")
                }
            } catch (e: IOException) {
                NfcOperationResult.Error("Tag moved too quickly or write interrupted.")
            } catch (e: Exception) {
                NfcOperationResult.Error("Write failed: ${e.message ?: "Unknown NFC error"}")
            } finally {
                runCatching { ndef.close() }
            }
        }

        val formatable = NdefFormatable.get(tag)
        if (formatable != null) {
            return try {
                formatable.connect()
                formatable.format(message)
                NfcOperationResult.Success("Formatted blank tag and wrote $payloadSize bytes.")
            } catch (e: Exception) {
                NfcOperationResult.Error("Format & write failed: ${e.message ?: "Unknown error"}")
            } finally {
                runCatching { formatable.close() }
            }
        }

        return NfcOperationResult.Error("Tag does not support NDEF formatting.")
    }

    fun eraseTag(tag: Tag): NfcOperationResult {
        val emptyMsg = NdefMessage(arrayOf(NdefRecord(NdefRecord.TNF_EMPTY, ByteArray(0), ByteArray(0), ByteArray(0))))
        val result = writeMessage(tag, emptyMsg)
        return when (result) {
            is NfcOperationResult.Success -> NfcOperationResult.Success("Tag memory cleared with an empty NDEF record.")
            is NfcOperationResult.Error -> result
        }
    }

    fun formatTag(tag: Tag): NfcOperationResult {
        val formatable = NdefFormatable.get(tag)
        if (formatable != null) {
            return try {
                formatable.connect()
                val emptyMsg = NdefMessage(arrayOf(NdefRecord(NdefRecord.TNF_EMPTY, ByteArray(0), ByteArray(0), ByteArray(0))))
                formatable.format(emptyMsg)
                NfcOperationResult.Success("Tag formatted as clean NDEF memory.")
            } catch (e: Exception) {
                NfcOperationResult.Error("Formatting failed: ${e.message ?: "Unsupported tag"}")
            } finally {
                runCatching { formatable.close() }
            }
        }
        return if (Ndef.get(tag) != null) {
            eraseTag(tag)
        } else {
            NfcOperationResult.Error("Tag is not NDEF formatable.")
        }
    }

    fun lockReadOnly(tag: Tag): NfcOperationResult {
        val ndef = Ndef.get(tag) ?: return NfcOperationResult.Error("Tag must be NDEF-formatted before locking.")
        return try {
            ndef.connect()
            if (!ndef.canMakeReadOnly()) {
                NfcOperationResult.Error("This tag hardware does not support software read-only locking.")
            } else {
                val ok = ndef.makeReadOnly()
                if (ok) {
                    NfcOperationResult.Success("Tag is now permanently locked (Read-Only).")
                } else {
                    NfcOperationResult.Error("Lock command was rejected by the tag.")
                }
            }
        } catch (e: Exception) {
            NfcOperationResult.Error("Lock failed: ${e.message ?: "Connection lost"}")
        } finally {
            runCatching { ndef.close() }
        }
    }

    /**
     * Writes 4-byte password to NTAG21x / Ultralight EV1 config pages.
     * NTAG213: PWD=0x2B, PACK=0x2C, CFG0=0x29 (AUTH0 at byte 3)
     * NTAG215: PWD=0x85, PACK=0x86, CFG0=0x83
     * NTAG216: PWD=0xE5, PACK=0xE6, CFG0=0xE3
     */
    fun setNtagPassword(tag: Tag, passwordText: String): NfcOperationResult {
        val nfcA = NfcA.get(tag) ?: return NfcOperationResult.Error("Password protection requires NfcA (NTAG213/215/216).")
        val pwdBytes = passwordText.toByteArray(Charsets.UTF_8).let {
            if (it.size >= 4) it.copyOf(4) else it + ByteArray(4 - it.size) { 0x30 }
        }
        return try {
            nfcA.connect()
            val ndefMax = Ndef.get(tag)?.maxSize ?: 0
            val (cfg0Page, pwdPage, packPage) = when {
                ndefMax in 480..520 -> Triple(0x83, 0x85, 0x86)
                ndefMax in 860..900 -> Triple(0xE3, 0xE5, 0xE6)
                else -> Triple(0x29, 0x2B, 0x2C)
            }
            // Write PWD page
            nfcA.transceive(byteArrayOf(0xA2.toByte(), pwdPage.toByte(), pwdBytes[0], pwdBytes[1], pwdBytes[2], pwdBytes[3]))
            // Write PACK page (0x00, 0x00)
            nfcA.transceive(byteArrayOf(0xA2.toByte(), packPage.toByte(), 0x00, 0x00, 0x00, 0x00))
            // Read CFG0 and enable AUTH0 from page 0x04
            val cfg0 = nfcA.transceive(byteArrayOf(0x30, cfg0Page.toByte()))
            if (cfg0.size >= 4) {
                nfcA.transceive(byteArrayOf(0xA2.toByte(), cfg0Page.toByte(), cfg0[0], cfg0[1], cfg0[2], 0x04))
            }
            NfcOperationResult.Success("Password written to NTAG security pages.")
        } catch (e: Exception) {
            NfcOperationResult.Error("Password setup failed. Ensure chip is NTAG213/215/216: ${e.message}")
        } finally {
            runCatching { nfcA.close() }
        }
    }

    fun removeNtagPassword(tag: Tag, currentPasswordText: String): NfcOperationResult {
        val nfcA = NfcA.get(tag) ?: return NfcOperationResult.Error("Password removal requires NfcA (NTAG213/215/216).")
        val pwdBytes = currentPasswordText.toByteArray(Charsets.UTF_8).let {
            if (it.size >= 4) it.copyOf(4) else it + ByteArray(4 - it.size) { 0x30 }
        }
        return try {
            nfcA.connect()
            val ndefMax = Ndef.get(tag)?.maxSize ?: 0
            val cfg0Page = when {
                ndefMax in 480..520 -> 0x83
                ndefMax in 860..900 -> 0xE3
                else -> 0x29
            }
            // PWD_AUTH command (0x1B)
            nfcA.transceive(byteArrayOf(0x1B, pwdBytes[0], pwdBytes[1], pwdBytes[2], pwdBytes[3]))
            val cfg0 = nfcA.transceive(byteArrayOf(0x30, cfg0Page.toByte()))
            if (cfg0.size >= 4) {
                // Set AUTH0 = 0xFF to disable password protection
                nfcA.transceive(byteArrayOf(0xA2.toByte(), cfg0Page.toByte(), cfg0[0], cfg0[1], cfg0[2], 0xFF.toByte()))
            }
            NfcOperationResult.Success("Password protection disabled on tag.")
        } catch (e: Exception) {
            NfcOperationResult.Error("Unlock failed (wrong password or unsupported tag): ${e.message}")
        } finally {
            runCatching { nfcA.close() }
        }
    }

    fun sendRawCommand(tag: Tag, commandHex: String, preferredTech: String): RawCommandLog {
        val cmdBytes = NdefCodec.hexToBytes(commandHex)
        if (cmdBytes.isEmpty()) {
            return RawCommandLog(
                tech = preferredTech,
                commandHex = commandHex,
                responseHex = "Invalid hex bytes",
                responseAscii = "",
                success = false
            )
        }
        return try {
            val response: ByteArray
            val usedTech: String
            when {
                preferredTech == "IsoDep" && IsoDep.get(tag) != null -> {
                    val iso = IsoDep.get(tag)!!
                    iso.connect()
                    try { response = iso.transceive(cmdBytes) } finally { runCatching { iso.close() } }
                    usedTech = "IsoDep"
                }
                preferredTech == "NfcV" && NfcV.get(tag) != null -> {
                    val nfcv = NfcV.get(tag)!!
                    nfcv.connect()
                    try { response = nfcv.transceive(cmdBytes) } finally { runCatching { nfcv.close() } }
                    usedTech = "NfcV"
                }
                NfcA.get(tag) != null -> {
                    val nfca = NfcA.get(tag)!!
                    nfca.connect()
                    try { response = nfca.transceive(cmdBytes) } finally { runCatching { nfca.close() } }
                    usedTech = "NfcA"
                }
                IsoDep.get(tag) != null -> {
                    val iso = IsoDep.get(tag)!!
                    iso.connect()
                    try { response = iso.transceive(cmdBytes) } finally { runCatching { iso.close() } }
                    usedTech = "IsoDep"
                }
                else -> return RawCommandLog(
                    tech = preferredTech,
                    commandHex = NdefCodec.bytesToHex(cmdBytes),
                    responseHex = "Tag does not expose NfcA/IsoDep/NfcV",
                    responseAscii = "",
                    success = false
                )
            }
            RawCommandLog(
                tech = usedTech,
                commandHex = NdefCodec.bytesToHex(cmdBytes),
                responseHex = NdefCodec.bytesToHex(response),
                responseAscii = NdefCodec.bytesToAscii(response),
                success = true
            )
        } catch (e: Exception) {
            RawCommandLog(
                tech = preferredTech,
                commandHex = NdefCodec.bytesToHex(cmdBytes),
                responseHex = e.message ?: "Transceive failed",
                responseAscii = "",
                success = false
            )
        }
    }
}
