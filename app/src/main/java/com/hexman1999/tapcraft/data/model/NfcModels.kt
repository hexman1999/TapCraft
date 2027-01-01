package com.hexman1999.tapcraft.data.model

import java.util.UUID

enum class NfcHardwareStatus {
    READY,
    DISABLED,
    UNAVAILABLE
}

enum class RecordCategory(val title: String) {
    ESSENTIALS("Essentials"),
    WEB_MEDIA("Web & Media"),
    CONTACT("Contact & Comms"),
    CONNECTIVITY("Connectivity"),
    ADVANCED("Advanced")
}

enum class RecordType(
    val title: String,
    val subtitle: String,
    val category: RecordCategory,
    val defaultPrimaryHint: String
) {
    TEXT("Text", "Plain text with language code", RecordCategory.ESSENTIALS, "Hello NFC world"),
    URL("URL / URI", "Website link with scheme prefix", RecordCategory.ESSENTIALS, "example.com"),
    CUSTOM_URL("Custom URI", "Deep link or custom scheme", RecordCategory.WEB_MEDIA, "myapp://open/screen"),
    SEARCH("Search", "Launch a web search query", RecordCategory.WEB_MEDIA, "material 3 expressive"),
    SOCIAL("Social Network", "Link to a social profile", RecordCategory.WEB_MEDIA, "username"),
    VIDEO("Video Link", "YouTube or Vimeo video URL", RecordCategory.WEB_MEDIA, "https://youtu.be/..."),
    FILE_PATH("File Link", "Cloud or local file URI", RecordCategory.WEB_MEDIA, "https://files.example.com/doc.pdf"),
    APPLICATION("Application", "Android App Record (AAR)", RecordCategory.ESSENTIALS, "com.android.settings"),
    MAIL("Email", "Pre-filled mailto message", RecordCategory.CONTACT, "hello@example.com"),
    CONTACT("Contact", "vCard 3.0 business card", RecordCategory.CONTACT, "Alex Rivera"),
    PHONE("Phone Number", "Tap to dial number", RecordCategory.CONTACT, "+15551234567"),
    SMS("SMS Message", "Pre-filled text message", RecordCategory.CONTACT, "+15551234567"),
    LOCATION("Location", "GPS latitude & longitude", RecordCategory.CONTACT, "37.4220,-122.0841"),
    ADDRESS("Street Address", "Open address in maps", RecordCategory.CONTACT, "1600 Amphitheatre Pkwy"),
    EMERGENCY("Emergency Info", "Quick medical or ICE note", RecordCategory.CONTACT, "ICE: +15559990000"),
    WIFI("Wi-Fi Network", "WPA2/WPA3/Open auto-connect", RecordCategory.CONNECTIVITY, "MyHomeWiFi"),
    BLUETOOTH("Bluetooth", "Pair device by MAC address", RecordCategory.CONNECTIVITY, "AA:BB:CC:DD:EE:FF"),
    CRYPTO("Crypto URI", "Bitcoin or Ethereum address", RecordCategory.ADVANCED, "bc1q..."),
    RAW_MIME("Data / MIME", "Custom MIME type & payload", RecordCategory.ADVANCED, "application/json")
}

data class WriteRecord(
    val id: String = UUID.randomUUID().toString(),
    val type: RecordType,
    val primaryValue: String = "",
    val secondaryValue: String = "",
    val extraValue: String = "",
    val languageCode: String = "en",
    val schemePrefix: String = "https://",
    val wifiAuth: String = "WPA2",
    val wifiHidden: Boolean = false,
    val socialPlatform: String = "GitHub",
    val orderIndex: Int = 0
) {
    fun displayTitle(): String = when (type) {
        RecordType.WIFI -> primaryValue.ifBlank { "Wi-Fi Network" }
        RecordType.CONTACT -> primaryValue.ifBlank { "Contact Card" }
        RecordType.SOCIAL -> "$socialPlatform · ${primaryValue.ifBlank { "profile" }}"
        RecordType.URL -> "${schemePrefix}${primaryValue.removePrefix(schemePrefix)}"
        RecordType.APPLICATION -> primaryValue.ifBlank { "Android App" }
        RecordType.RAW_MIME -> primaryValue.ifBlank { "Custom MIME" }
        else -> type.title
    }

    fun displaySummary(): String = when (type) {
        RecordType.TEXT -> "[$languageCode] ${primaryValue.take(80)}"
        RecordType.URL -> "URI record · ${schemePrefix}$primaryValue"
        RecordType.CUSTOM_URL -> primaryValue
        RecordType.SEARCH -> "Search: \"$primaryValue\""
        RecordType.SOCIAL -> socialProfileUrl(socialPlatform, primaryValue)
        RecordType.VIDEO -> primaryValue
        RecordType.FILE_PATH -> primaryValue
        RecordType.APPLICATION -> "Launches $primaryValue"
        RecordType.MAIL -> listOf(primaryValue, secondaryValue).filter { it.isNotBlank() }.joinToString(" · ")
        RecordType.CONTACT -> listOf(secondaryValue, extraValue).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "vCard 3.0" }
        RecordType.PHONE -> "tel:$primaryValue"
        RecordType.SMS -> "$primaryValue${if (secondaryValue.isNotBlank()) " · \"${secondaryValue.take(36)}\"" else ""}"
        RecordType.LOCATION -> "geo:$primaryValue${if (secondaryValue.isNotBlank()) " ($secondaryValue)" else ""}"
        RecordType.ADDRESS -> primaryValue
        RecordType.EMERGENCY -> primaryValue.take(80)
        RecordType.WIFI -> "$wifiAuth${if (wifiHidden) " · Hidden" else ""} · ${if (secondaryValue.isNotEmpty()) "Secured" else "Open"}"
        RecordType.BLUETOOTH -> "MAC $primaryValue${if (secondaryValue.isNotBlank()) " · $secondaryValue" else ""}"
        RecordType.CRYPTO -> "${schemePrefix.ifBlank { "bitcoin:" }}$primaryValue${if (secondaryValue.isNotBlank()) " ($secondaryValue)" else ""}"
        RecordType.RAW_MIME -> secondaryValue.take(70)
    }
}

fun socialProfileUrl(platform: String, handle: String): String {
    val clean = handle.trim().removePrefix("@")
    return when (platform) {
        "GitHub" -> "https://github.com/$clean"
        "X / Twitter" -> "https://x.com/$clean"
        "Instagram" -> "https://instagram.com/$clean"
        "LinkedIn" -> "https://linkedin.com/in/$clean"
        "YouTube" -> "https://youtube.com/@$clean"
        "TikTok" -> "https://tiktok.com/@$clean"
        else -> "https://$clean"
    }
}

enum class TaskCategory(val title: String) {
    SOUND_MEDIA("Sound & Media"),
    DISPLAY_DEVICE("Display & Device"),
    APPS_WEB("Apps & Web"),
    UTILITIES("Utilities & Logic")
}

enum class TaskType(
    val title: String,
    val subtitle: String,
    val category: TaskCategory,
    val param1Label: String,
    val param1Hint: String,
    val param2Label: String? = null,
    val param2Hint: String? = null
) {
    SET_MEDIA_VOLUME("Media Volume", "Adjust media audio level (0–100%)", TaskCategory.SOUND_MEDIA, "Volume % (0-100)", "60"),
    SET_RING_VOLUME("Ring Volume", "Adjust ringtone level (0–100%)", TaskCategory.SOUND_MEDIA, "Volume % (0-100)", "80"),
    SET_ALARM_VOLUME("Alarm Volume", "Adjust alarm audio level (0–100%)", TaskCategory.SOUND_MEDIA, "Volume % (0-100)", "90"),
    MEDIA_PLAY_PAUSE("Media Play / Pause", "Toggle current media playback", TaskCategory.SOUND_MEDIA, "Optional note", "Toggle"),
    MEDIA_NEXT("Next Track", "Skip to next audio track", TaskCategory.SOUND_MEDIA, "Optional note", "Next"),
    SPEAK_TEXT("Speak Text (TTS)", "Read message aloud with variables", TaskCategory.SOUND_MEDIA, "Message (%TIME%, %DATE%, %BATTERY%)", "Welcome home. It is %TIME%"),

    TOGGLE_FLASHLIGHT("Flashlight", "Turn rear torch ON, OFF, or TOGGLE", TaskCategory.DISPLAY_DEVICE, "Mode (ON / OFF / TOGGLE)", "TOGGLE"),
    VIBRATE("Vibrate Pattern", "Trigger haptic alert pulse (ms)", TaskCategory.DISPLAY_DEVICE, "Duration (ms)", "250"),
    OPEN_WIFI_SETTINGS("Wi-Fi Settings", "Open system Wi-Fi panel", TaskCategory.DISPLAY_DEVICE, "Panel label", "Internet & Wi-Fi"),
    OPEN_BLUETOOTH_SETTINGS("Bluetooth Settings", "Open system Bluetooth screen", TaskCategory.DISPLAY_DEVICE, "Label", "Bluetooth"),
    OPEN_DISPLAY_SETTINGS("Display Settings", "Open brightness & display screen", TaskCategory.DISPLAY_DEVICE, "Label", "Display"),
    OPEN_SOUND_SETTINGS("Sound & DND", "Open system Sound & DND settings", TaskCategory.DISPLAY_DEVICE, "Label", "Sound"),

    LAUNCH_APP("Launch App", "Open installed app by package", TaskCategory.APPS_WEB, "Package Name", "com.android.calculator2"),
    OPEN_URL("Open URL", "Open link in default browser", TaskCategory.APPS_WEB, "URL", "https://example.com"),
    OPEN_MAPS("Navigate Maps", "Open destination in maps app", TaskCategory.APPS_WEB, "Query or lat,lng", "Coffee near me"),
    DIAL_NUMBER("Dial Number", "Pre-fill dialer safely", TaskCategory.APPS_WEB, "Phone Number", "+15551234567"),
    COMPOSE_SMS("Compose SMS", "Open SMS composer with draft", TaskCategory.APPS_WEB, "Recipient Number", "+15551234567", "Message", "On my way!"),
    COMPOSE_EMAIL("Compose Email", "Open email composer with draft", TaskCategory.APPS_WEB, "Recipient Email", "team@example.com", "Subject", "Check-in"),

    COPY_CLIPBOARD("Copy to Clipboard", "Copy text or dynamic variable", TaskCategory.UTILITIES, "Text (%DATE%, %TIME%, %BATTERY%)", "Checked in %DATE% %TIME%"),
    SHOW_ALERT("Show Banner Alert", "Display notification message", TaskCategory.UTILITIES, "Message", "Desk mode activated!"),
    SET_TIMER("Start Timer", "Launch countdown timer (seconds)", TaskCategory.UTILITIES, "Seconds", "180", "Label", "Tea timer"),
    SET_ALARM("Set Alarm", "Create alarm at HH:MM", TaskCategory.UTILITIES, "Time (HH:MM)", "07:30", "Label", "Morning"),
    DELAY("Pause / Delay", "Wait milliseconds before next step", TaskCategory.UTILITIES, "Milliseconds", "800"),
    HTTP_WEBHOOK("HTTP Webhook", "Send GET or POST to your URL", TaskCategory.UTILITIES, "URL", "https://httpbin.org/get", "Method (GET/POST)", "GET")
}

data class AutomationTask(
    val id: String = UUID.randomUUID().toString(),
    val type: TaskType,
    val param1: String = "",
    val param2: String = "",
    val enabled: Boolean = true,
    val orderIndex: Int = 0
) {
    fun summary(): String = when (type) {
        TaskType.SET_MEDIA_VOLUME, TaskType.SET_RING_VOLUME, TaskType.SET_ALARM_VOLUME -> "Set to ${param1.ifBlank { "50" }}%"
        TaskType.TOGGLE_FLASHLIGHT -> "Mode: ${param1.ifBlank { "TOGGLE" }}"
        TaskType.VIBRATE -> "${param1.ifBlank { "250" }} ms pulse"
        TaskType.DELAY -> "Wait ${param1.ifBlank { "500" }} ms"
        TaskType.SET_TIMER -> "${param1.ifBlank { "60" }}s${if (param2.isNotBlank()) " · $param2" else ""}"
        TaskType.SET_ALARM -> "${param1.ifBlank { "07:30" }}${if (param2.isNotBlank()) " · $param2" else ""}"
        TaskType.HTTP_WEBHOOK -> "${param2.ifBlank { "GET" }} $param1"
        else -> param1.ifBlank { type.subtitle }
    }
}

data class ParsedNdefRecord(
    val index: Int,
    val tnfName: String,
    val typeLabel: String,
    val formatLabel: String,
    val title: String,
    val content: String,
    val payloadHex: String,
    val payloadSize: Int,
    val languageCode: String? = null,
    val actionableUri: String? = null,
    val isTaskPayload: Boolean = false
)

data class ScannedTagInfo(
    val id: Long = 0,
    val uidHex: String,
    val tagType: String,
    val technologies: List<String>,
    val atqaHex: String,
    val sakHex: String,
    val maxTransceive: Int,
    val dataFormat: String,
    val memoryUsedBytes: Int,
    val memoryMaxBytes: Int,
    val isWritable: Boolean,
    val canMakeReadOnly: Boolean,
    val isFormatted: Boolean,
    val records: List<ParsedNdefRecord>,
    val scannedAtMs: Long = System.currentTimeMillis()
) {
    val memoryFraction: Float
        get() = if (memoryMaxBytes > 0) (memoryUsedBytes.toFloat() / memoryMaxBytes).coerceIn(0f, 1f) else 0f
}

enum class NfcSessionMode {
    IDLE,
    READ,
    WRITE_RECORDS,
    WRITE_TARGET,
    BIND_TAG,
    MIFARE_PROBE,
    MIFARE_PROTECT,
    MIFARE_UNPROTECT,
    WRITE_TASKS,
    COPY_SOURCE,
    COPY_TARGET,
    COPY_INFINITE,
    ERASE,
    FORMAT,
    BULK_ERASE,
    BULK_FORMAT,
    LOCK_READ_ONLY,
    SET_PASSWORD,
    REMOVE_PASSWORD,
    MEMORY_DUMP,
    MIFARE_READ,
    MIFARE_REPAIR,
    NTAG_INFO,
    RAW_COMMAND
}

data class UserPreferences(
    val themeMode: String = "SYSTEM",
    val dynamicColor: Boolean = false,
    val vibrateOnScan: Boolean = true,
    val soundOnScan: Boolean = true,
    val autoOpenUrl: Boolean = false,
    val taskDelayMs: Int = 0,
    val taskStopOnError: Boolean = false
)

data class RawCommandLog(
    val id: String = UUID.randomUUID().toString(),
    val tech: String,
    val commandHex: String,
    val responseHex: String,
    val responseAscii: String,
    val success: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)
