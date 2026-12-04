# IP Hunter

**IP Hunter** is an Android utility (Kotlin + Jetpack Compose + Material 3) that repeatedly cycles Airplane Mode using an `AccessibilityService`—with **no root, no ADB, and no Shizuku**—until your cellular connection receives a local IPv4 address matching your target pattern (default: `100.120.*.250`).

---

## Features

- **Local Carrier IPv4 Inspection**: Reads `ConnectivityManager` + `LinkProperties` directly for `TRANSPORT_CELLULAR` so carrier-internal CGNAT addresses (`100.x.x.x`) are detected accurately without calling any online IP lookup API.
- **Wildcard Pattern Matching**: Edit patterns in-app using `*` per octet (e.g., `100.120.*.250`, `100.120.99.*`).
- **Accessibility Toggle Engine**: Opens Quick Settings (`GLOBAL_ACTION_QUICK_SETTINGS`), matches common labels (`Airplane mode`, `Aeroplane mode`, `Flight mode`, `Airplane`, `Flight`) or your custom label override, expands/swipes if hidden, falls back to `Settings.ACTION_AIRPLANE_MODE_SETTINGS`, and verifies every state change via `Settings.Global.AIRPLANE_MODE_ON` (up to 3 retries).
- **Calibration & Wi-Fi Guard**: One-tap **Test Toggle** button to verify your device's Quick Settings tile before starting, plus a live warning + shortcut if Wi-Fi is still connected.
- **Foreground Service & Match Alarm**: Runs in a persistent foreground notification with a **Stop** action, holds a wake lock + `FLAG_KEEP_SCREEN_ON`, and plays a loud looping alarm + vibration until dismissed when a match is found.
- **Safety Guarantees**: Never leaves Airplane Mode ON after stopping or crashing, enforces a minimum 4-second total cycle cap, and halts automatically after 5 consecutive toggle failures.

---

## 1. Installing the APK

### Option A: Download from GitHub Releases (Recommended) or Actions
1. Push this repository to GitHub (or trigger the **Android CI** workflow under **Actions**).
2. Open the **Releases** page on your repository and tap **`ip-hunter-debug.apk`** under **Latest Debug Build** to download the APK directly on your phone (no unzipping required).
   *(Alternatively, under **Actions → Artifacts**, note that you must be signed into GitHub and scroll the Artifacts table horizontally to tap the download icon.)*
3. Tap `ip-hunter-debug.apk` on your phone and allow installing unknown apps if prompted.

### Option B: Build Locally
```bash
# If cloning from GitHub where debug.keystore is gitignored:
base64 -d debug.keystore.base64 > debug.keystore

./gradlew assembleDebug
```
The output APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

---

## 2. Enabling the Accessibility Service (Android 13+ Restricted Settings)

Because Accessibility services can inspect and tap system UI, Android 13 (API 33) and newer block enabling the toggle for sideloaded APKs until you allow restricted settings:

1. Open **IP Hunter** and tap **App Info** on the Setup screen (or long-press the **IP Hunter** app icon → **App info**).
2. Tap the **⋮ (three-dot menu)** in the top-right corner of the App Info page.
3. Tap **Allow restricted settings** and authenticate with your fingerprint/PIN.
   *(If you don't see the 3-dot menu yet, first try opening Accessibility Settings and tapping the greyed-out **IP Hunter Toggle Helper** once; Android will then show the restricted setting dialog and unlock the menu option in App Info.)*
4. Return to **IP Hunter**, tap **Open Accessibility Settings**, select **IP Hunter Toggle Helper**, and switch it **ON**.
5. Come back to **IP Hunter** — the status banner should immediately show **Accessibility Service Active**.

---

## 3. Running Calibration (`Test Toggle`)

Before starting a long hunt, verify that IP Hunter can locate and tap your phone's Airplane Mode switch:

1. On the Setup screen (or **Settings** / **Dashboard**), tap **Test Toggle**.
2. Watch your phone turn Airplane Mode **ON**, wait ~2 seconds, and turn it **OFF**.
3. Check the result card:
   - **Success**: Shows the exact tile label found (or whether Settings fallback was used).
   - **Failed / Tile not found**: Enter the exact label shown under the Airplane Mode tile in your phone's Quick Settings shade into **Custom Quick Settings Tile Label**, tap **Save Label**, and tap **Test Toggle** again.

---

## 4. Using IP Hunter

1. **Turn off Wi-Fi**: If Wi-Fi is connected, IP Hunter displays an amber warning card with a **Wi-Fi Settings** shortcut so you can ensure mobile data is active.
2. **Keep the screen ON & unlocked**: Android blocks Accessibility gestures when the screen is off or locked. Keep IP Hunter open in the foreground (the app automatically enables `FLAG_KEEP_SCREEN_ON` while hunting) and temporarily disable your screen lock or enable Smart Lock / Extended Unlock during the session.
3. **Configure your pattern & timings** (optional): Tap the gear icon or target pattern chip to edit:
   - **Target IPv4 Pattern** (default: `100.120.*.250`)
   - **Airplane Mode ON duration** (default: `1s`)
   - **IP wait timeout** (default: `25s`)
   - **Max attempts** (default: `1000`, `0` = unlimited)
   - **Pause between cycles** (default: `0s`; minimum 4s total cycle cap enforced)
4. **Start Hunt**: Tap **Start Hunt**. Watch live attempts appear in the log (`#37 100.120.14.8 - no match`).
5. **On Match**: Hunting stops immediately, a high-priority notification + loud alarm + vibration trigger, and the matched IP stays displayed on screen. Tap **Dismiss Alarm** to silence the alert.

---

## Running Unit Tests

```bash
./gradlew testDebugUnitTest
```
