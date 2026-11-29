# AeroNest

A native Android clean-air assistant for households navigating smog. AeroNest combines air-quality forecasts, personalized advice, room-photo analysis, and activity-based exposure estimates.

Built with Kotlin, Jetpack Compose, Material 3, Hilt, Room, and DataStore. Requires Android 8.0 (API 26) or newer; compile/target SDK is 35.

> Hackathon prototype, not a medical device. Exposure budgets, room-scan reductions, and recommendations are estimates, not measured personal exposure or medical advice.

## Quick start: build and run

You can build and explore AeroNest **without a Gemini API key**. AI responses use local heuristics when the key is blank. Internet access is needed for the first dependency download and live air-quality forecasts.

### 1. Install prerequisites

- [Android Studio](https://developer.android.com/studio), with Android SDK Platform 35, Android SDK Build-Tools 35.0.0, and Android SDK Platform-Tools installed through **SDK Manager**.
- **JDK 17** is recommended. JDK 21 also works with the pinned Gradle 8.9 wrapper; do not use newer unsupported JDKs such as JDK 26.
- An Android 8.0+ phone with USB debugging enabled, or an Android Studio emulator. A Google Play-enabled emulator image is recommended for Google Play services/location.
- Git. No separately installed Gradle is required.

### 2. Clone the repository

```sh
git clone https://github.com/rahulkumarmohanty/airquality.git
cd airquality
```

Open this directory in Android Studio (the directory containing `settings.gradle.kts`).

### 3. Configure the SDK and optional AI

Copy the template, unless Android Studio has already created `local.properties`:

```sh
# macOS / Linux
cp local.properties.example local.properties
```

```powershell
# Windows PowerShell
Copy-Item local.properties.example local.properties
```

Edit `local.properties` and set `sdk.dir` to your SDK installation. Typical values:

```properties
# macOS
sdk.dir=/Users/YOUR_USER/Library/Android/sdk
GEMINI_API_KEY=
GEMINI_MODEL=gemini-2.5-flash
```

Linux commonly uses `/home/YOUR_USER/Android/Sdk`. On Windows, use forward slashes, for example `C:/Users/YOUR_USER/AppData/Local/Android/Sdk`. Find your actual SDK location in Android Studio's SDK Manager.

For live Gemini responses, create your own key in [Google AI Studio](https://aistudio.google.com/apikey) and set `GEMINI_API_KEY`. Model access, quotas, and billing depend on your account; `GEMINI_MODEL` is configurable. Sync/rebuild/reinstall after changing these values because they are compiled into the app.

**Do not commit `local.properties` or share a key-bearing APK.** This prototype embeds the key in `BuildConfig`, so it can be extracted from an APK. Use a backend/authenticated proxy before a public production deployment.

### 4. Run

In Android Studio, select JDK 17 (or 21) under **Settings > Build, Execution, Deployment > Build Tools > Gradle > Gradle JDK**, sync the project, select the `app` run configuration and a device, then press **Run**.

Alternatively, set `JAVA_HOME` to a supported JDK and use the terminal:

```sh
# macOS / Linux
./gradlew :app:assembleDebug :app:testDebugUnitTest
./gradlew :app:installDebug
```

```powershell
# Windows PowerShell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:installDebug
```

The install command requires a connected, authorized phone or a running emulator. Check with `adb devices` (Platform-Tools must be on PATH).

## Install on a phone without Android Studio

Someone must first build an APK from this source; **APKs are not committed to this repository**.

- Debug build: `app/build/outputs/apk/debug/app-debug.apk`
- Release build: run `./gradlew :app:assembleRelease` (Windows: `.\gradlew.bat :app:assembleRelease`); output is `app/build/outputs/apk/release/app-release.apk`.

Copy the APK to your Android phone, allow **Install unknown apps** for the browser/file manager you use, and tap it. You can also install the debug APK with:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The release variant currently uses the developer's local **debug signing key**, not production signing. Configure your own release keystore before Play Store distribution. Different developers' debug keys differ; if an update fails with a signature mismatch, uninstall the old app first (this deletes its local data), then install the new APK.

## First-use walkthrough

1. **Onboarding:** allow or decline the permission prompts. Add a household member with age group, sensitivity (for example Asthma/Respiratory), and commute mode, then tap **Start breathing easier**. You can also **Skip for now**.
2. **Home:** view AQI, the hourly SmogCast, ventilation guidance, and the daily brief. Type an air-quality question or use the microphone. The sun/moon icon switches dark/light themes; the profile icon opens household members.
3. **Room Scan:** allow camera access, capture a room photo, and review suggested pins and ranked pollution-reduction actions. With a configured key, the photo is sent to Gemini for analysis; without one, suggestions are heuristic rather than live vision analysis.
4. **Budget:** inspect BreathBudget and use **Simulate Activity** to try walking/running without activity permissions or a real journey. The default daily cap is 180 micrograms, reduced to 120 for Child/Senior/Asthma personas.
5. **Micro-Plume:** report a plume to apply a 1.35x multiplier for two hours. This is a locally modeled effect, not a new sensor measurement.
6. **Calendar Shield** (Budget tab): use **Add Sample 7:30 AM Run** for an in-memory demo, or grant calendar read/write permissions to inspect and reschedule real events. Events consuming more than 25% of the budget are flagged. Real reschedules modify your calendar.
7. **Impact:** log swaps and explore community quests. Neighborhood totals include a simulated baseline, not verified community telemetry.

## Permissions, data, and offline behavior

Permissions are optional, but declining them disables the corresponding feature:

| Permission | Purpose |
| --- | --- |
| Approximate/precise location | Local forecasts; without location the app uses saved location or the New Delhi default |
| Camera | Capture room-scan photos |
| Microphone | Voice questions through Android's speech recognizer |
| Notifications | Background smog/window alerts |
| Activity recognition | Automatic activity transitions; simulation remains available |
| Calendar read/write | Inspect real events / reschedule them |

- **Air data:** Open-Meteo, no key required. The fallback chain is network, Room cache, then a synthetic demo forecast. This is modeled forecast data, not a street-level sensor network.
- **AI:** a missing key, failed call, or offline device falls back to local heuristics; not every displayed answer is a live Gemini result.
- Household settings, room audits/photos, and other app data are stored locally using Room, DataStore, and app storage. Gemini prompts can include location, household context, questions, room photos, or calendar context for the requested feature. Review what you submit and use test data for demos.
- Speech recognition may depend on the device's installed recognition service and connectivity.
- Background checks run approximately every three hours using the last known location; Android may defer them. There is no background-location permission or geofence-based commute detection.
- An Android home-screen widget is available; taps open `aeronest://home`.

## Troubleshooting

| Problem | What to check |
| --- | --- |
| SDK location not found | Set a valid `sdk.dir` in the ignored `local.properties`; install Platform 35 and accept SDK licenses through SDK Manager |
| Gradle/JDK error | Select JDK 17 or 21 in Android Studio and set terminal `JAVA_HOME` consistently; inspect `./gradlew --version` |
| Dependency download fails | Check internet/proxy access to Google Maven, Maven Central, and the Gradle distribution service |
| No device to install on | Start an emulator or enable USB debugging and authorize your phone; check `adb devices` |
| AI stays in fallback mode | Set your own valid key/model, check quota/connectivity, rebuild and reinstall; the app deliberately falls back on errors |
| Location shows New Delhi | Grant location permission, enable location services, or simulate location on the emulator |
| Camera/voice/calendar unavailable | Grant the relevant permission and check device/emulator hardware or service support |
| APK will not update | Check Android 8.0+ and signing-key compatibility; uninstall the old app only if you accept losing its local data |

## Architecture and tests

```text
Compose UI -> Hilt ViewModel -> UseCase -> Repository
                                      -> Open-Meteo / Gemini
                                      -> Room / DataStore
```

Native integrations include Fused Location, Geocoder, CameraX, WorkManager, Glance, text-to-speech, speech recognition, and Android's share sheet.

Run JVM unit tests with `./gradlew :app:testDebugUnitTest` (or `.\gradlew.bat :app:testDebugUnitTest`). Existing tests exercise dose calculations, ventilation-window selection, and exposure savings. They do not replace phone/emulator testing of permissions, camera, calendar, or network services.

## Demo video

[Download the phone-compatible AeroNest demo](https://github.com/rahulkumarmohanty/airquality/raw/refs/heads/main/aeronest_demo_phone.mp4) (MP4, H.264 Baseline, 30 fps; approximately 2 minutes and 10.6 MB).

## Demo video tooling (optional)

`edit_demo.py` is independent of the Android build. It needs Python 3.10+, `ffmpeg` with the `drawtext` filter and `libx264`, `ffprobe`, and a bold sans-serif font.

Place `WhatsApp Video 2026-11-27 at 4.22.19 PM.mp4` beside the script, then run:

```sh
python3 edit_demo.py
```

It creates `aeronest_demo_final.mp4` and removes its temporary clips after success. The raw source recording is not included in this repository to avoid publishing private recording content. Other generated MP4s remain ignored; the edited phone-compatible demo above is explicitly included. On macOS, Homebrew's `ffmpeg-full` provides `drawtext`; the script checks known Homebrew locations if the FFmpeg on PATH lacks it.
