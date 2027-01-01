package com.hexman1999.tapcraft.data.codec

import android.net.Uri
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.ParsedNdefRecord
import com.hexman1999.tapcraft.data.model.RecordType
import com.hexman1999.tapcraft.data.model.TaskType
import com.hexman1999.tapcraft.data.model.WriteRecord
import com.hexman1999.tapcraft.data.model.socialProfileUrl
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale

object NdefCodec {

    private val URI_PREFIXES = arrayOf(
        "",
        "http://www.",
        "https://www.",
        "http://",
        "https://",
        "tel:",
        "mailto:",
        "ftp://anonymous:anonymous@",
        "ftp://ftp.",
        "ftps://",
        "sftp://",
        "smb://",
        "nfs://",
        "ftp://",
        "dav://",
        "news:",
        "telnet://",
        "imap:",
        "rtsp://",
        "urn:",
        "pop:",
        "sip:",
        "sips:",
        "tftp:",
        "btspp://",
        "btl2cap://",
        "btgoep://",
        "tcpobex://",
        "irdaobex://",
        "file://",
        "urn:epc:id:",
        "urn:epc:tag:",
        "urn:epc:pat:",
        "urn:epc:raw:",
        "urn:epc:",
        "urn:nfc:"
    )

    const val TASK_EXTERNAL_DOMAIN = "tapcraft.app"
    const val TASK_EXTERNAL_TYPE = "task"

    fun buildNdefMessage(records: List<WriteRecord>): NdefMessage {
        val androidRecords = records.map { toNdefRecord(it) }.toTypedArray()
        return if (androidRecords.isEmpty()) {
            NdefMessage(arrayOf(NdefRecord(NdefRecord.TNF_EMPTY, ByteArray(0), ByteArray(0), ByteArray(0))))
        } else {
            NdefMessage(androidRecords)
        }
    }

    fun buildTaskNdefMessage(tasks: List<AutomationTask>): NdefMessage {
        val json = tasksToJson(tasks.filter { it.enabled })
        val record = NdefRecord.createExternal(
            TASK_EXTERNAL_DOMAIN,
            TASK_EXTERNAL_TYPE,
            json.toByteArray(StandardCharsets.UTF_8)
        )
        return NdefMessage(arrayOf(record))
    }

    fun estimateMessageByteSize(records: List<WriteRecord>): Int {
        if (records.isEmpty()) return 0
        return records.sumOf { estimateRecordByteSize(it) }
    }

    fun estimateTaskMessageByteSize(tasks: List<AutomationTask>): Int {
        val enabled = tasks.filter { it.enabled }
        if (enabled.isEmpty()) return 0
        val payloadSize = tasksToJson(enabled).toByteArray(StandardCharsets.UTF_8).size
        val typeSize = "$TASK_EXTERNAL_DOMAIN:$TASK_EXTERNAL_TYPE".length
        return headerSize(payloadSize) + typeSize + payloadSize
    }

    private fun headerSize(payloadLength: Int): Int = if (payloadLength < 256) 3 else 6

    private fun estimateRecordByteSize(record: WriteRecord): Int {
        val payloadSize = when (record.type) {
            RecordType.TEXT, RecordType.EMERGENCY -> {
                val lang = record.languageCode.ifBlank { "en" }
                1 + lang.length + record.primaryValue.toByteArray(StandardCharsets.UTF_8).size
            }
            RecordType.URL -> {
                val full = buildUriString(record)
                1 + compressUri(full).second.size
            }
            RecordType.CUSTOM_URL, RecordType.SEARCH, RecordType.SOCIAL,
            RecordType.VIDEO, RecordType.FILE_PATH, RecordType.MAIL,
            RecordType.PHONE, RecordType.SMS, RecordType.LOCATION,
            RecordType.ADDRESS, RecordType.CRYPTO -> {
                1 + compressUri(buildUriString(record)).second.size
            }
            RecordType.APPLICATION -> record.primaryValue.toByteArray(StandardCharsets.UTF_8).size + 15
            RecordType.CONTACT -> buildVCard(record).toByteArray(StandardCharsets.UTF_8).size + 10
            RecordType.WIFI -> runCatching { buildWifiWscPayload(record) }.getOrElse { ByteArray(0) }.size + 23
            RecordType.BLUETOOTH -> {
                val nameBytes = record.secondaryValue.trim().toByteArray(StandardCharsets.UTF_8)
                val eir = if (nameBytes.isEmpty()) 0 else nameBytes.size.coerceAtMost(248) + 2
                8 + eir
            }
            RecordType.RAW_MIME -> {
                val mimeLen = record.primaryValue.ifBlank { "text/plain" }.length
                val payload = parseRawPayload(record.secondaryValue).size
                return headerSize(payload) + mimeLen + payload
            }
        }
        return headerSize(payloadSize) + 1 + payloadSize
    }

    fun recommendedTagChip(bytes: Int): String = when {
        bytes == 0 -> "No records queued"
        bytes <= 46 -> "Fits NTAG203 / Ultralight (48 B)"
        bytes <= 137 -> "Fits NTAG213 (144 B)"
        bytes <= 492 -> "Fits NTAG215 (504 B)"
        bytes <= 868 -> "Fits NTAG216 (888 B)"
        bytes <= 4096 -> "Needs DESFire / Type 4 (4 KB+)"
        else -> "Exceeds typical NFC tag size"
    }

    private fun toNdefRecord(record: WriteRecord): NdefRecord {
        return when (record.type) {
            RecordType.TEXT, RecordType.EMERGENCY -> {
                val lang = record.languageCode.ifBlank { "en" }
                createTextRecord(record.primaryValue, lang)
            }
            RecordType.APPLICATION -> {
                NdefRecord.createApplicationRecord(record.primaryValue.trim())
            }
            RecordType.CONTACT -> {
                val vcard = buildVCard(record)
                NdefRecord.createMime("text/vcard", vcard.toByteArray(StandardCharsets.UTF_8))
            }
            RecordType.WIFI -> {
                val wscBytes = buildWifiWscPayload(record)
                NdefRecord.createMime("application/vnd.wfa.wsc", wscBytes)
            }
            RecordType.BLUETOOTH -> {
                val payload = buildBluetoothOobPayload(record.primaryValue, record.secondaryValue)
                NdefRecord.createMime("application/vnd.bluetooth.ep.oob", payload)
            }
            RecordType.RAW_MIME -> {
                val mime = record.primaryValue.trim().ifBlank { "text/plain" }
                val bytes = parseRawPayload(record.secondaryValue)
                NdefRecord.createMime(mime, bytes)
            }
            else -> {
                val uriStr = buildUriString(record)
                NdefRecord.createUri(uriStr)
            }
        }
    }

    fun buildUriString(record: WriteRecord): String = when (record.type) {
        RecordType.URL -> {
            val raw = record.primaryValue.trim()
            if (raw.contains("://")) raw else "${record.schemePrefix}$raw"
        }
        RecordType.CUSTOM_URL, RecordType.VIDEO, RecordType.FILE_PATH -> record.primaryValue.trim()
        RecordType.SEARCH -> "https://www.google.com/search?q=${Uri.encode(record.primaryValue.trim())}"
        RecordType.SOCIAL -> socialProfileUrl(record.socialPlatform, record.primaryValue)
        RecordType.MAIL -> {
            val to = record.primaryValue.trim()
            val subject = record.secondaryValue.trim()
            val body = record.extraValue.trim()
            val params = mutableListOf<String>()
            if (subject.isNotEmpty()) params.add("subject=${Uri.encode(subject)}")
            if (body.isNotEmpty()) params.add("body=${Uri.encode(body)}")
            if (params.isEmpty()) "mailto:$to" else "mailto:$to?${params.joinToString("&")}"
        }
        RecordType.PHONE -> "tel:${record.primaryValue.trim().replace(" ", "")}"
        RecordType.SMS -> {
            val num = record.primaryValue.trim().replace(" ", "")
            val body = record.secondaryValue.trim()
            if (body.isNotEmpty()) "sms:$num?body=${Uri.encode(body)}" else "sms:$num"
        }
        RecordType.LOCATION -> {
            val coords = record.primaryValue.trim().ifBlank { "0,0" }
            val label = record.secondaryValue.trim()
            if (label.isNotEmpty()) "geo:$coords?q=${Uri.encode(label)}" else "geo:$coords"
        }
        RecordType.ADDRESS -> "geo:0,0?q=${Uri.encode(record.primaryValue.trim())}"
        RecordType.CRYPTO -> {
            val scheme = record.schemePrefix.ifBlank { "bitcoin:" }
            val addr = record.primaryValue.trim()
            val amount = record.secondaryValue.trim()
            if (amount.isNotEmpty()) "$scheme$addr?amount=$amount" else "$scheme$addr"
        }
        else -> record.primaryValue.trim()
    }

    private fun createTextRecord(text: String, languageCode: String): NdefRecord {
        val langBytes = languageCode.toByteArray(StandardCharsets.US_ASCII)
        val textBytes = text.toByteArray(StandardCharsets.UTF_8)
        val payload = ByteArray(1 + langBytes.size + textBytes.size)
        payload[0] = (langBytes.size and 0x3F).toByte()
        System.arraycopy(langBytes, 0, payload, 1, langBytes.size)
        System.arraycopy(textBytes, 0, payload, 1 + langBytes.size, textBytes.size)
        return NdefRecord(NdefRecord.TNF_WELL_KNOWN, NdefRecord.RTD_TEXT, ByteArray(0), payload)
    }

    private fun compressUri(uri: String): Pair<Byte, ByteArray> {
        for (i in 1 until URI_PREFIXES.size) {
            if (uri.startsWith(URI_PREFIXES[i])) {
                val remainder = uri.substring(URI_PREFIXES[i].length)
                return i.toByte() to remainder.toByteArray(StandardCharsets.UTF_8)
            }
        }
        return 0.toByte() to uri.toByteArray(StandardCharsets.UTF_8)
    }

    private fun buildVCard(record: WriteRecord): String {
        val name = record.primaryValue.trim()
        val phone = record.secondaryValue.trim()
        val email = record.extraValue.trim()
        return buildString {
            appendLine("BEGIN:VCARD")
            appendLine("VERSION:3.0")
            // vCard 3.0 requires both the structured name (N) and the formatted name (FN).
            // Contacts apps fall back to the file name or drop the contact when N is missing.
            appendLine("N:${structuredName(name)}")
            appendLine("FN:${escapeVCard(name)}")
            if (phone.isNotEmpty()) appendLine("TEL;TYPE=CELL:${escapeVCard(phone)}")
            if (email.isNotEmpty()) appendLine("EMAIL;TYPE=INTERNET:${escapeVCard(email)}")
            append("END:VCARD")
        }
    }

    /**
     * Splits a display name into the vCard N components family;given;additional;prefix;suffix.
     * The last word is treated as the family name, which is the common order for the names
     * people put on a business card; everything before it becomes the given name.
     */
    private fun structuredName(name: String): String {
        val parts = name.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> ";;;;"
            parts.size == 1 -> ";${escapeVCard(parts[0])};;;"
            else -> "${escapeVCard(parts.last())};${escapeVCard(parts.dropLast(1).joinToString(" "))};;;"
        }
    }

    private fun escapeVCard(value: String): String = value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r", "")
        .replace("\n", "\\n")

    /**
     * Wi-Fi Simple Configuration auth/encryption values (WSC 2.0, table 6 and 7).
     *
     * WSC has no value for WPA3 (SAE): a handover credential cannot express it, so writing one
     * would produce a tag that silently asks the phone for WPA2. Such records are refused
     * instead of being downgraded.
     */
    private data class WifiSecurity(val authType: Int, val encryptionType: Int)

    private fun wifiSecurity(auth: String): WifiSecurity? = when (auth.trim().uppercase(Locale.US)) {
        "OPEN" -> WifiSecurity(0x0001, 0x0001) // Open, no encryption
        "WEP" -> WifiSecurity(0x0001, 0x0002) // WEP runs under the open auth type
        "WPA" -> WifiSecurity(0x0002, 0x0008) // WPA-Personal, AES
        "WPA2" -> WifiSecurity(0x0020, 0x0008) // WPA2-Personal, AES
        "WPA/WPA2" -> WifiSecurity(0x0022, 0x0008) // mixed mode
        else -> null
    }

    /** Returns a user-facing reason when the queued records cannot be written as they are. */
    fun unsupportedWriteProblem(records: List<WriteRecord>): String? {
        records.forEachIndexed { index, record ->
            if (record.type == RecordType.WIFI) {
                val label = record.primaryValue.ifBlank { "record ${index + 1}" }
                if (record.primaryValue.isBlank()) return "Wi-Fi record: the network name (SSID) is empty."
                if (wifiSecurity(record.wifiAuth) == null) {
                    return "Wi-Fi \"$label\": ${record.wifiAuth} cannot be provisioned over NFC. " +
                        "Wi-Fi Simple Configuration has no WPA3 value, so the tag would hand out a WPA2 credential. " +
                        "Use WPA2, WPA/WPA2 or OPEN."
                }
            }
        }
        return null
    }

    // Real NFC Forum WSC (Wi-Fi Simple Configuration) TLV binary payload
    private fun buildWifiWscPayload(record: WriteRecord): ByteArray {
        val ssidBytes = record.primaryValue.toByteArray(StandardCharsets.UTF_8)
        val keyBytes = record.secondaryValue.toByteArray(StandardCharsets.UTF_8)
        val security = wifiSecurity(record.wifiAuth)
            ?: throw IllegalArgumentException(
                "Wi-Fi auth type '${record.wifiAuth}' has no Wi-Fi Simple Configuration value"
            )
        val authCode: Short = security.authType.toShort()
        val encCode: Short = security.encryptionType.toShort()

        val cred = ByteArrayOutputStream()
        writeTlv(cred, 0x1026, byteArrayOf(0x01)) // Network Index
        writeTlv(cred, 0x1045, ssidBytes) // SSID
        writeTlv(cred, 0x1003, shortToBytes(authCode)) // Auth Type
        writeTlv(cred, 0x100F, shortToBytes(encCode)) // Encryption Type
        writeTlv(cred, 0x1027, keyBytes) // Network Key
        writeTlv(cred, 0x1020, byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())) // Broadcast MAC
        val credBytes = cred.toByteArray()

        val root = ByteArrayOutputStream()
        writeTlv(root, 0x100E, credBytes) // Credential container
        return root.toByteArray()
    }

    /**
     * Builds Bluetooth BR/EDR Secure Simple Pairing OOB data (NFC Forum AD-BTSSP, table 2):
     * a 2-byte little-endian length covering the whole block, the 6-byte BD_ADDR in
     * little-endian order, then optional EIR data. The minimum block is 8 bytes; the EIR
     * entry for the device name is what makes a reader show a name instead of a bare address.
     */
    private fun buildBluetoothOobPayload(mac: String, deviceName: String = ""): ByteArray {
        val clean = mac.replace(":", "").replace("-", "").replace(" ", "").uppercase(Locale.US)
        val macBytes = if (clean.length == 12) {
            hexToBytes(clean).reversedArray() // OOB stores BD_ADDR in little-endian
        } else {
            ByteArray(6)
        }
        val eir = ByteArrayOutputStream()
        val nameBytes = deviceName.trim().toByteArray(StandardCharsets.UTF_8)
        if (nameBytes.isNotEmpty()) {
            val capped = nameBytes.copyOf(nameBytes.size.coerceAtMost(248))
            eir.write(capped.size + 1) // EIR AD length covers the type byte
            eir.write(0x09) // Complete Local Name
            eir.write(capped)
        }
        val eirBytes = eir.toByteArray()
        val total = 8 + eirBytes.size
        val payload = ByteArray(total)
        payload[0] = (total and 0xFF).toByte()
        payload[1] = ((total shr 8) and 0xFF).toByte()
        System.arraycopy(macBytes, 0, payload, 2, 6)
        System.arraycopy(eirBytes, 0, payload, 8, eirBytes.size)
        return payload
    }

    /** Reads an OOB block back: declared length, BD_ADDR and the EIR local name if present. */
    private fun decodeBluetoothOob(payload: ByteArray): String {
        if (payload.size < 8) return "Malformed OOB record (${payload.size} B, minimum is 8)"
        val declared = (payload[0].toInt() and 0xFF) or ((payload[1].toInt() and 0xFF) shl 8)
        val mac = payload.copyOfRange(2, 8).reversedArray().joinToString(":") { "%02X".format(it) }
        val end = declared.coerceAtMost(payload.size)
        val name = StringBuilder()
        var i = 8
        while (i + 2 <= end) {
            val adLength = payload[i].toInt() and 0xFF
            if (adLength == 0 || i + 1 + adLength > end) break
            val adType = payload[i + 1].toInt() and 0xFF
            if (adType == 0x08 || adType == 0x09) {
                name.append(String(payload, i + 2, adLength - 1, StandardCharsets.UTF_8))
            }
            i += 1 + adLength
        }
        return buildString {
            append("MAC: $mac")
            if (name.isNotBlank()) append("\nName: ${name.toString()}")
            if (declared != payload.size) append("\nDeclared length $declared B, actual ${payload.size} B")
        }
    }

    private fun writeTlv(out: ByteArrayOutputStream, type: Int, value: ByteArray) {
        out.write((type shr 8) and 0xFF)
        out.write(type and 0xFF)
        out.write((value.size shr 8) and 0xFF)
        out.write(value.size and 0xFF)
        out.write(value)
    }

    private fun shortToBytes(value: Short): ByteArray =
        byteArrayOf(((value.toInt() shr 8) and 0xFF).toByte(), (value.toInt() and 0xFF).toByte())

    private fun parseRawPayload(input: String): ByteArray {
        val trimmed = input.trim()
        val hexCandidate = trimmed.replace(" ", "").replace(":", "").replace("0x", "")
        return if (hexCandidate.isNotEmpty() && hexCandidate.length % 2 == 0 && hexCandidate.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } && trimmed.contains(" ")) {
            hexToBytes(hexCandidate)
        } else {
            trimmed.toByteArray(StandardCharsets.UTF_8)
        }
    }

    fun parseNdefMessage(message: NdefMessage?): List<ParsedNdefRecord> {
        if (message == null) return emptyList()
        return message.records.mapIndexed { idx, record -> parseRecord(idx, record) }
    }

    private fun parseRecord(index: Int, record: NdefRecord): ParsedNdefRecord {
        val payload = record.payload ?: ByteArray(0)
        val hex = bytesToHex(payload)
        val tnfName = when (record.tnf) {
            NdefRecord.TNF_EMPTY -> "Empty"
            NdefRecord.TNF_WELL_KNOWN -> "Well-Known (NFC Forum)"
            NdefRecord.TNF_MIME_MEDIA -> "MIME Media"
            NdefRecord.TNF_ABSOLUTE_URI -> "Absolute URI"
            NdefRecord.TNF_EXTERNAL_TYPE -> "External Type"
            NdefRecord.TNF_UNCHANGED -> "Unchanged"
            else -> "Unknown"
        }

        val typeStr = String(record.type ?: ByteArray(0), StandardCharsets.US_ASCII)

        return when {
            record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_TEXT) -> {
                if (payload.isEmpty()) {
                    ParsedNdefRecord(index, tnfName, "Text", "RTD_TEXT", "Empty Text", "", hex, 0)
                } else {
                    val isUtf16 = (payload[0].toInt() and 0x80) != 0
                    val langLen = payload[0].toInt() and 0x3F
                    val lang = if (payload.size > langLen) String(payload, 1, langLen, StandardCharsets.US_ASCII) else "en"
                    val charset: Charset = if (isUtf16) Charsets.UTF_16 else StandardCharsets.UTF_8
                    val text = if (payload.size > 1 + langLen) String(payload, 1 + langLen, payload.size - 1 - langLen, charset) else ""
                    ParsedNdefRecord(index, tnfName, "Text", "RTD_TEXT", "Text ($lang)", text, hex, payload.size, languageCode = lang)
                }
            }
            record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_URI) -> {
                val uri = if (payload.isNotEmpty()) {
                    val prefixCode = payload[0].toInt() and 0xFF
                    val prefix = if (prefixCode in URI_PREFIXES.indices) URI_PREFIXES[prefixCode] else ""
                    prefix + String(payload, 1, payload.size - 1, StandardCharsets.UTF_8)
                } else ""
                ParsedNdefRecord(index, tnfName, "URI", "RTD_URI", "URI Link", uri, hex, payload.size, actionableUri = uri)
            }
            record.tnf == NdefRecord.TNF_MIME_MEDIA && typeStr.equals("application/vnd.wfa.wsc", true) -> {
                val parsed = decodeWifiWsc(payload)
                ParsedNdefRecord(index, tnfName, "Wi-Fi", typeStr, "Wi-Fi Configuration", parsed, hex, payload.size)
            }
            record.tnf == NdefRecord.TNF_MIME_MEDIA && typeStr.contains("vcard", true) -> {
                val vcard = String(payload, StandardCharsets.UTF_8)
                ParsedNdefRecord(index, tnfName, "Contact", typeStr, "vCard Contact", vcard, hex, payload.size)
            }
            record.tnf == NdefRecord.TNF_MIME_MEDIA && typeStr.equals("application/vnd.bluetooth.ep.oob", true) -> {
                ParsedNdefRecord(index, tnfName, "Bluetooth", typeStr, "Bluetooth Pairing", decodeBluetoothOob(payload), hex, payload.size)
            }
            record.tnf == NdefRecord.TNF_EXTERNAL_TYPE && typeStr.equals("android.com:pkg", true) -> {
                val pkg = String(payload, StandardCharsets.UTF_8)
                ParsedNdefRecord(index, tnfName, "App Record", "AAR", "Launch Android App", pkg, hex, payload.size)
            }
            record.tnf == NdefRecord.TNF_EXTERNAL_TYPE && typeStr.equals("$TASK_EXTERNAL_DOMAIN:$TASK_EXTERNAL_TYPE", true) -> {
                val rawJson = String(payload, StandardCharsets.UTF_8)
                val count = parseTasksFromJson(rawJson).size
                ParsedNdefRecord(
                    index, tnfName, "Automation", typeStr,
                    "TapCraft Task Stack ($count)", rawJson, hex, payload.size,
                    isTaskPayload = true
                )
            }
            record.tnf == NdefRecord.TNF_ABSOLUTE_URI -> {
                val uri = String(payload, StandardCharsets.UTF_8)
                ParsedNdefRecord(index, tnfName, "Absolute URI", typeStr, "URI", uri, hex, payload.size, actionableUri = uri)
            }
            record.tnf == NdefRecord.TNF_EMPTY -> {
                ParsedNdefRecord(index, tnfName, "Empty", "EMPTY", "Empty Record", "(No data)", "", 0)
            }
            else -> {
                val text = String(payload, StandardCharsets.UTF_8).replace(Regex("[^\\x20-\\x7E\\n]"), ".")
                ParsedNdefRecord(index, tnfName, typeStr.ifBlank { "Raw Data" }, typeStr.ifBlank { "RAW" }, "Payload", text, hex, payload.size)
            }
        }
    }

    private fun decodeWifiWsc(data: ByteArray): String {
        var ssid = ""
        var key = ""
        var auth = ""
        fun walk(buf: ByteArray, start: Int, end: Int) {
            var i = start
            while (i + 4 <= end) {
                val type = ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
                val len = ((buf[i + 2].toInt() and 0xFF) shl 8) or (buf[i + 3].toInt() and 0xFF)
                val valStart = i + 4
                val valEnd = (valStart + len).coerceAtMost(end)
                when (type) {
                    0x100E -> walk(buf, valStart, valEnd)
                    0x1045 -> ssid = String(buf, valStart, valEnd - valStart, StandardCharsets.UTF_8)
                    0x1027 -> key = String(buf, valStart, valEnd - valStart, StandardCharsets.UTF_8)
                    0x1003 -> if (valEnd - valStart >= 2) {
                        val code = ((buf[valStart].toInt() and 0xFF) shl 8) or (buf[valStart + 1].toInt() and 0xFF)
                        auth = when (code) {
                            0x0001 -> "Open"
                            0x0002 -> "WPA-Personal"
                            0x0020 -> "WPA2-Personal"
                            0x0022 -> "WPA/WPA2 mixed"
                            else -> "0x%04X".format(code)
                        }
                    }
                }
                i = valEnd
            }
        }
        walk(data, 0, data.size)
        return buildString {
            append("SSID: ${ssid.ifBlank { "Unknown" }}")
            if (auth.isNotBlank()) append("\nSecurity: $auth")
            if (key.isNotBlank()) append("\nKey: $key")
        }
    }

    fun bytesToHex(bytes: ByteArray, separator: String = " "): String =
        bytes.joinToString(separator) { "%02X".format(it) }

    fun hexToBytes(raw: String): ByteArray {
        val clean = raw.replace(" ", "").replace(":", "").replace("-", "").replace(",", "").replace("0x", "")
        if (clean.isEmpty() || clean.length % 2 != 0) return ByteArray(0)
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun bytesToAscii(bytes: ByteArray): String =
        bytes.map { b ->
            val c = b.toInt() and 0xFF
            if (c in 32..126) c.toChar() else '.'
        }.joinToString("")

    // JSON helpers for Room persistence and SAF export/import
    fun parsedRecordsToJson(records: List<ParsedNdefRecord>): String {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(JSONObject().apply {
                put("index", r.index)
                put("tnfName", r.tnfName)
                put("typeLabel", r.typeLabel)
                put("formatLabel", r.formatLabel)
                put("title", r.title)
                put("content", r.content)
                put("payloadHex", r.payloadHex)
                put("payloadSize", r.payloadSize)
                put("languageCode", r.languageCode ?: "")
                put("actionableUri", r.actionableUri ?: "")
                put("isTaskPayload", r.isTaskPayload)
            })
        }
        return arr.toString()
    }

    fun parseRecordsFromJson(json: String): List<ParsedNdefRecord> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ParsedNdefRecord(
                    index = o.optInt("index", i),
                    tnfName = o.optString("tnfName", "Unknown"),
                    typeLabel = o.optString("typeLabel", "Data"),
                    formatLabel = o.optString("formatLabel", "RAW"),
                    title = o.optString("title", "Record"),
                    content = o.optString("content", ""),
                    payloadHex = o.optString("payloadHex", ""),
                    payloadSize = o.optInt("payloadSize", 0),
                    languageCode = o.optString("languageCode").ifBlank { null },
                    actionableUri = o.optString("actionableUri").ifBlank { null },
                    isTaskPayload = o.optBoolean("isTaskPayload", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun writeRecordsToJson(records: List<WriteRecord>): String {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("type", r.type.name)
                put("primaryValue", r.primaryValue)
                put("secondaryValue", r.secondaryValue)
                put("extraValue", r.extraValue)
                put("languageCode", r.languageCode)
                put("schemePrefix", r.schemePrefix)
                put("wifiAuth", r.wifiAuth)
                put("wifiHidden", r.wifiHidden)
                put("socialPlatform", r.socialPlatform)
                put("orderIndex", r.orderIndex)
            })
        }
        return arr.toString()
    }

    fun parseWriteRecordsFromJson(json: String): List<WriteRecord> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val type = runCatching { RecordType.valueOf(o.optString("type", "TEXT")) }.getOrDefault(RecordType.TEXT)
                WriteRecord(
                    id = o.optString("id"),
                    type = type,
                    primaryValue = o.optString("primaryValue"),
                    secondaryValue = o.optString("secondaryValue"),
                    extraValue = o.optString("extraValue"),
                    languageCode = o.optString("languageCode", "en"),
                    schemePrefix = o.optString("schemePrefix", "https://"),
                    wifiAuth = o.optString("wifiAuth", "WPA2"),
                    wifiHidden = o.optBoolean("wifiHidden", false),
                    socialPlatform = o.optString("socialPlatform", "GitHub"),
                    orderIndex = o.optInt("orderIndex", i)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun tasksToJson(tasks: List<AutomationTask>): String {
        val arr = JSONArray()
        tasks.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("type", t.type.name)
                put("param1", t.param1)
                put("param2", t.param2)
                put("enabled", t.enabled)
                put("orderIndex", t.orderIndex)
            })
        }
        return arr.toString()
    }

    /**
     * Parses a task stack. Entries whose type this build does not know are dropped rather than
     * coerced into a default task: a payload from a tag must never be able to pick a task type
     * by being wrong about it.
     */
    fun parseTasksFromJson(json: String): List<AutomationTask> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until minOf(arr.length(), TaskPayloadValidator.MAX_TASKS)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val type = runCatching { TaskType.valueOf(o.optString("type")) }.getOrNull() ?: continue
                    add(
                        AutomationTask(
                            id = o.optString("id"),
                            type = type,
                            param1 = o.optString("param1"),
                            param2 = o.optString("param2"),
                            enabled = o.optBoolean("enabled", true),
                            orderIndex = o.optInt("orderIndex", i)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
