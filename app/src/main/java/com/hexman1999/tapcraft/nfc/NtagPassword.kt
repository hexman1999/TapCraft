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
            val version = runCatching { nfcA.transceive(byteArrayOf(0x60)) }.getOrNull()
            val chip = version?.let { chipForVersion(it) }
                ?: return Result(
                    false,
                    "This tag did not answer GET_VERSION as an NTAG21x, so its password pages are unknown. " +
                        "TapCraft will not guess them: writing the wrong page can make the tag unusable."
                )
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
            val pack = runCatching { pwdAuth(nfcA, password) }.getOrNull()
            if (pack == null || pack.size < 2) {
                Result(false, "The tag refused PWD_AUTH after the write. Check the tag state before using it.", chip)
            } else {
                Result(true, "${chip.name} is now password protected. Pages from 4 up need PWD_AUTH.", chip)
            }
        } catch (e: Exception) {
            Result(false, "Password setup failed: ${e.message ?: "the tag stopped responding"}")
        } finally {
            runCatching { nfcA.close() }
        }
    }

    fun remove(tag: Tag, passwordText: String): Result {
        val nfcA = NfcA.get(tag) ?: return Result(false, "Password protection needs an ISO 433-A tag (NfcA).")
        val password = parsePassword(passwordText)
            ?: return Result(false, "The password must be 8 hex digits or up to 4 characters.")
        return try {
            nfcA.connect()
            val version = runCatching { nfcA.transceive(byteArrayOf(0x60)) }.getOrNull()
            val chip = version?.let { chipForVersion(it) }
                ?: return Result(false, "This tag did not answer GET_VERSION as an NTAG21x.")
            val pack = runCatching { pwdAuth(nfcA, password) }.getOrNull()
            if (pack == null || pack.size < 2) {
                return Result(false, "That password was rejected by ${chip.name}.", chip)
            }
            val cfg0 = nfcA.transceive(byteArrayOf(0x30, chip.auth0Page.toByte()))
            if (cfg0.size < 4) return Result(false, "Could not read the configuration page of ${chip.name}.")
            nfcA.transceive(
                byteArrayOf(0xA2.toByte(), chip.auth0Page.toByte(), cfg0[0], cfg0[1], cfg0[2], 0xFF.toByte())
            )
            nfcA.transceive(byteArrayOf(0xA2.toByte(), chip.pwdPage.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
            Result(true, "${chip.name} is no longer password protected.", chip)
        } catch (e: Exception) {
            Result(false, "Removing the password failed: ${e.message ?: "the tag stopped responding"}")
        } finally {
            runCatching { nfcA.close() }
        }
    }
}
