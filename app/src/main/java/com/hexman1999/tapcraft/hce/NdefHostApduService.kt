package com.hexman1999.tapcraft.hce

import android.nfc.cardemulation.HostApduService
import android.os.Bundle

/**
 * Serves the emulated NDEF tag over ISO-DEP. Android only supports ISO 7816-4 style card
 * emulation, so this is a Type 4 tag, not a MIFARE Classic card.
 */
class NdefHostApduService : HostApduService() {

    private val handler = NdefApduHandler(initialMessage = EmulatedNdef.message ?: ByteArray(0))

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (commandApdu == null) return byteArrayOf(0x67, 0x00)
        return handler.handle(commandApdu)
    }

    override fun onDeactivated(reason: Int) = Unit
}
