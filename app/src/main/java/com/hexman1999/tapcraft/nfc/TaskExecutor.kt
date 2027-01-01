package com.hexman1999.tapcraft.nfc

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hexman1999.tapcraft.R
import com.hexman1999.tapcraft.data.model.AutomationTask
import com.hexman1999.tapcraft.data.model.TaskType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TaskExecutor(private val context: Context) {

    private var torchEnabled = false
    private var tts: TextToSpeech? = null
    private val httpClient = OkHttpClient()

    suspend fun executeStack(
        tasks: List<AutomationTask>,
        delayMs: Int = 0,
        stopOnError: Boolean = false
    ): List<String> {
        val activeTasks = tasks.filter { it.enabled }
        if (activeTasks.isEmpty()) return listOf("No enabled tasks in this stack.")
        val logs = mutableListOf<String>()
        val pause = TaskStackOptions.clampDelay(delayMs)
        activeTasks.forEachIndexed { index, task ->
            if (index > 0 && pause > 0) delay(pause.toLong())
            val result = runCatching { executeSingle(task) }.getOrElse {
                "✗ ${task.type.title}: ${it.message ?: "Failed"}"
            }
            logs.add(result)
            if (TaskStackOptions.shouldStop(stopOnError, result)) {
                logs.add(TaskStackOptions.stoppedLine(activeTasks.size - index - 1))
                return logs
            }
        }
        return logs
    }

    private suspend fun executeSingle(task: AutomationTask): String {
        val p1 = resolveVariables(task.param1)
        val p2 = resolveVariables(task.param2)

        return when (task.type) {
            TaskType.SET_MEDIA_VOLUME -> setVolume(AudioManager.STREAM_MUSIC, p1, "Media")
            TaskType.SET_RING_VOLUME -> setVolume(AudioManager.STREAM_RING, p1, "Ring")
            TaskType.SET_ALARM_VOLUME -> setVolume(AudioManager.STREAM_ALARM, p1, "Alarm")
            TaskType.MEDIA_PLAY_PAUSE -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Media Play/Pause")
            TaskType.MEDIA_NEXT -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Next Track")
            TaskType.SPEAK_TEXT -> speak(p1.ifBlank { "NFC task executed" })
            TaskType.TOGGLE_FLASHLIGHT -> toggleTorch(p1)
            TaskType.VIBRATE -> triggerVibration(p1.toLongOrNull()?.coerceIn(40L, 2000L) ?: 250L)
            TaskType.OPEN_WIFI_SETTINGS -> launchActivity(Intent(Settings.ACTION_WIFI_SETTINGS), "Opened Wi-Fi settings")
            TaskType.OPEN_BLUETOOTH_SETTINGS -> launchActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Opened Bluetooth settings")
            TaskType.OPEN_DISPLAY_SETTINGS -> launchActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS), "Opened Display settings")
            TaskType.OPEN_SOUND_SETTINGS -> launchActivity(Intent(Settings.ACTION_SOUND_SETTINGS), "Opened Sound settings")
            TaskType.LAUNCH_APP -> {
                val launch = context.packageManager.getLaunchIntentForPackage(p1.trim())
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    "✓ Launched $p1"
                } else {
                    "✗ App not found: $p1"
                }
            }
            TaskType.OPEN_URL -> {
                val url = if (SCHEME_PREFIX.containsMatchIn(p1.trim())) p1.trim() else "https://${p1.trim()}"
                if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                    "✗ Only http and https links can be opened"
                } else {
                    launchActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Opened $url")
                }
            }
            TaskType.OPEN_MAPS -> {
                val uri = Uri.parse("geo:0,0?q=${Uri.encode(p1)}")
                launchActivity(Intent(Intent.ACTION_VIEW, uri), "Opened Maps for \"$p1\"")
            }
            TaskType.DIAL_NUMBER -> launchActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$p1")), "Opened dialer for $p1")
            TaskType.COMPOSE_SMS -> {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$p1")).apply {
                    putExtra("sms_body", p2)
                }
                launchActivity(intent, "Opened SMS draft to $p1")
            }
            TaskType.COMPOSE_EMAIL -> {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$p1")).apply {
                    putExtra(Intent.EXTRA_SUBJECT, p2)
                }
                launchActivity(intent, "Opened email draft to $p1")
            }
            TaskType.COPY_CLIPBOARD -> {
                withContext(Dispatchers.Main) {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("TapCraft", p1))
                }
                "✓ Copied \"${p1.take(40)}\" to clipboard"
            }
            TaskType.SHOW_ALERT -> showAlert(p1.ifBlank { "Task completed" })
            TaskType.SET_TIMER -> {
                val secs = p1.toIntOrNull()?.coerceAtLeast(1) ?: 60
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, secs)
                    putExtra(AlarmClock.EXTRA_MESSAGE, p2.ifBlank { "TapCraft Timer" })
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                launchActivity(intent, "Started ${secs}s timer")
            }
            TaskType.SET_ALARM -> {
                val parts = p1.split(":")
                val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
                val min = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 30
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, min)
                    putExtra(AlarmClock.EXTRA_MESSAGE, p2.ifBlank { "TapCraft Alarm" })
                }
                launchActivity(intent, "Alarm queued for %02d:%02d".format(hour, min))
            }
            TaskType.DELAY -> {
                val ms = p1.toLongOrNull()?.coerceIn(50L, 10000L) ?: 500L
                delay(ms)
                "✓ Paused ${ms}ms"
            }
            TaskType.HTTP_WEBHOOK -> executeWebhook(p1, p2.ifBlank { "GET" })
        }
    }

    /**
     * Shows the alert a task asked for. A notification is the durable form, but posting one
     * needs the POST_NOTIFICATIONS grant on Android 13+, so an in-app toast is the fallback
     * that always reaches the user.
     */
    private fun showAlert(message: String): String {
        val notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED)
        if (notificationsAllowed) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(ALERT_CHANNEL_ID, "Task alerts", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
            val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(ALERT_NOTIFICATION_ID, notification)
            return "✓ Alert shown: $message"
        }
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
        return "✓ Alert shown as a toast (notifications are off for TapCraft): $message"
    }

    private fun setVolume(stream: Int, percentStr: String, label: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val pct = (percentStr.toIntOrNull() ?: 50).coerceIn(0, 100)
        val max = am.getStreamMaxVolume(stream)
        val target = ((pct / 100f) * max).toInt()
        am.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
        return "✓ $label volume set to $pct%"
    }

    private fun sendMediaKey(keyCode: Int, label: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val time = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_UP, keyCode, 0))
        return "✓ Dispatched $label"
    }

    private suspend fun speak(text: String): String {
        withContext(Dispatchers.Main) {
            if (tts == null) {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tapcraft_tts")
                    }
                }
            } else {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tapcraft_tts")
            }
        }
        return "✓ Speaking: \"${text.take(40)}\""
    }

    private fun toggleTorch(mode: String): String {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "✗ No flash unit found on device"
        torchEnabled = when (mode.trim().uppercase(Locale.US)) {
            "ON" -> true
            "OFF" -> false
            else -> !torchEnabled
        }
        cm.setTorchMode(camId, torchEnabled)
        return "✓ Flashlight turned ${if (torchEnabled) "ON" else "OFF"}"
    }

    @Suppress("DEPRECATION")
    private fun triggerVibration(durationMs: Long): String {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            vibrator.vibrate(durationMs)
        }
        return "✓ Vibrated for ${durationMs}ms"
    }

    private fun launchActivity(intent: Intent, successMessage: String): String {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "✓ $successMessage"
        } catch (e: Exception) {
            "✗ Unable to open target app/setting"
        }
    }

    private suspend fun executeWebhook(url: String, method: String): String = withContext(Dispatchers.IO) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@withContext "✗ Webhook URL must start with http:// or https://"
        }
        val reqBuilder = Request.Builder().url(url)
        if (method.equals("POST", ignoreCase = true)) {
            reqBuilder.post("{\"source\":\"TapCraft\"}".toRequestBody("application/json".toMediaType()))
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            "✓ Webhook ${resp.code} ${resp.message}"
        }
    }

    private fun resolveVariables(input: String): String {
        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
        val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        val battery = run {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) "${(level * 100 / scale)}%" else "N/A"
        }
        return input
            .replace("%DATE%", dateStr)
            .replace("%TIME%", timeStr)
            .replace("%BATTERY%", battery)
            .replace("%DEVICE%", Build.MODEL ?: "Android")
    }

    private companion object {
        val SCHEME_PREFIX = Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]*:")
        const val ALERT_CHANNEL_ID = "task_alerts"
        const val ALERT_NOTIFICATION_ID = 1001
    }

    fun release() {
        tts?.shutdown()
        tts = null
    }
}
