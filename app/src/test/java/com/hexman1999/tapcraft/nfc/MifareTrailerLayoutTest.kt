package com.hexman1999.tapcraft.nfc

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Every path that reads or writes a sector trailer has to resolve the same block.
 *
 * A 4K card is not a uniform grid: sectors 0-31 hold four blocks each, blocks 0-127, and sectors
 * 32-39 hold sixteen each, blocks 128-255. Working the trailer out as sector * blocks + blocks - 1
 * is right only for the first 32 sectors, which is why each path now asks for it instead.
 */
class MifareTrailerLayoutTest {

    @Test
    fun `the card check and the repair resolve a 4K sixteen block sector to its own trailer`() {
        assertEquals(127, MifareRepair.trailerBlockFor(31, is4k = true))
        assertEquals(143, MifareRepair.trailerBlockFor(32, is4k = true))
        assertEquals(255, MifareRepair.trailerBlockFor(39, is4k = true))
    }

    @Test
    fun `write protection resolves a 4K sixteen block sector to its own trailer`() {
        assertEquals(143, MifareWriteProtect.trailerBlockFor(32, is4k = true))
        assertEquals(159, MifareWriteProtect.trailerBlockFor(33, is4k = true))
        assertEquals(255, MifareWriteProtect.trailerBlockFor(39, is4k = true))
    }

    @Test
    fun `formatting resolves a 4K sixteen block sector to its own trailer`() {
        assertEquals(143, MifareClassicFormat.trailerBlockFor(32, is4k = true))
        assertEquals(255, MifareClassicFormat.trailerBlockFor(39, is4k = true))
    }

    @Test
    fun `the first block of a 4K sixteen block sector is the one after block 127`() {
        assertEquals(124, MifareClassicReader.firstBlockOf(31, is4k = true))
        assertEquals(128, MifareClassicReader.firstBlockOf(32, is4k = true))
        assertEquals(144, MifareClassicReader.firstBlockOf(33, is4k = true))
    }

    @Test
    fun `every path keeps the four block layout on a 1K card`() {
        assertEquals(3, MifareRepair.trailerBlockFor(0, is4k = false))
        assertEquals(63, MifareWriteProtect.trailerBlockFor(15, is4k = false))
        assertEquals(255, MifareClassicFormat.trailerBlockFor(63, is4k = false))
        assertEquals(0, MifareClassicReader.firstBlockOf(0, is4k = false))
        assertEquals(60, MifareClassicReader.firstBlockOf(15, is4k = false))
    }
}
