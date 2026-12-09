# NoReels

Minimal native Android app (Kotlin, XML views, no Compose) that stops YouTube Shorts using a least-privilege `AccessibilityService` restricted exclusively to `com.google.android.youtube`.

## Behavior

- `MODE_BLOCK = true` (default, configured in `NoReelsAccessibilityService.kt`): presses Back (`GLOBAL_ACTION_BACK`) whenever the YouTube Shorts player is detected.
- `MODE_BLOCK = false` (skip mode): performs a single swipe-up gesture in the middle of the screen.
- Includes an in-memory loop guard (1s debounce; if 3+ actions fire within 5 seconds, pauses actions for 5 seconds).

## Building

### Debug APK

```bash
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

### Release APK (signed with an external keystore)

Generate a release keystore **outside** the project directory (never store keystores or passwords inside the repository):

```bash
keytool -genkeypair -v \
  -keystore /tmp/noreels-release.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

Build the R8-minified, resource-shrunk, signed release APK using environment variables:

```bash
KEYSTORE_PATH=/tmp/noreels-release.jks \
STORE_PASSWORD="<your-store-password>" \
KEY_PASSWORD="<your-key-password>" \
./gradlew assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`

## Installing via ADB

### Standard Android

1. Enable **Developer options** and **USB debugging** on your phone.
2. Connect via USB and install:
   ```bash
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

### Xiaomi / Redmi Note 13 (HyperOS / MIUI)

1. Open **Settings** -> **About phone** and tap **OS version** (or **MIUI version**) **7 times** until Developer options are enabled.
2. Open **Settings** -> **Additional settings** -> **Developer options**.
3. Enable **USB debugging**.
4. Enable **Install via USB** (required by HyperOS/MIUI to allow `adb install`).
5. Run:
   ```bash
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```
6. When enabling Accessibility on HyperOS / Android 13+:
   - Tap the greyed **NoReels** toggle once in **Accessibility** settings.
   - Open **App info** for NoReels -> top-right menu (`⋮`) -> **Allow restricted settings**.
   - Return to **Accessibility** settings and turn on **NoReels**.
   - Optionally open **App info**: set **Autostart: ON**, **Battery saver: No restrictions**, and lock **NoReels** in Recent apps.

## Finding Updated YouTube View IDs

If a YouTube update changes the Shorts player layout IDs, update `SHORTS_VIEW_IDS` in `app/src/main/java/com/example/NoReelsAccessibilityService.kt`.

### Option 1: `uiautomator dump` via ADB

Open a YouTube Short on your device, then run:

```bash
adb shell uiautomator dump /sdcard/window_dump.xml
adb pull /sdcard/window_dump.xml
```

Search `window_dump.xml` for `resource-id="com.google.android.youtube:id/...` on the Shorts player container (such as `reel_player_page_container`, `reel_recycler`, or `shorts_container`).

### Option 2: Android Studio Layout Inspector

1. Attach a debuggable device via USB.
2. Open **Tools -> Layout Inspector** in Android Studio while YouTube Shorts is open on screen (or use Accessibility Inspector / UI Automator Viewer).

## Security Checklist

- [x] **Permissions:** Only `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` in `AndroidManifest.xml` (plus `BIND_ACCESSIBILITY_SERVICE` on the `<service>`). No `INTERNET`, storage, overlay, notification, phone, camera, mic, location, or `QUERY_ALL_PACKAGES`.
- [x] **No Network:** Zero HTTP/socket/WebView/Firebase/analytics code. `network_security_config.xml` sets `cleartextTrafficPermitted="false"`, `android:usesCleartextTraffic="false"`.
- [x] **No Data Storage / Leaks:** No `SharedPreferences`, `DataStore`, `Room`, `SQLite`, files, cache writes, or clipboard access. Zero `Log.*` / `println` calls anywhere. `android:allowBackup="false"`, `android:fullBackupContent="false"`, and `data_extraction_rules.xml` excludes all cloud-backup and device-transfer domains.
- [x] **Component Hardening:** Only two components (`MainActivity` `exported="true"`, `NoReelsAccessibilityService` `exported="false"`). Explicit `android:exported` on all components, no receivers/providers/other services/deep links.
- [x] **Accessibility Least Privilege:** Restricted to `com.google.android.youtube`, `typeWindowStateChanged|typeWindowContentChanged` only, `notificationTimeout="300"`, no key-event filtering/touch exploration/screenshots, skips `isPassword` nodes, never reads/stores/logs screen text or descriptions, recycles nodes on `< API 34`, in-memory loop guard included.
- [x] **Supply Chain & Build Hygiene:** Only official Google/Maven Central repositories and minimal AndroidX libraries (`core-ktx`, `appcompat`, `material`). R8 `isMinifyEnabled = true` and `isShrinkResources = true` enabled for release. Keystore generated outside the repository and excluded via `.gitignore`.
