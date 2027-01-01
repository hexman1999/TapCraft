package com.hexman1999.tapcraft.data.codec

import com.hexman1999.tapcraft.data.db.SavedProfileEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Export and re-import of the whole profile list must survive a round trip unchanged. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileArchiveTest {

    private fun profile(name: String, kind: String = "WRITE") = SavedProfileEntity(
        name = name,
        kind = kind,
        payloadJson = """[{"type":"TEXT"}]""",
        byteSize = 12,
        itemCount = 1,
        updatedAtMs = 1_700_000_000_000
    )

    @Test
    fun `round trip keeps name kind payload and counts`() {
        val original = listOf(profile("Site"), profile("Morning", "TASK"))
        val decoded = ProfileArchive.decode(ProfileArchive.encode(original))
        assertEquals(2, decoded.size)
        assertEquals(listOf("Site", "Morning"), decoded.map { it.name })
        assertEquals(listOf("WRITE", "TASK"), decoded.map { it.kind })
        assertEquals(original.map { it.payloadJson }, decoded.map { it.payloadJson })
        assertEquals(original.map { it.itemCount }, decoded.map { it.itemCount })
        assertEquals(original.map { it.byteSize }, decoded.map { it.byteSize })
    }

    @Test
    fun `imported profiles get no id so the database assigns one`() {
        val decoded = ProfileArchive.decode(ProfileArchive.encode(listOf(profile("Site"))))
        assertEquals(0L, decoded.single().id)
    }

    @Test
    fun `a file from another app is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            ProfileArchive.decode("""{"format":"something.else","profiles":[]}""")
        }
        assertThrows(IllegalArgumentException::class.java) { ProfileArchive.decode("not json") }
    }

    @Test
    fun `entries with an unknown kind or a blank name are skipped`() {
        val json = """{"format":"tapcraft.profiles","version":1,"profiles":[
            {"name":"Good","kind":"WRITE","payloadJson":"[]"},
            {"name":"Odd","kind":"OTHER","payloadJson":"[]"},
            {"name":"   ","kind":"TASK","payloadJson":"[]"},
            {"name":"NoPayload","kind":"TASK","payloadJson":""}
        ]}"""
        val decoded = ProfileArchive.decode(json)
        assertEquals(listOf("Good"), decoded.map { it.name })
    }

    @Test
    fun `an empty list encodes to a valid empty archive`() {
        val decoded = ProfileArchive.decode(ProfileArchive.encode(emptyList()))
        assertTrue(decoded.isEmpty())
    }
}
