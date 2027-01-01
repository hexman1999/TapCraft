package com.hexman1999.tapcraft.nfc

import android.nfc.Tag
import android.nfc.tech.NfcA

/**
 * NTAG21x password protection: PWD and PACK live in the configuration area, AUTH0 in CFG0 decides
 * from which page the tag requires PWD_AUTH, and the tag only accepts those writes when it is not
 * already protected.
 */
object NtagPassword {

    data class Chip(
        val name: String,
        val configPage: Int,
        val auth0Page: Int,
        val pwdPage: Int,
        val packPage: Int
    )

    /** GET_VERSION (0x60) answers with the chip's storage size in byte 6. */
    fun chipForVersion(version: ByteArray): Chip? {
        if (version.size < 7) return null
        if ((version[0].toInt() and 0xFF) != 0x00 || (version[1].toInt() and 0xFF) != 0x04) return null
        return when (version[6].toInt() and 0xFF) {
            0x0F -> Chip("NTAG213", configPage = 0x29, auth0Page = 0x29, pwdPage = 0x2B, packPage = 0x2C)
            0x11 -> Chip("NTAG215", configPage = 0x83, auth0Page = 0x83, pwdPage = 0x85, packPage = 0x86)
            0x13 -> Chip("NTAG216", configPage = 0xE3, auth0Page = 0xE3, pwdPage = 0xE5, packPage = 0xE6)
            else -> null
        }
    }

    /**
     * The chip a Type 2 capability container describes.
     *
     * GET_VERSION is an NXP command and not every NTAG21x-compatible chip answers it, so the
     * container in page 3 is the second way to know what a tag is: magic 0xE1, version 0x10, then
     * the data area size in eighths of a byte. The page map follows the capacity that size implies.
     */
    fun chipFromCc(cc: ByteArray): Chip? {
        if (cc.size < 4) return null
        if ((cc[0].toInt() and 0xFF) != 0xE1) return null
        if ((cc[1].toInt() and 0xFF) != 0x10) return null
        val bytes = (cc[2].toInt() and 0xFF) * 8
        return when {
            bytes <= 0 -> null
            bytes <= 0x90 -> Chip("NTAG213", configPage = 0x29, auth0Page = 0x29, pwdPage = 0x2B, packPage = 0x2C)
            bytes <= 0x1F0 -> Chip("NTAG215", configPage = 0x83, auth0Page = 0x83, pwdPage = 0x85, packPage = 0x86)
            bytes <= 0x368 -> Chip("NTAG216", configPage = 0xE3, auth0Page = 0xE3, pwdPage = 0xE5, packPage = 0xE6)
            else -> null
        }
    }

    enum class Method { GET_VERSION, CAPABILITY_CONTAINER, NONE }

    data class Identified(
        val chip: Chip?,
        val method: Method,
        val versionHex: String?,
        val ccHex: String?,
        val techs: List<String>,
        val note: String
    )

    private fun hex(bytes: ByteArray): String = bytes.joinToString(" ") { "%02X".format(it) }

    /**
     * Works out what a tag is before any password page is touched.
     *
     * It refuses on what a tag is, not on what it fails to answer: a MIFARE Classic, an ISO-DEP or
     * Type 4 card, a Type 5 card, or anything without NfcA has no NTAG21x password pages at all.
     * A Type 2 tag is identified by GET_VERSION when it answers, and otherwise by its capability
     * container, which every formatted Type 2 tag has.
     */
    fun identify(nfcA: NfcA, tag: Tag): Identified {
        val techs = tag.techList.map { it.substringAfterLast('.') }
        val notType2 = when {
            techs.contains("MifareClassic") ->
                "This is a MIFARE Classic, not an NTAG21x. Its protection is a sector key, not a PWD/PACK password, so no password page is touched."
            techs.contains("IsoDep") ->
                "This is an ISO-DEP (Type 4) tag, which has no NTAG21x password pages."
            techs.contains("NfcV") ->
                "This is an ISO 15693 (Type 5) tag, which has no NTAG21x password pages."
            !techs.contains("NfcA") ->
                "This tag does not answer over NfcA, so it has no NTAG21x password pages."
            else -> null
        }
        if (notType2 != null) {
            return Identified(null, Method.NONE, null, null, techs, "$notType2 Detected: ${techs.joinToString(", ")}.")
        }

        val version = runCatching { nfcA.transceive(byteArrayOf(0x60)) }.getOrNull()
        val versionHex = version?.let { hex(it) }
        version?.let { chipForVersion(it) }?.let { chip ->
            return Identified(
                chip,
                Method.GET_VERSION,
                versionHex,
                null,
                techs,
                "${chip.name} confirmed by GET_VERSION ($versionHex)."
            )
        }

        // No usable GET_VERSION answer: the capability container in page 3 says what the tag holds.
        val first = runCatching { nfcA.transceive(byteArrayOf(0x30, 0x00)) }.getOrNull()
        val cc = first?.takeIf { it.size >= 16 }?.copyOfRange(12, 16)
        val ccHex = cc?.let { hex(it) }
        val chip = cc?.let { chipFromCc(it) }
        if (chip == null) {
            val why = when {
                first == null || first.size < 16 ->
                    "the tag did not answer a memory read, so its capability container could not be read"
                else ->
                    "the capability container in page 3 ($ccHex) is not a valid NTAG21x container"
            }
            return Identified(
                null,
                Method.NONE,
                versionHex,
                ccHex,
                techs,
                "This tag could not be identified as an NTAG21x: $why. " +
                    "Detected: ${techs.joinToString(", ")}" +
                    (versionHex?.let { ", GET_VERSION: $it" } ?: ", GET_VERSION: no answer") + "."
            )
        }
        return Identified(
            chip,
            Method.CAPABILITY_CONTAINER,
            versionHex,
            ccHex,
            techs,
            "GET_VERSION did not answer, so the chip is read from its capability container ($ccHex): " +
                "${chip.name} by capacity. The exact revision is unknown, and the password pages " +
                "(0x${chip.auth0Page.toString(16).uppercase()}, 0x${chip.pwdPage.toString(16).uppercase()}, " +
                "0x${chip.packPage.toString(16).uppercase()}) are derived from that capacity. " +
                "Detected: ${techs.joinToString(", ")}."
        )
    }

    /**
     * A password is four bytes. It is read as hex when the text is exactly 8 hex digits,
     * otherwise as up to four ASCII characters padded with '0'.
     */
    fun parsePassword(input: String): ByteArray? {
        val clean = input.trim()
        if (clean.isEmpty()) return null
        val isHex = clean.length == 8 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
        if (isHex) return ByteArray(4) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        val ascii = clean.toByteArray(Charsets.UTF_8)
        if (ascii.size > 4) return null
        return ascii + ByteArray(4 - ascii.size) { 0x30 }
    }

    fun pwdAuth(nfcA: NfcA, password: ByteArray): ByteArray =
        nfcA.transceive(byteArrayOf(0x1B) + password)

    data class Result(val success: Boolean, val message: String, val chip: Chip? = null)

    fun apply(tag: Tag, passwordText: String): Result {
        val nfcA = NfcA.get(tag) ?: return Result(false, "Password protection needs an ISO 14443-A tag (NfcA).")
        val password = parsePassword(passwordText)
            ?: return Result(false, "The password must be 8 hex digits or up to 4 characters.")
        return try {
            nfcA.connect()
            val identified = identify(nfcA, tag)
            val chip = identified.chip ?: return Result(false, identified.note)
            // PWD and PACK first, then AUTH0 = first protected page (4), so the tag never ends up
            // protected by a password that was not written.
            nfcA.transceive(
                byteArrayOf(0xA2.toByte(), chip.pwdPage.toByte()) + password
            )
            nfcA.transceive(byteArrayOf(0xA2.toByte(), chip.packPage.toByte(), 0x00, 0x00, 0x00, 0x00))
            val cfg0 = nfcA.transceive(byteArrayOf(0x30, chip.auth0Page.toByte()))
            if (cfg0.size < 4) return Result(false, "Could not read the configuration page of ${chip.name}.")
            nfcA.transceive(
                byteArrayOf(0xA2.toByte(), chip.auth0Page.toByte(), cfg0[0], cfg0[1], cfg0[2], 0x04)
            )
            // AUTH0 alone does nothing: protection only starts when the PROT bit in ACCESS is set,
            // so that is written last, after the password it protects with.
            val cfg = nfcA.transceive(byteArrayOf(0x30, chip.auth0Page.toByte()))
            if (cfg.size < 8) return Result(false, "Could not read the ACCESS page of ${chip.name}.", chip)
            val access = (cfg[4].toInt() or 0x80).toByte()
            nfcA.transceive(byteArrayOf(0xA2.toByte(), (chip.auth0Page + 1).toByte(), access, cfg[5], cfg[6], cfg[7]))
            val check = nfcA.transceive(byteArrayOf(0x30, chip.auth0Page.toByte()))
            val state = NtagProtection.decode(check.copyOfRange(0, 4), check.copyOfRange(4, 8))
            if (state == null || !state.protected) {
                return Result(
                    false,
                    "The tag did not keep the protection bit. It is not password protected now; nothing is lost.",
                    chip
                )
            }
            val pack = runCatching { pwdAuth(nfcA, password) }.getOrNull()
            if (pack == null || pack.size < 2) {
                Result(false, "The tag refused PWD_AUTH after the write. Check the tag state before using it.", chip)
            } else {
                Result(true, "${chip.name} is now password protected. Pages from 4 up need PWD_AUTH. ${identified.note}", chip)
            }
        } catch (e: Exception) {
            Result(
                false,
                NfcErrors.describe(
                    NfcErrors.Context(
                        operation = "setting the password",
                        command = "NTAG page write (0xA2)",
                        techs = tag.techList.toList(),
                        chip = "NTAG21x"
                    ),
                    e
                )
            )
        } finally {
            runCatching { nfcA.close() }
        }
    }

    fun remove(tag: Tag, passwordText: String): Result {
        val nfcA = NfcA.get(tag) ?: return Result(false, "Password protection needs an ISO 14443-A tag (NfcA).")
        val candidates = NtagProtection.passwordCandidates(passwordText)
        if (candidates.isEmpty()) return Result(false, "Type the password first.")
        return try {
            nfcA.connect()
            val identified = identify(nfcA, tag)
            val chip = identified.chip ?: return Result(false, identified.note)
            val cfgPage = chip.auth0Page

            // 1. Authenticate with the password the user typed, in both readings a tag can have.
            var authenticated = false
            var usedHex = false
            for ((index, candidate) in candidates.withIndex()) {
                val pack = runCatching { pwdAuth(nfcA, candidate) }.getOrNull()
                if (pack != null && pack.size == 2) {
                    authenticated = true
                    usedHex = index == 0 && candidates.size == 2
                    break
                }
            }
            if (!authenticated) {
                return Result(
                    false,
                    "That password was refused by ${chip.name}. Nothing on the tag was changed. " +
                        "A refusal means the four bytes stored on the tag are not the bytes this text " +
                        "becomes: type the password exactly as it was entered in the app that set it, " +
                        "and if it was typed as 8 hex digits try the four characters instead. " +
                        "If AUTHLIM is above zero, each wrong try counts down to a permanent lock, " +
                        "so run the diagnostic before trying again.",
                    chip
                )
            }

            // 2. Clear the protection bit first: while PROT is set the tag refuses config writes
            //    from anyone who is not authenticated, including us after the session ends.
            val before = nfcA.transceive(byteArrayOf(0x30, cfgPage.toByte()))
            if (before.size < 8) return Result(false, "Could not read the configuration pages of ${chip.name}.", chip)
            val steps = ArrayList<String>()
            steps.add("Authenticated with ${if (usedHex) "the password read as 4 hex bytes" else "the password read as characters"}.")

            val access = (before[4].toInt() and 0x7F).toByte()
            nfcA.transceive(byteArrayOf(0xA2.toByte(), (cfgPage + 1).toByte(), access, before[5], before[6], before[7]))
            val afterAccess = runCatching { nfcA.transceive(byteArrayOf(0x30, cfgPage.toByte())) }.getOrNull()
            if (afterAccess == null || afterAccess.size < 8 || (afterAccess[4].toInt() and 0x80) != 0) {
                return Result(false, "The tag kept its protection bit, so nothing else was touched. It is unchanged.", chip)
            }
            steps.add("Cleared the PROT bit in ACCESS, verified by reading the page back.")

            // 3. AUTH0 back to 0xFF, which means "no page asks for the password".
            val auth0Page = afterAccess
            nfcA.transceive(
                byteArrayOf(0xA2.toByte(), cfgPage.toByte(), auth0Page[0], auth0Page[1], auth0Page[2], 0xFF.toByte())
            )
            val afterAuth0 = runCatching { nfcA.transceive(byteArrayOf(0x30, cfgPage.toByte())) }.getOrNull()
            if (afterAuth0 == null || afterAuth0.size < 8 || (afterAuth0[3].toInt() and 0xFF) != 0xFF) {
                return Result(
                    false,
                    "Protection is off but AUTH0 could not be reset. The tag is usable now; tap it again to finish.",
                    chip
                )
            }
            steps.add("Set AUTH0 to 0xFF, verified by reading the page back.")

            // 4. PWD and PACK back to the factory values. PWD is write-only: the tag reads it back
            //    as zeros whatever it holds, so only PACK can be verified.
            nfcA.transceive(byteArrayOf(0xA2.toByte(), chip.pwdPage.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
            nfcA.transceive(byteArrayOf(0xA2.toByte(), chip.packPage.toByte(), 0x00, 0x00, 0x00, 0x00))
            val afterPack = runCatching { nfcA.transceive(byteArrayOf(0x30, chip.packPage.toByte())) }.getOrNull()
            val packCleared = afterPack != null && afterPack.size >= 2 && afterPack[0] == 0.toByte() && afterPack[1] == 0.toByte()
            steps.add(
                if (packCleared) "Cleared PWD and PACK, PACK verified (PWD is write-only and cannot be read back)."
                else "Wrote the factory PWD and PACK. PACK did not read back as zero, so tap again to retry."
            )

            Result(
                packCleared,
                "${chip.name} is no longer password protected. " + steps.joinToString(" ") + " " + identified.note,
                chip
            )
        } catch (e: Exception) {
            Result(
                false,
                NfcErrors.describe(
                    NfcErrors.Context(
                        operation = "removing the password",
                        command = "NTAG page write (0xA2)",
                        techs = tag.techList.toList(),
                        chip = "NTAG21x"
                    ),
                    e
                )
            )
        } finally {
            runCatching { nfcA.close() }
        }
    }

    data class Diagnosis(
        val chip: Chip?,
        val versionHex: String,
        val configReadable: Boolean,
        val dataReadable: Boolean,
        val state: NtagProtection.State?,
        val text: String
    )

    /**
     * Reads what the tag says about itself without trying any password, so the user can see the
     * protection state in plain words before anything is changed.
     */
    fun diagnose(tag: Tag): Diagnosis {
        val nfcA = NfcA.get(tag)
            ?: return Diagnosis(null, "", false, false, null, "This tag is not ISO 14443-A, so it has no NTAG21x password pages.")
        return try {
            nfcA.connect()
            val identified = identify(nfcA, tag)
            val versionHex = identified.versionHex ?: ""
            val chip = identified.chip
            if (chip == null) {
                return Diagnosis(null, versionHex, false, false, null, identified.note)
            }
            val cfg = runCatching { nfcA.transceive(byteArrayOf(0x30, chip.auth0Page.toByte())) }.getOrNull()
            val configReadable = cfg != null && cfg.size >= 8
            val dataReadable = runCatching { nfcA.transceive(byteArrayOf(0x30, 0x04)) }.isSuccess
            val state = if (configReadable) {
                NtagProtection.decode(cfg!!.copyOfRange(0, 4), cfg.copyOfRange(4, 8))
            } else null
            val text = buildString {
                append(if (state != null) NtagProtection.describe(chip.name, state) else "${chip.name}: the configuration pages " +
                    "cannot be read without the password, which means protection is ON and the password is required " +
                    "before anything else can be seen or changed.")
                append(" ")
                if (state != null) {
                    append(if (dataReadable) "The data pages read without a password. " else "The data pages refuse to read without a password. ")
                }
                append(" ")
                append(identified.note)
            }
            Diagnosis(chip, versionHex, configReadable, dataReadable, state, text)
        } catch (e: Exception) {
            Diagnosis(
                null, "", false, false, null,
                NfcErrors.describe(
                    NfcErrors.Context(
                        operation = "reading the tag",
                        command = "GET_VERSION (0x60)",
                        techs = tag.techList.toList()
                    ),
                    e
                )
            )
        } finally {
            runCatching { nfcA.close() }
        }
    }
}
