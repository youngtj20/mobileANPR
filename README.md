# PlateScan ANPR

**On-device licence-plate recognition for Android phones, backed by a Next.js system of record.**  
Take a photo (or import one), let PlateScan find and read the plate entirely on the phone, then **Search** it against the PlateScan backend to retrieve vehicle documents while logging the lookup for administrators.

- **Package:** `com.platescan.anpr`
- **App name:** PlateScan ANPR
- **Version:** 1.0.0 (`versionCode` 1)
- **Min Android:** 8.0 (API 26) · **Target / compile:** Android 15 (API 35)
- **Built with:** Kotlin 2.0.21 · Jetpack Compose (Material 3) · CameraX 1.4.1 · ONNX Runtime Android 1.23.2 · YOLOv9 plate detector (`open-image-models`) · fast-plate-ocr CCT OCR · Room 2.6.1 · Coil 2.7.0
- **Backend & dashboard (`web/`):** Next.js 16 (App Router, TypeScript) + MySQL · admin login, search logs, vehicles/documents, roles & permissions, CSV exports — see [`web/README.md`](web/README.md)
- **APK:** [`dist/PlateScanANPR-debug.apk`](dist/PlateScanANPR-debug.apk) (debug-signed, installable directly)

The UI follows the supplied reference image (`anpr-lpr-mobile-app-product-image-1.png`): a dark landscape camera HUD with an amber plate bounding box, a right-hand rail of recent reads, a large plate readout and a bottom status/control dock — extended with a full portrait layout, result confirmation sheet, scan log and settings.

---

## 1. What the app does

### Camera HUD (Camera tab)
- Full-bleed rear-camera preview (CameraX) with a dark control-room theme.
- **Live plate detection:** frames are analysed on-device (YOLOv9 ONNX detector → fast-plate-ocr CCT OCR → country parser) and a detected plate is highlighted directly over the preview with a label chip (country badge, plate text, confidence). Tap the **LIVE SCAN** pill to pause/resume.
- **Shutter:** high-resolution still capture with a brief flash/haptic (if enabled), then automatic recognition with an on-screen “Reading plate on-device…” state.
- **Gallery import:** pick a photo through the system photo picker (no storage permission needed) and run the same recognition pipeline on it.
- **Landscape recent-reads rail:** shows the latest saved scans (vehicle crop, country badge, time, plate, verified tick). Tap a card to open its detail view.
- **Top HUD:** brand lockup, region selector (Auto, Nigeria, Denmark, UK, US, Kenya, Ghana, South Africa, Europe generic) and live status pill.
- **Bottom dock:** today’s count, total log count, ticking clock, on-device indicator, gallery button, live-scan toggle, large shutter and flash toggle.
- **Permission, error and empty states** are handled: first-run camera permission prompt, denied state with “Open system settings” and gallery fallback, and a retry card if the camera cannot start.

### Recognition result panel
After a photo is analysed, an adaptive confirmation panel opens:
- **Portrait:** modal bottom sheet. **Landscape:** centred dialog card.
- Shows the photo with the plate location box (amber), country badge/name, confidence chip, and status banner (verified match, relaxed pattern, low confidence, or “no plate found”).
- **Editable plate field** (auto-uppercased, plate-safe characters) with live validation and country-format hints.
- **Other reads** chips: alternative hypotheses from other localisations/variants — tap to apply.
- **Plate format / country** chips: re-format or reclassify the read.
- **Search** (device-based lookup through the PlateScan backend — no login required; shows the vehicle's documents and saves the scan locally) or **Discard / Retake** (removes temporary files).
- If nothing was recognised, the panel still opens for **manual entry**, showing what text (if any) the OCR engine saw.

### Scan log (History tab)
- Summary tiles: total scans, today, unique plates, average confidence.
- Search by plate text, country name, country code or badge.
- Filters: All, Today, 7 days, Verified (manually edited + pattern-matched).
- Date-grouped cards (Today / Yesterday / weekday+date) with vehicle thumbnail, plate, country badge, source icon, time and confidence.
- **Detail overlay** (two-pane in landscape, stacked in portrait): large photo, plate readout, metadata, plate crop used for recognition, inline **Edit plate / country**, **Share** (photo + text through the system share sheet) and **Delete** with confirmation.
- **Export CSV** (UTF-8 with BOM, spreadsheet-friendly) through the share sheet.
- **Clear scan log** with confirmation.

### Settings tab
- Default plate region with a short format hint for each country.
- Live plate detection on/off.
- Live scan speed: Fast / Balanced / Eco.
- Capture flash and haptic feedback toggles.
- Data & privacy summary, Export CSV, Clear log.
- About: versions, engine stack, offline statement and an accuracy caveat.

### Adaptive layout
- **Portrait:** bottom navigation bar (Camera, History, Settings) and bottom-sheet results.
- **Landscape:** left navigation rail and the reference-style HUD with the recent-reads rail on the right.
- Edge-to-edge rendering with dark system bars; the camera tab keeps the screen awake.

---

## 2. How recognition works

Recognition runs entirely on-device (ONNX Runtime only); the app's network use is limited to the
plate-search backend (see §5).

```
Photo (CameraX JPEG or imported image)
        │
        ▼
ImageUtils.loadBitmap ── EXIF rotation, max 2560 px, ARGB_8888
        │
        ▼
OnnxPlateDetector (YOLOv9-t 416 end2end, open-image-models, ONNX Runtime)
  ├─ letterbox 416×416, RGB float32 0..1 (NCHW)
  └─ end2end NMS output [N, 7] → top plate rectangles
        │
        ▼
AnprEngine
  ├─ For each candidate: colour crop (+ Android contrast-enhanced variant for top)
  ├─ FastPlateOcr (fast-plate-ocr cct-xs-v2-global-model, ONNX Runtime)
  │     → 128×64 RGB uint8 crop → 10-slot CTC decode + confidence
  ├─ Evaluates lines, adjacent line unions and joined blocks
  └─ PlateParser.parse(...) per hypothesis → best selection score wins
        │
        ▼
PlateMatch { plate, country, confidence, tier, patternMatched, … }
        │
        ▼
PendingScan → result panel → Search (POST /api/vehicle/search) → documents shown + saved to Room + private files
```

**Live mode** uses a lighter pass: Y-plane → rotated greyscale bitmap (≈1100 px wide), YOLOv9 detection limited to 2 candidates, fast-plate-ocr crop OCR only (no whole-frame pass), generic/pattern-less guesses and reads under 50 % confidence are dropped, and frames are throttled by the scan-speed setting. A single OCR worker + `KEEP_ONLY_LATEST` keeps the preview responsive.

**PlateParser** is pure Kotlin (JVM-testable) and handles:
- Text cleanup: upper-casing, Cyrillic look-alike mapping, OCR noise separators.
- Country-band prefixes read as tokens (e.g. `DK CU 22 069` → `CU 22 069`), plus one/two-character stray-crop-glyph trimming with a confidence penalty.
- Per-country templates with OCR confusion correction (letter ↔ digit), limited edits per template (longer templates tolerate up to 2 edits), relaxed fallback patterns, and a generic free-form fallback.
- Auto mode scores every eligible country; manual edits and non-Auto selections restrict to the selected country.
- Confidence blends match tier, number of corrections, noise and OCR quality.

### Built-in plate formats

| Region | Code | Accepted examples → canonical |
|---|---|---|
| Auto detect | AUTO | Tries every pattern below and picks the best-scoring read |
| Nigeria | NG | `ABC123DE` → `ABC 123 DE` |
| Denmark | DK | `CU22069` → `CU 22 069`; `CU 22 O69` → `CU 22 069` |
| United Kingdom | UK | `AB12 CDE` (current), `A123 BCD` (prefix), `ABC 123D` (suffix) |
| United States | US | `ABC 1234`, `ABC 123`, `ABC 12`, `AB 12345` |
| Kenya | KE | `KDA 123X` → `KDA 123X` |
| Ghana | GH | `GT 1234-24` |
| South Africa | ZA | `ABC 123 GP` (provincial), `CA 123456` (national) |
| Europe (generic) | EU | Relaxed letters–digits–letters layout |

Unclassified/free-form reads keep the badge `INTL` and are flagged for checking. Manual entry always works for plates that do not fit a built-in rule.

---

## 3. Install & run

### Install the prebuilt APK
1. Copy `dist/PlateScanANPR-debug.apk` to the phone (or use `adb`).
2. On the phone, allow installing from unknown sources for the file manager / browser if prompted.
3. Install and open **PlateScan ANPR**.

With adb:
```powershell
adb install -r dist\PlateScanANPR-debug.apk
adb shell am start -n com.platescan.anpr/.MainActivity
```

The APK is a universal debug build containing native libraries for **arm64-v8a, armeabi-v7a and x86_64**, and bundles the ONNX plate models (`assets/models/`: YOLOv9-t 416 detector ≈ 7.4 MB, fast-plate-ocr CCT-XS ≈ 3.2 MB), so it works without Google Play Services and without any network connection. OpenCV and ML Kit are **not** included: the debug APK is ~82 MB (was ~254 MB) and the minified release build is ~65 MB universal (an arm64-v8a-only split would be ~33 MB) — the remainder is ONNX Runtime native libraries across three ABIs plus the two models.

### Using the app
1. First launch: allow camera access (or choose **Import a photo from gallery**, which works without camera permission).
2. Point the rear camera at a vehicle plate. In live mode a box appears when a plate is read; tap the round **shutter** to take a full-quality photo.
3. Or tap the gallery button to analyse an existing photo.
4. In the result panel, check the plate (edit if needed), pick another “other read” or country if appropriate, then tap **Search**. No login is needed — the app sends its device name, device ID and (when permission is granted) its GPS location with each lookup. The app uses **`https://enforcement.mva.ng`** (configured at build time; not shown in Settings).
5. Open **History** to search, filter, inspect, edit, share, delete or export (CSV) saved scans.
6. Open **Settings** to set your default region, live detection, scan speed, flash and haptics.

**Tips for best results:** fill the frame with the plate, keep the phone roughly parallel to it, avoid glare and heavy shadow, hold steady for the shutter, and set the correct default region if you always scan one country.

---

## 4. Build from source

Requirements: JDK 17, Android SDK (platform 35, build-tools 35.0.0), internet access for the first Gradle sync only.

`local.properties` must point at your Android SDK:
```properties
sdk.dir=C\:\\devtools\\android-sdk
```

Windows PowerShell:
```powershell
$env:JAVA_HOME = 'C:\devtools\jdk17'
$env:ANDROID_HOME = 'C:\devtools\android-sdk'

.\gradlew.bat :app:assembleDebug --console=plain      # app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat :app:testDebugUnitTest --console=plain # parser unit tests
```
macOS/Linux: `./gradlew :app:assembleDebug` with `JAVA_HOME` set.

Release build (minified with R8, resources shrunk; **unsigned** — sign with your own keystore before distributing):
```powershell
.\gradlew.bat :app:assembleRelease --console=plain   # app\build\outputs\apk\release\app-release-unsigned.apk
```

---

## 5. Privacy, permissions & the search backend

- **Permissions: `CAMERA`, `INTERNET`, and location (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`).** Camera and location are requested together the first time the camera opens; the app still works if location is denied (searches simply omit the coordinates). Gallery import uses the system photo picker, so no storage/media permission is needed. `ACCESS_NETWORK_STATE` is still stripped from the merged manifest.
- **Recognition stays 100% on-device.** YOLOv9 plate detection and fast-plate-ocr CCT OCR run through ONNX Runtime, and parsing runs locally. Both ONNX models and the ONNX Runtime native libraries are packaged in the APK; nothing is downloaded on first use. OpenCV and ML Kit are no longer used.
- **Vehicle lookups go through the PlateScan backend (`web/`).** Tapping **Search** calls `POST /api/vehicle/search` with the device name, device ID and — when location permission is granted — the device's GPS coordinates and accuracy — **no login is required**. The heartbeat (`POST /api/device/poll`, on startup and every 60 seconds) also carries the location, so administrators can see where each device is being used on the map in the dashboard's device detail page. The backend holds the external vehicle-service Bearer token in `.env.local` and records the device id and name in the search log. Admins can suspend a device and send it admin / customer / predefined push messages; the app shows unread messages as dialogs (a suspended device gets a banner and its searches are rejected locally and by the backend). The external token is never present in the mobile app.
- **Server:** the app talks to **`https://enforcement.mva.ng`**, set at build time via `gradle.properties` (`platescan.apiBaseUrl`). The address is hidden from users (not shown or editable in Settings). Debug builds allow cleartext HTTP for local development; release builds keep `usesCleartextTraffic="false"` and expect HTTPS.
- **Private local storage:** saved photos/crops live in the app’s internal `files/captures/` directory; the Room database is app-private; `android:allowBackup="false"`, `android:fullBackupContent="false"`, and backup/transfer are excluded in `res/xml/data_extraction_rules.xml`.
- **No analytics, ads or telemetry.** Local data leaves the app only through explicit actions: **Search** / heartbeat (plate + device metadata + location to your backend), **Share**, **Export CSV**, or uninstalling.
- See [`web/README.md`](web/README.md) for the backend schema, API, auth and deployment details.

---

## 6. Project structure

```
app/src/main/java/com/platescan/anpr/
├─ AnprApplication.kt          Application: Room DB, repository, settings, engine
├─ MainActivity.kt             Edge-to-edge Compose host, navigation bar/rail, detail overlay, share sheet wiring
├─ MainViewModel.kt            StateFlows, capture/import pipeline, pending result, history actions, live debounce
├─ anpr/
│  ├─ AnprEngine.kt            Photo pipeline + lightweight live pipeline, crop/thumbnail writers
│  ├─ CameraSession.kt         CameraX Preview + ImageCapture + ImageAnalysis (LiveAnalyzer)
│  ├─ OnnxPlateDetector.kt     YOLOv9 ONNX plate detector + box post-processing
│  ├─ FastPlateOcr.kt          fast-plate-ocr CCT ONNX recogniser + CTC decoder
│  ├─ OcrTypes.kt              OCR line/result types + box helpers
│  ├─ ImageUtils.kt            EXIF decode/scale, YUV→grey rotation, JPEG/crop helpers
│  └─ MobileApi.kt             Backend client: device poll/ack + vehicle search (HttpURLConnection)
├─ data/
│  ├─ ScanRecord.kt / ScanDao.kt / AppDatabase.kt   Room schema, DAO, database
│  ├─ ScanRepository.kt        Save pending scans, update/delete/clear, CSV export, pending cleanup
│  ├─ AppSettings.kt           SharedPreferences-backed settings (server URL fixed at build time)
│  ├─ DeviceLocationProvider.kt GPS/network location with cached fallback (no Play Services)
│  └─ DeviceStore.kt           Stable device id + device name/model/OS (no user login)
├─ domain/
│  └─ PlateParser.kt           Country templates, OCR confusion fixing, scoring, confidence
└─ ui/
   ├─ ShareUtils.kt            FileProvider share helpers (scan photo, CSV)
   ├─ theme/Theme.kt           Dark palette, typography, shapes
   ├─ components/              Shared UI: Common.kt, ResultPanel.kt, SearchResultDialog.kt, DeviceMessageDialog.kt
   ├─ camera/CameraScreen.kt   HUD, live overlay, recent rail, controls, permission/error/progress states
   ├─ history/                 HistoryScreen.kt, ScanDetail.kt, ScanFormat.kt
   └─ settings/SettingsScreen.kt

app/src/test/java/com/platescan/anpr/domain/PlateParserTest.kt       19 JVM unit tests
app/src/test/java/com/platescan/anpr/anpr/PlateOnnxDecodersTest.kt   6 JVM unit tests (CTC + YOLO box decoding)
web/                          Next.js 16 backend + admin dashboard (see web/README.md)
```

---

## 7. Testing & verification status

**Verified in the build environment (Windows, JDK 17, Android SDK 35):**
- `:app:assembleDebug` succeeds; universal debug APK produced and copied to `dist/PlateScanANPR-debug.apk` (~82 MB, debug-signed).
- `:app:assembleRelease` succeeds with R8 minification and resource shrinking (`app/build/outputs/apk/release/app-release-unsigned.apk`, ~65 MB universal, ~33 MB for an arm64-v8a-only split; unsigned). The R8 mapping file is written to `app/build/outputs/mapping/release/`.
- `:app:lintDebug` passes with **0 errors** (only dependency-version notices and one benign warning that the `mipmap-anydpi-v26` folder qualifier is redundant at minSdk 26 — kept because AAPT2 would not resolve the adaptive icons from an unqualified `mipmap-anydpi` folder).
- `:app:testDebugUnitTest` succeeds: **25/25 tests pass** — 19 in `PlateParserTest` (country formats, confusion correction, noise handling, non-plate rejection, manual reformat) and 6 in `PlateOnnxDecodersTest` (CTC plate decoding, YOLOv9 letterbox/box mapping, overlap suppression, aspect filtering).
- Merged manifest inspected: `CAMERA`, `INTERNET`, `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION` (plus AndroidX internal receiver permission); `ACCESS_NETWORK_STATE` is stripped. Debug builds set `usesCleartextTraffic="true"` for local testing while release keeps it `false`.
- APK inspected: only ONNX Runtime native libraries (`arm64-v8a`, `armeabi-v7a`, `x86_64`) and the two ONNX models under `assets/models/`; **no OpenCV or ML Kit entries remain**.

**Not verified here — needs a real phone:**
- No physical Android device or emulator was available in the build environment, so the app has **not been runtime-tested on a device**. Camera preview behaviour, live-overlay alignment, real-world recognition accuracy and device-specific performance should be checked on target phones.
- The parser tests exercise formatting/confusion logic on synthetic strings, not real camera images; end-to-end accuracy depends on the YOLOv9 detector and fast-plate-ocr model quality on actual photos.

---

## 8. Known limitations

- **Trained ONNX models, on-device.** Detection uses YOLOv9 (open-image-models) and OCR uses fast-plate-ocr CCT; both models are packaged in the APK and run through ONNX Runtime. Extreme angles, motion blur, dirt, decorative fonts, stacked plates or tiny distant plates can still be missed; manual entry is the fallback.
- **Global OCR model, not Nigeria-finetuned.** The CCT model is trained on multi-country plates; confusable characters are corrected by the parser, but low resolution can still cause errors. Always check low-confidence or unconfirmed reads.
- **Country formats are a curated subset** (see table). US state variants, personalised plates and other countries not listed are not modelled; use manual entry or the generic Europe format.
- **Live overlay** depends on device speed; it shows only pattern-matched reads (never generic guesses) and holds the last result briefly to avoid flicker. Expect lower hit rates on distant or fast-moving vehicles.
- **Single-orientation capture** uses the rear camera in portrait/landscape as the system provides it; there is no digital zoom control, tap-to-focus or torch-during-preview (flash applies to still capture only).
- **Export** uses the CSV share sheet (no direct save-to-Downloads file picker).
- **APK size:** ~82 MB debug / ~65 MB release universal because ONNX Runtime native libraries for all three ABIs plus the two ONNX models are bundled (~33 MB for an arm64-v8a-only split). Use ABI splits or an app bundle for distribution, and build a signed release for production.
- If an ONNX model fails to load, detection/OCR is skipped and the result panel still opens for manual plate entry.

---

## 9. Design notes

- Palette: deep ink surfaces (`#070C12`–`#172534`), amber detection accent (`#FFC83D`), cyan secondary (`#4FC3F7`), green success, red danger; bold tabular plate typography with a blue country band, matching the reference HUD.
- Single `:app` module, no navigation library: tab state is saved with `rememberSaveable`; the history detail is a dialog overlay keyed by record ID, so it can be opened both from the History tab and from the landscape camera rail.
- Camera, processing and review states are mutually exclusive: live analysis pauses while a capture is analysed or a pending result is open, and temporary capture files are cleaned up on discard or on next app start.
- State lives in `MainViewModel` + repositories; the UI is fully Compose except the `PreviewView` interop.
#   m o b i l e A N P R  
 