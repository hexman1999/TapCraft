package com.hexman1999.tapcraft.nfc

/**
 * What an NTAG21x configuration area says about protection, decoded from the raw CFG0/CFG1 pages.
 *
 * CFG0 byte 3 is AUTH0: the first page that needs PWD_AUTH. CFG1 byte 0 is ACCESS, whose top bit
 * (PROT) switches protection on and whose low three bits are AUTHLIM, the number of failed
 * PWD_AUTH attempts after which the tag locks itself for good.
 */
object NtagProtection {

    data class State(
        val auth0: Int,
        val protEnabled: Boolean,
        val authLim: Int,
        val packOnFirstPage: Boolean,
        val rawCfg0: ByteArray,
        val rawCfg1: ByteArray
    ) {
        /** A tag is only really protected when PROT is set and AUTH0 still points at a page. */
        val protected: Boolean get() = protEnabled && auth0 != 0xFF
        /** AUTH0 below 0x10 means the user data pages, where NDEF lives, need the password. */
        val dataNeedsPassword: Boolean get() = protected && auth0 <= 0x0F
    }

    fun decode(cfg0: ByteArray, cfg1: ByteArray): State? {
        if (cfg0.size < 4 || cfg1.size < 4) return null
        val access = cfg1[0].toInt() and 0xFF
        return State(
            auth0 = cfg0[3].toInt() and 0xFF,
            protEnabled = access and 0x80 != 0,
            authLim = access and 0x07,
            packOnFirstPage = cfg1[1].toInt() and 0x10 != 0,
            rawCfg0 = cfg0.copyOf(4),
            rawCfg1 = cfg1.copyOf(4)
        )
    }

    /** Plain words for the user, with the numbers kept so they can be quoted to anyone helping. */
    fun describe(chipName: String, state: State): String = buildString {
        append(chipName)
        append(": ")
        if (!state.protected) {
            append("no password protection is active. ")
            if (state.protEnabled) {
                append("The PROT bit is set but AUTH0 is 0xFF, so the tag still answers everyone. ")
            } else {
                append("A password may still be stored, but the tag is not asking for it. ")
            }
        } else {
            append("password protection is ON. ")
            append("Pages from 0x")
            append(state.auth0.toString(16).uppercase().padStart(2, '0'))
            append(" upward need PWD_AUTH")
            if (state.dataNeedsPassword) append(", and that includes the data pages this app reads")
            append(". ")
        }
        append("AUTHLIM is ")
        append(state.authLim)
        if (state.authLim == 0) {
            append(" (unlimited wrong tries allowed)")
        } else {
            append(" (after ")
            append(state.authLim)
            append(" wrong passwords the tag locks itself permanently, so do not guess)")
        }
        append(".")
    }

    /**
     * The four bytes a password text can mean on a tag. A tag stores raw bytes, not text, and the
     * two apps in play disagree about how to turn typing into bytes, so both readings are offered
     * with the hex one first.
     */
    fun passwordCandidates(input: String): List<ByteArray> {
        val clean = input.trim()
        if (clean.isEmpty()) return emptyList()
        val out = ArrayList<ByteArray>(2)
        val isHex = clean.length == 8 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
        if (isHex) {
            out.add(ByteArray(4) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() })
        }
        val ascii = clean.toByteArray(Charsets.UTF_8)
        val padded = if (ascii.size >= 4) ascii.copyOf(4) else ascii + ByteArray(4 - ascii.size) { 0x30 }
        if (out.isEmpty() || !out[0].contentEquals(padded)) out.add(padded)
        return out
    }
}
