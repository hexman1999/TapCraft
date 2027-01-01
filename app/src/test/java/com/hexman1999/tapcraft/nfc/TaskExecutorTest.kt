package com.hexman1999.tapcraft.nfc

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.TaskType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TaskExecutorTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `show alert posts a notification the user can see`() = runTest {
        val executor = TaskExecutor(context)
        val logs = executor.executeStack(
            listOf(AutomationTask(type = TaskType.SHOW_ALERT, param1 = "Desk mode activated"))
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadow = shadowOf(manager)
        assertEquals(logs.toString(), 1, shadow.size())
        val notification = shadow.allNotifications.first()
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertTrue(text, text.contains("Desk mode activated"))
    }

    @Test
    fun `open url refuses non http schemes`() = runTest {
        val executor = TaskExecutor(context)
        val logs = executor.executeStack(
            listOf(AutomationTask(type = TaskType.OPEN_URL, param1 = "javascript:alert(1)"))
        )
        assertTrue(logs.toString(), logs.first().startsWith("✗"))
    }
}
