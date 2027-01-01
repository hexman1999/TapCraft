package com.hexman1999.tapcraft.hce

import android.nfc.cardemulation.HostApduService
import android.os.Bundle

/**
 * Serves the emulated NDEF tag over ISO-DEP. Android only supports ISO 7816-4 style card
 * emulation, so this is a Type 4 tag, not a MIFARE Classic card.
 */
class NdefHostApduService : HostApduService() {

    private val handler = NdefApduHandler()

    /** False between taps: the first APDU of a tap is what starts a session. */
    private var inSession = false

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (!inSession) {
            // The service instance survives between taps, so the message is taken from the queue
            // here and not at construction: that is what makes a second tap serve the current
            // queue instead of the one from the first tap.
            handler.beginSession(EmulatedNdef.message ?: ByteArray(0))
            inSession = true
        }
        // With emulation off the tag is not there at all. Answering with an empty NDEF file made a
        // reader see a tag that exists and holds nothing, which reads as a broken tag rather than
        // as no tag.
        if (EmulatedNdef.message == null) return byteArrayOf(0x6A, 0x82.toByte())
        if (commandApdu == null) return byteArrayOf(0x67, 0x00)
        return handler.handle(commandApdu)
    }

    override fun onDeactivated(reason: Int) {
        inSession = false
        handler.reset()
    }
}
