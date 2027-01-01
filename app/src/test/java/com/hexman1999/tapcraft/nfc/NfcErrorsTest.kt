package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertTrue
import org.junit.Test

class NfcErrorsTest {

    private val ctx = NfcErrors.Context(
        operation = "setting the password",
        command = "page write 0x2B",
        techs = listOf("android.nfc.tech.NfcA", "android.nfc.tech.MifareClassic"),
        chip = "MIFARE Classic 1K"
    )

    @Test
    fun `a lost tag says nothing was written after it left`() {
        val text = NfcErrors.describe(ctx, IllegalStateException("Tag was lost."))
        assertTrue(text.contains("left the reader's field"))
        assertTrue(text.contains("Hold the tag still"))
    }

    @Test
    fun `a refused transceive names the command and the chip`() {
        val text = NfcErrors.describe(ctx, java.io.IOException("Transceive failed"))
        assertTrue(text.contains("page write 0x2B"))
        assertTrue(text.contains("MIFARE Classic 1K"))
        assertTrue(text.contains("did not answer"))
    }

    @Test
    fun `an unknown command is described as unsupported`() {
        val text = NfcErrors.describe(ctx, IllegalArgumentException("command not supported"))
        assertTrue(text.contains("does not support page write 0x2B"))
    }

    @Test
    fun `a bare exception still names the operation and the chip`() {
        val text = NfcErrors.describe(ctx, RuntimeException("unknown error"))
        assertTrue(text.contains("Could not finish setting the password"))
        assertTrue(text.contains("unknown error"))
        assertTrue(text.contains("NfcA/MifareClassic"))
    }
}
