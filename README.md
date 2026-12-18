# CleanDeck

**CleanDeck** (`com.personal.cleandeck`) is a personal-use, offline-first Android media and WhatsApp storage cleaner built with **Kotlin**, **Jetpack Compose**, and **Material 3 Expressive**.

> Designed for personal sideloading (`MANAGE_EXTERNAL_STORAGE`) so Gallery folders, hidden `.trashed-*` files, and WhatsApp `/Android/media/` directories can be audited and cleaned directly on-device with zero cloud uploads.

---

## Features

### Media Cleaner
- **All Media & Folder Overview:** Includes a unified **All** folder combining unreviewed media across every Gallery folder and WhatsApp visual directory, plus individual folder cards with **month-by-month progress rings** (`MMM yyyy — reviewed/total`).
- **120fps Swipe Deck:** Preloads and viewport-scales the next 4 items in Coil's memory cache, uses zero-recomposition `Animatable` + `VelocityTracker` drag physics, and binds a single reusable Media3 `ExoPlayer` asynchronously for muted auto-playing videos with seek bar and mute toggle.
- **Triage Controls:** Fixed `[Delete] [Undo] [Keep]` action row, swappable left/right swipe directions in Settings, tap-to-inspect metadata & pinch-to-zoom modal, sort options (`Newest`, `Oldest`, `Largest`, `Smallest`), and a **20-step persisted Undo stack**.
- **Quick-Clean Buckets:**
  - **Duplicates:** Exact byte-identical (`sizeBytes` → `MD5`) + cross-source Gallery vs. WhatsApp matches.
  - **Bursts:** 64-bit perceptual `dHash` clustering with side-by-side comparison and automatic **Sharpest** shot highlighting.
  - **Blurry / Dark:** Local Laplacian variance sharpness and mean luminance scoring (`Strict` / `Balanced` / `Loose` sensitivity).
  - **Screenshots**, **Screen Recordings**, and **Large Videos** (configurable threshold, default `50 MB`).

### Cross-Source Duplicate Detection (Gallery ↔ WhatsApp)
- Two-tier matcher cached in Room (`file_hash_cache`):
  1. **Exact Match:** `sizeBytes` + `MD5` across Gallery and WhatsApp.
  2. **Perceptual Match:** 64-bit `dHash` (`HammingDistance <= 8`) with `<= 6%` aspect-ratio tolerance for re-compressed/resized images, and duration (`±1500 ms`) + sampled keyframe `dHash` (`HammingDistance <= 10`) for videos.
- Always preserves the **Gallery original** as **Keep** and flags the WhatsApp copy in both **WhatsApp Cleaner** (`IN GALLERY` badge, `Duplicates` filter, one-tap selection helpers) and **Media Cleaner → Duplicates** (side-by-side comparison).

### WhatsApp Cleaner
- Detects both **WhatsApp** (`/Android/media/com.whatsapp/WhatsApp/`, plus legacy `/WhatsApp/`) and **WhatsApp Business** (`/Android/media/com.whatsapp.w4b/WhatsApp Business/`) with a quick switcher.
- Segmented storage breakdown header and **"Manage by Chat"** shortcut (safely falls back to launching WhatsApp or Android App Info if internal activities are unexported).
- Covers all 9 categories: **Images**, **Videos**, **Stickers** (animated `.webp`), **Voice Notes** (`.opus`), **Audio**, **Documents**, **GIFs**, **Status Cache** (`.Statuses`), and **Local Backups** (`Databases/`).
- Flags `Sent/` duplicates via size + MD5, detects burst **Date Clusters**, locks the most recent local `msgstore` backup by default (with double-confirmation unlock), and includes inline `.opus` waveform audio playback, visual modals, `FileProvider` document viewing, and Swipe Deck mode.

### Review Bin, Trash Cleaner & Persistent Reminders
- **Shared Review Bin:** Compact top-header pill (`count • size`) opening a shared staging sheet with `All` / `Media` / `WhatsApp` filters, per-item restore, **Safe Trash** (`MediaStore.createTrashRequest()` chunked in 80-URI batches) or **Permanent Delete** (`File.delete()` + `MediaScannerConnection.scanFile()`), and a celebratory Session Recap with lifetime space reclaimed.
- **Hidden Trash Cleaner (Settings):** Scans `MediaStore` (`QUERY_ARG_MATCH_TRASHED = MATCH_ONLY` on API 30+) and accessible `.trashed-*` files, and permanently empties them via chunked `MediaStore.createDeleteRequest()` + direct deletion while refreshing `StatFs` free space.
- **Persistent Reminder Engine:** Room-backed cycle state machine (`Daily`, `Weekly`, `Bi-weekly`, `Monthly` with day `29–31` clamping, `Custom N days`) across `Media`, `WhatsApp`, or `Both`, optional smart MB/GB threshold, midnight overdue rollover, `AlarmManager` + 3-hour `WorkManager` watchdog + boot/time/package receivers, `setDeleteIntent()` 45-second swipe-back guard, `Open Cleaner` / `Mark Cleaned` / `Snooze 1 Day` notification actions, and a top Due/Overdue status chip.

---

## Tech Stack
- **Language & UI:** Kotlin `2.3.10`, Jetpack Compose (BOM `2026.02.01`), Material 3 Expressive (`1.5.0-alpha18`, `MotionScheme.expressive()`)
- **Theme Modes:** Dark (Obsidian Slate & Mineral Jade), Pure Black (AMOLED), Light, and Dynamic Color (Android 12+)
- **Persistence & Background:** Room (`2.8.5` + KSP `2.3.13`), Jetpack DataStore Preferences (`1.2.1`), WorkManager (`2.12.0`)
- **Media:** Coil 3 (`3.3.0`: compose, gif, video), AndroidX Media3 ExoPlayer (`1.7.1`)
- **SDK:** `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`

---

## Build & Test

1. Ensure `local.properties` points to your local Android SDK:
   ```properties
   sdk.dir=C\:\\Users\\<User>\\AppData\\Local\\Android\\Sdk
   ```
2. Build the debug APK and run unit tests:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```
   *(On Windows PowerShell: `.\gradlew.bat assembleDebug testDebugUnitTest`)*
3. Output APK location:
   `app/build/outputs/apk/debug/app-debug.apk`
