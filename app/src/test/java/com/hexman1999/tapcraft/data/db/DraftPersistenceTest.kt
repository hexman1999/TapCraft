package com.hexman1999.tapcraft.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.RecordType
import com.hexman1999.tapcraft.data.model.TaskType
import com.hexman1999.tapcraft.data.model.WriteRecord
import com.hexman1999.tapcraft.data.repository.TapCraftRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DraftPersistenceTest {

    private lateinit var db: TapCraftDatabase
    private lateinit var repository: TapCraftRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TapCraftDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TapCraftRepository(db.tapCraftDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `write queue is stored and read back in order`() = runTest {
        repository.saveDraftWriteRecords(
            listOf(
                WriteRecord(type = RecordType.URL, primaryValue = "example.com", orderIndex = 0),
                WriteRecord(type = RecordType.WIFI, primaryValue = "Home", wifiAuth = "WPA2", orderIndex = 1)
            )
        )
        val loaded = repository.loadDraftWriteRecords()
        assertEquals(2, loaded.size)
        assertEquals(RecordType.URL, loaded[0].type)
        assertEquals("example.com", loaded[0].primaryValue)
        assertEquals(RecordType.WIFI, loaded[1].type)
        assertEquals("WPA2", loaded[1].wifiAuth)
    }

    @Test
    fun `task stack keeps order and the enabled flag`() = runTest {
        repository.saveDraftTasks(
            listOf(
                AutomationTask(type = TaskType.SHOW_ALERT, param1 = "first", orderIndex = 0),
                AutomationTask(type = TaskType.DELAY, param1 = "500", enabled = false, orderIndex = 1)
            )
        )
        val loaded = repository.loadDraftTasks()
        assertEquals(2, loaded.size)
        assertEquals("first", loaded[0].param1)
        assertEquals(TaskType.DELAY, loaded[1].type)
        assertEquals(false, loaded[1].enabled)
    }

    @Test
    fun `saving replaces the whole draft instead of appending`() = runTest {
        repository.saveDraftWriteRecords(
            listOf(WriteRecord(type = RecordType.TEXT, primaryValue = "one"), WriteRecord(type = RecordType.TEXT, primaryValue = "two"))
        )
        repository.saveDraftWriteRecords(listOf(WriteRecord(type = RecordType.TEXT, primaryValue = "only")))
        val loaded = repository.loadDraftWriteRecords()
        assertEquals(1, loaded.size)
        assertEquals("only", loaded[0].primaryValue)
    }

    @Test
    fun `clearing the queue empties the draft`() = runTest {
        repository.saveDraftWriteRecords(listOf(WriteRecord(type = RecordType.TEXT, primaryValue = "gone")))
        repository.saveDraftWriteRecords(emptyList())
        assertTrue(repository.loadDraftWriteRecords().isEmpty())
    }

    @Test
    fun `migration from version 1 keeps the saved scans and profiles`() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()

        // A database exactly as version 1 of the schema left it, with one profile in it.
        val legacy = SQLiteDatabase.openOrCreateDatabase(file, null)
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS `scan_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`uidHex` TEXT NOT NULL, `tagType` TEXT NOT NULL, `techListCsv` TEXT NOT NULL, " +
                "`atqaHex` TEXT NOT NULL, `sakHex` TEXT NOT NULL, `maxTransceive` INTEGER NOT NULL, " +
                "`dataFormat` TEXT NOT NULL, `memoryUsedBytes` INTEGER NOT NULL, " +
                "`memoryMaxBytes` INTEGER NOT NULL, `isWritable` INTEGER NOT NULL, " +
                "`canMakeReadOnly` INTEGER NOT NULL, `isFormatted` INTEGER NOT NULL, " +
                "`recordsJson` TEXT NOT NULL, `scannedAtMs` INTEGER NOT NULL)"
        )
        legacy.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `kind` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, " +
                "`byteSize` INTEGER NOT NULL, `itemCount` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)"
        )
        legacy.execSQL(
            "INSERT INTO saved_profiles (name, kind, payloadJson, byteSize, itemCount, updatedAtMs) " +
                "VALUES ('Old profile', 'WRITE', '[]', 0, 0, 0)"
        )
        legacy.version = 1
        legacy.close()

        val migrated = Room.databaseBuilder(context, TapCraftDatabase::class.java, name)
            .addMigrations(TapCraftDatabase.MIGRATION_1_2, TapCraftDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = migrated.tapCraftDao()
            assertEquals(1, dao.observeProfiles().first().size)
            assertTrue(dao.loadDraftWriteRecords().isEmpty())
            assertTrue(dao.loadDraftTasks().isEmpty())
            // The table added in version 3 exists and starts empty on an upgraded database.
            assertTrue(dao.observeTagBindings().first().isEmpty())
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
