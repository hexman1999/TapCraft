# TapCraft

An open-source NFC reader, writer and task-automation app for Android. TapCraft aims to cover the
everyday parts of NFC Tools (wakdev) without ads, tracking or a paid tier, and to stay buildable
from source by anyone.

Kotlin, Jetpack Compose (Material 3), Room, minSdk 24, targetSdk 37.

## What it does today

**Read**

- Reads NDEF messages and shows every record with its TNF, type, payload size and hex.
- Reports the tag itself: serial number, tag type, technologies, ATQA/SAK, memory used and
  capacity, writability.
- Keeps a scan history on the device, with copy, share, delete and "edit in Write".
- Optional auto-open of the first URL on a tag.

**Write** (19 record types, several per tag)

- Text (with language code), URL/URI, custom URI, web search, social profile, video link,
  file link, Android application record, email, contact (vCard 3.0), phone number, SMS,
  location, street address, emergency info, Wi-Fi network (WSC), Bluetooth pairing (OOB),
  crypto URI, and a raw MIME record with a hex or text payload.
- Estimates the message size and suggests a chip (NTAG203/213/215/216, DESFire).
- Write queues can be saved as profiles and exported or imported as JSON.

**Tools**

- Erase, format, permanently lock read-only, set and remove an NTAG password, and send raw
  transceive commands.
- Copy one tag to another, or copy to tag after tag ("copy to infinity").
- Theme, dynamic colour, scan feedback and auto-open settings.

**Tasks** (24 task types)

- Volume, media keys, text-to-speech, flashlight, vibration, settings panels, launch app,
  open URL, maps, dial, SMS and email drafts, clipboard, notification alert, timer, alarm,
  delay and HTTP webhook.
- Variables: `%DATE%`, `%TIME%`, `%BATTERY%`, `%DEVICE%`.
- Run a stack on the phone, or write it to a tag: tapping the tag then opens TapCraft, shows
  exactly what the stack would do, and runs nothing until you confirm.

## Build

Requirements: JDK 21 and an Android SDK with platform 37 and build-tools 37.

```bash
git clone https://github.com/hexman1999/TapCraft.git
cd TapCraft
# point Gradle at your SDK, or set ANDROID_HOME
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :app:assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

```bash
./gradlew :app:testDebugUnitTest    # unit tests, including the NDEF codec
./gradlew :app:lintDebug            # Android lint
```

A clean clone builds as-is: there is no `google-services.json`, no `.env`, no keystore and no
Play Services or Firebase dependency. The release variant is deliberately left unsigned, so
whoever distributes the build signs it (F-Droid signs the APK it produces).

## Project layout

```
app/src/main/java/com/hexman1999/tapcraft/
  data/codec/NdefCodec.kt          NDEF record building and parsing (vCard, WSC, Bluetooth OOB)
  data/codec/TaskPayloadValidator.kt  validation for task stacks that arrive from outside the app
  nfc/NfcHardwareEngine.kt         tag inspection, writing, locking, raw transceive
  nfc/TaskExecutor.kt              runs automation tasks
  ui/screens/                      Read, Write, Tasks and Tools screens
  viewmodel/TapCraftViewModel.kt   session state and the scan-to-task gate
```

## Permissions

`NFC`, `VIBRATE`, `INTERNET` (only used by the HTTP webhook task), `SET_ALARM` and
`POST_NOTIFICATIONS` (for the alert task). NFC hardware is declared optional, so the app
installs on phones without it.

## Status

Early. The reader, writer and task runner work; MIFARE Classic access, tag emulation and bulk
memory operations are not implemented yet. Test coverage is being built up around the codec and
the task payload rules.

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).
