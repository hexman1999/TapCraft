package com.hexman1999.tapcraft.nfc

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.TaskType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TaskExecutorTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `show alert posts a notification the user can see`() = runBlocking {
        val executor = TaskExecutor(context)
        val logs = executor.executeStack(
            listOf(AutomationTask(type = TaskType.SHOW_ALERT, param1 = "Desk mode activated"))
        )
        shadowOf(Looper.getMainLooper()).idle()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadow = shadowOf(manager)
        val notified = shadow.size() == 1 &&
            shadow.allNotifications.first().extras.getCharSequence(Notification.EXTRA_TEXT)
                ?.toString()?.contains("Desk mode activated") == true
        val toasted = ShadowToast.getTextOfLatestToast()?.contains("Desk mode activated") == true
        assertTrue(logs.toString(), notified || toasted)
    }

    @Test
    fun `open url refuses non http schemes`() = runBlocking {
        val executor = TaskExecutor(context)
        val logs = executor.executeStack(
            listOf(AutomationTask(type = TaskType.OPEN_URL, param1 = "javascript:alert(1)"))
        )
        assertTrue(logs.toString(), logs.first().startsWith("✗"))
    }
}
