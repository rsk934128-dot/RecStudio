<div align="center">

![RecStudio Hero Banner](docs/images/recstudio_hero_banner.jpg)

# RecStudio — Smart Android Screen Capture Studio

**A modern Kotlin & Jetpack Compose screen recorder with studio quality presets, dual audio capture, floating Facecam & Magic Brush, built-in Trim/Crop & GIF export, automatic watermarking, shake-to-stop, and Firebase Cloud Backup.**

[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Language](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Backend](https://img.shields.io/badge/Firebase-Firestore%20%26%20Auth-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)](https://firebase.google.com)

*Available natively in **বাংলা (Bengali)** & **English** with instant in-app switching.*

</div>

---

## Overview

**RecStudio** turns your Android device into a complete mobile screen recording & content creation studio. Built cleanly with **Jetpack Compose**, **Material Design 3**, **MediaProjection**, **CameraX**, **Media3 Transformer**, and **Firebase Firestore**, it handles everything from high-framerate gameplay capture to post-recording editing, branding, and cloud synchronization—without leaving the app.

![RecStudio Capture, Edit & Cloud Workflow](docs/images/recstudio_workflow_showcase.jpg)

---

## Key Features

### 1. Studio Capture & Presets (`Studio` & `Settings`)
- **One-Tap Studio Presets:** Switch instantly between **4K Ultra (60 FPS, 24 Mbps)**, **1080p Pro (60 FPS, 12 Mbps)**, **1080p Balanced**, **720p Compact**, and **480p Lite**, or customize resolution, framerate, and bitrate independently.
- **Flexible Audio Source Selector:** Record **Internal Audio** (Android 10+ app & game sound), **Microphone** voiceover, **Both (Mixed)**, or **Mute**.
- **Smart Capture Controls:** Countdown timer (`Off` / `3s` / `5s`), orientation lock (`Auto` / `Portrait` / `Landscape`), auto-minimize on start, and live notification shade controls (**Pause / Resume / Stop**).

### 2. Live Floating Overlay Tools
![RecStudio Creative Tools](docs/images/recstudio_tools_illustration.jpg)

- **Floating Facecam Overlay (CameraX):** Draggable live camera preview bubble for reaction videos and tutorials, with front/back lens flip, **Circle** or **Rounded Box** frame shapes, and **Small / Medium / Large** sizing. Works inside RecStudio and over other apps when overlay permission is enabled.
- **Floating Magic Brush Annotation:** Draw, circle, or highlight directly on the screen while recording with **Magic Glow**, **Highlighter**, and **Pen** modes, custom colors, brush thickness, **Undo**, **Clear**, and pass-through lock mode.
- **Shake Device to Stop Recording:** Real accelerometer-backed double-shake detector (`Gentle`, `Normal`, `Firm` sensitivity) with subtle haptic confirmation for instant, hands-free recording termination.

### 3. Library, Editor & GIF Export (`Recordings`)
- **Video Library:** Browse, play, share, rename, and delete MP4 clips saved safely in `Movies/RecStudio`.
- **Trim & Crop Video Editor:** Interactive timeline frame trimmer paired with aspect-ratio & freeform frame cropping powered by **AndroidX Media3 Transformer**.
- **Animated GIF Converter:** Export any clip range directly to animated GIF (`Pictures/RecStudio`) with custom **FPS (2–30)**, **Loop behavior** (`Infinite`, `Once`, `Custom count`), and **Resolution (`360p` / `480p` / `640p`)**.

### 4. Automatic Branding & Cloud Sync (`Settings`)
- **Custom Text & Image Watermarking:** Brand every newly recorded MP4 automatically with custom text and/or a logo picked via the zero-permission **Android Photo Picker**, complete with a live preview stage, **Glass Pill / Bold Outline / Minimal** styles, 5 placement anchors, size, and opacity controls.
- **Firebase Cloud Backup & Sync:** Authenticate securely with **Google Sign-In (Jetpack Credential Manager)**, toggle **Auto Cloud Sync**, back up recordings (up to 12 MB per clip) into user-isolated Firestore storage, and restore or delete cloud backups anytime.

---

## বাংলা সংক্ষিপ্ত বিবরণ (Bengali Summary)

**RecStudio** হলো অ্যান্ড্রয়েডের জন্য একটি সম্পূর্ণ স্ক্রিন রেকর্ডিং ও ভিডিও এডিটিং স্টুডিও অ্যাপ:
- **স্টুডিও রেকর্ডিং:** ৪K/১০৮০p/৭২০p/৪৮০p প্রিসেট, ৬০ FPS সাপোর্ট, এবং ইন্টারনাল অডিও, মাইক্রোফোন বা উভয় একসাথে রেকর্ড করার সুবিধা।
- **লাইভ ওভারলে টুলস:** রিঅ্যাকশনের জন্য ভাসমান **ফেসক্যাম** এবং রেকর্ডিং চলাকালীন স্ক্রিনে আঁকার **ম্যাজিক ব্রাশ**।
- **এডিটর ও GIF এক্সপোর্ট:** ইন-অ্যাপ **Trim & Crop** ভিডিও এডিটর এবং সরাসরি **Animated GIF** তৈরির সুবিধা।
- **ব্র্যান্ডিং ও স্মার্ট কন্ট্রোল:** সব ভিডিওতে অটো **কাস্টম টেক্সট ও লোগো ওয়াটারমার্ক**, **ফোন ঝাঁকিয়ে রেকর্ড বন্ধ (Shake to Stop)**, এবং **Google Sign-In + Firebase Firestore ক্লাউড ব্যাকআপ ও রিস্টোর**।

---

## Tech Stack & Architecture

| Layer | Technologies |
| :--- | :--- |
| **UI & Design** | Kotlin, Jetpack Compose, Material Design 3, Edge-to-Edge, Adaptive Navigation Bar / Rail |
| **Architecture** | MVVM (`MainViewModel` + `StateFlow`), Repository Pattern, Kotlin Coroutines & Flow |
| **Screen & Audio Capture** | `MediaProjection`, `ForegroundService`, `MediaRecorder`, `AudioPlaybackCapture` + `MediaCodec` / `MediaMuxer` |
| **Camera & Overlay** | CameraX (`PreviewView`), `WindowManager` System Overlays (`TYPE_APPLICATION_OVERLAY`), Custom `Canvas` |
| **Video & GIF Processing** | AndroidX Media3 `Transformer` (`Crop`, `OverlayEffect`, `BitmapOverlay`), `GifEncoder` |
| **Sensors & Storage** | `SensorManager` (`TYPE_ACCELEROMETER`), DataStore Preferences, Scoped `MediaStore`, Photo Picker |
| **Cloud & Security** | Firebase Auth (Credential Manager Google Sign-In), Cloud Firestore + Zero-Trust `firestore.rules` |

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                      # Adaptive Compose scaffold, navigation & launchers
├── model/
│   ├── RecordingModels.kt               # Capture settings, watermark, brush, facecam & GIF models
│   └── CloudBackupModels.kt             # Firestore backup & chunk entities
├── data/
│   ├── RecordingRepository.kt           # MediaStore library queries, thumbnails & timeline frames
│   ├── SettingsRepository.kt            # DataStore settings & watermark logo persistence
│   ├── VideoEditorEngine.kt             # Media3 Transformer trim & crop exporter
│   ├── GifExportEngine.kt               # Frame extraction & animated GIF encoder
│   ├── WatermarkEngine.kt               # Media3 OverlayEffect watermark stamping
│   ├── CloudAuthManager.kt              # Jetpack Credential Manager + Firebase Auth
│   ├── CloudBackupRepository.kt         # Chunked Firestore backup & MediaStore restore
│   └── FirestoreErrorHandler.kt         # Structured Firestore diagnostic logging
├── service/
│   ├── ScreenRecordService.kt           # Foreground capture, watermarking & notification controls
│   ├── MediaCodecAudioVideoRecorder.kt  # Dual internal + microphone audio muxer
│   ├── FacecamOverlayController.kt      # System overlay CameraX bubble
│   ├── MagicBrushOverlayController.kt   # System overlay screen annotation canvas
│   └── ShakeToStopDetector.kt           # Accelerometer double-shake detector
└── ui/
    ├── MainViewModel.kt                 # Unified reactive state & async pipelines
    ├── screens/                         # StudioScreen, RecordingsScreen, SettingsScreen
    ├── components/                      # Player, Trim/Crop Editor, GIF Sheet, Watermark & Cloud UI
    └── theme/                           # Material 3 colors, typography & shapes
```

---

## Getting Started

1. **Clone & Open:** Open the project in Android Studio (AGP 9.1+, Compile SDK 36, Min SDK 24).
2. **Firebase Configuration (for Cloud Backup & Sync):**
   - `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` configure Firebase Auth and the named Cloud Firestore database.
   - `firestore.rules` enforces strict owner-only access (`request.auth.uid == userId`) and payload schema validation.
3. **Build & Run:**
   ```bash
   ./gradlew :app:assembleDebug
   ```
4. **Verify Firestore Security Rules (Optional):**
   ```bash
   firebase emulators:start --only firestore
   FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
   ```

---

## GitHub APK Release (CI/CD)

This repository includes an automated GitHub Actions workflow (`.github/workflows/release-apk.yml`) to build and publish ready-to-install APK files directly on GitHub Releases.

### Option 1: Release by Pushing a Version Tag
```bash
git add .
git commit -m "Prepare release v1.0.0"
git tag v1.0.0
git push origin main --tags
```
GitHub Actions will automatically build the APK, generate `SHA256SUMS.txt`, and publish a GitHub Release under **Releases**.

### Option 2: Manual Release from GitHub UI
1. Open your repository on GitHub and go to the **Actions** tab.
2. Select **Release Android APK** from the left sidebar.
3. Click **Run workflow**, enter a release tag (e.g. `v1.0.0`), keep **Publish GitHub Release with APK** checked, and click **Run workflow**.

### Optional Secrets (Firebase Cloud Backup & Custom Signing)
GitHub's Push/Export omits `debug.keystore.base64` and `app/google-services.json`. By default, the workflow automatically generates a fresh `debug.keystore` so the APK builds cleanly right away. To also enable **Firebase Cloud Backup & Google Sign-In** or **Play Store Release Signing** in your GitHub-built APK, add these repository secrets (**Settings → Secrets and variables → Actions**):
- `GOOGLE_SERVICES_JSON` (or `GOOGLE_SERVICES_JSON_BASE64`): Contents of `app/google-services.json` (enables Cloud Backup & Sign-In)
- `DEBUG_KEYSTORE_BASE64`: Contents of `debug.keystore.base64` (matches the SHA-1 fingerprint registered in Firebase)
- `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`: Optional `.jks` keystore (`keyAlias = upload`) to also build `RecStudio-<tag>-release.apk`

### গিটহাব থেকে APK রিলিজ করার নিয়ম
1. AI Studio থেকে **Push to GitHub** করুন অথবা `main` ব্রাঞ্চে কোড পুশ করুন।
2. কোড পুশ হলেই GitHub Actions স্বয়ংক্রিয়ভাবে APK বিল্ড করে রিপোজিটরির **Releases** সেকশনে পাবলিশ করে দেবে।
3. নির্দিষ্ট ভার্সন ট্যাগে রিলিজ করতে চাইলে `git tag v1.0.0 && git push origin v1.0.0` রান করুন অথবা **Actions → Release Android APK → Run workflow** থেকে রান করুন।
4. বিল্ড শেষ হলে রিপোজিটরির **Releases** পেজ (অথবা Actions রান পেজের **Artifacts**) থেকে APK ডাউনলোড করা যাবে।
5. *(ঐচ্ছিক)* রিলিজ APK-তে Firebase Cloud Backup সক্রিয় রাখতে চাইলে GitHub **Settings → Secrets → Actions**-এ `GOOGLE_SERVICES_JSON` ও `DEBUG_KEYSTORE_BASE64` যোগ করুন।
