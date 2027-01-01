package com.hexman1999.tapcraft.hce

/**
 * The NDEF message the HCE service serves while emulation is on.
 *
 * It lives here rather than in the ViewModel because the service is created by the system when a
 * reader taps the phone, long after the screen that started it may be gone.
 */
object EmulatedNdef {

    @Volatile
    var message: ByteArray? = null
        private set

    val isActive: Boolean get() = message != null

    fun start(ndefMessage: ByteArray) {
        message = ndefMessage
    }

    fun stop() {
        message = null
    }
}
