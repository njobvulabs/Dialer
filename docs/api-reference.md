# API Reference

## Core classes & functions

### `MainViewModel`
- **`useGlassmorphism: Boolean`** – controls glassmorphism tint on `FloatingTopBar`.
- **`confirmExitOnBack: Boolean`** – whether Back at the app root shows the exit dialog.
- **`themeMode: Int`** – `DARK`, `LIGHT`, or `SYSTEM`; dark mode now enforced at Bcore level for sandboxed apps.
- **`launcherShowDashboardPage: Boolean`** – shows the optional Tools & Dashboard page.
- **`launcherColumns, launcherTileSize, launcherIconShape, launcherShowLabels, launcherShowSections, launcherShowRecent, launcher_pinned, launcher_recent`** – launcher home grid settings.
- **`smsUnreadCount: StateFlow<Int>`** – unread SMS badge source.
- **`favoriteContacts: StateFlow<List<ContactEntity>>`** – favourite contacts for the shelf.
- **`combinedContacts: Flow<List<ContactEntity>>`** – contacts filtered by search query.
- **`mediaIndex: Flow<List<MediaItem>>`** – stale‑while‑revalidate media index (refreshes every 5 min, targeted roots).
- **`refreshMediaIndex(force: Boolean)`** – manual refresh; keeps last good index on failure.
- **`requestFolderStats(dir: String)`** – bounded walk (max 8 k entries) returning `FolderStats` (size, entry count, `partial` flag).
- **`storageRoots: Flow<List<StorageRoot>>`** – internal + external volumes; cached, refreshed on demand.
- **`showFileThumbnails: Boolean`** – master switch for thumbnail preview; can be toggled in Settings.
- **`showConfirmExitOnBack: Boolean`** – same as `confirmExitOnBack`; kept for backward compatibility.
- **`isNightMode(): Boolean`** – override for sandboxed apps (now wired into Bcore).
- **`setNightMode(value: Boolean)`** – removed from UI; night mode now set at Bcore level.

### `MainActivity`
- **`immersiveAppId`** – scalar that routes to the appropriate immersive screen.
- **`shouldBeImmersive`** – `when (immersiveAppId) { "video" -> true, "camera" -> false, "bible" -> false, "web" -> true, "browserdownloads" -> true, "webapp:" -> false, ... }`. Controls whether system bars are hidden.
- **`edgeToEdgeImmersive`** – `true` when `immersiveAppId == "web" && isBrowserFullscreen` (drops outer padding for fullscreen video).
- **`launchById(id: String)`** – dispatches to the correct screen; records `immersiveReturnId` for back‑route handling.
- **`closeImmersive()`** – clears immersive state, restores previous route, clears `browserInitialUrl` and `isBrowserFullscreen`.
- **`recordRecentApp(id: String)`** – records a launch in the recent‑apps CSV (`launcher_recent`).
- **`returnToLauncherFromLock`** – callback used by AppLock overlay to return to Home.
- **`exitToNjDialer()`** – callback used by Gecko web‑app overlays to exit to NJ‑Dialer rather than system launcher.

### Immersive screen routes (selected)
| `immersiveAppId` | Screen | Notes |
|------------------|--------|-------|
| `"video"` | `VideoPlayerScreen` | Full‑screen video; uses `shouldBeImmersive` + `SystemBarsImmersiveUtility`; top/bottom floating bars with `statusBarsPadding()` / `navigationBarsPadding()`.
| `"camera"` | `CameraScreen` | Edge‑to‑edge; self‑insets its own chrome; no on‑screen back.
| `"bible"` | `BibleScreen` | No immersive; self‑insets.
| `"hymns"` | `HymnScreen` | No immersive; self‑insets.
| `"ocr"` | `OcrScreen` | No on‑screen back; relies on system gesture; glassmorphism optional.
| `"downloader"` / `"downloads"` | `VideoDownloaderScreen` / `DownloadsScreen` | `"downloads"` is a normal‑inset route that closes to launcher; `"browserdownloads"` records `immersiveReturnId = "web"` to return to browser.
| `"trash"` | `RecycleBinScreen` | Plain immersive id; back returns to launcher/Phone, not to Files.
| `"settings"` | `SettingsScreen` | One‑screen scroll; top‑bar search icon toggles visibility; section‑jump chips unchanged.
| `"launcher"` | `LauncherPager` / `LauncherHomeScreen` | Edge‑to‑edge home grid; clock/header, search, sections, recent/favourite/pinned tiles.
| `"phone"` | `PhoneMainScreen` | Icon‑only bottom nav (`alwaysShowLabel = false`, `contentDescription` set per tab).
| `"sandbox"` | `SandboxScreen` | APK sandbox UI; GMS card hidden when `!BlackBoxCore.get().isSupportGms()`.
| `"web"` | `GeckoBrowserScreen` | In‑app browser via GeckoView 153; chrome pill, fullscreen video, downloads.
| `"webapp:"` | Legacy WebView fallback (kept for restored state; hub no longer launches).
| `"btinput"` | `BtInputScreen` | Bluetooth HID peripheral (mouse/keyboard).
| `"bttransfer"` | `BtTransferScreen` | Bluetooth file transfer.
| `"qrscanner"` | `QrScannerScreen` | QR code scanner via CameraX + ML Kit.
| `"vnc"` | `VncScreen` | VNC viewer for external servers.
| `"radio"` | `RadioScreen` | Internet radio player.
| `"apkbackup"` | `DeviceInfoScreen` (initialTab=`"apps"`) | APK backup / installed apps list.
| `"deviceinfo"` | `DeviceInfoScreen` (initialTab=`"info"`) | Phone info / battery / storage.

### Key utility functions (import locations)
- `FolderStats.folderStats(dir: String, maxEntries: Int = 60_000): FolderStats` – `app/src/main/java/com/example/util/StorageHelper.kt`.
- `MediaThumbnails.loadThumbnail(id: String, mtime: Long, size: Long): Bitmap?` – `app/src/main/java/com/example/util/MediaThumbnails.kt`; bounded LruCache (16 MB disk, 128‑entry negative), never recycle cached bitmap.
- `RecycleBin.trash(file: File)` – moves file to `<root>/.nj-trash/…`; quota‑enforced (default 512 MB); index written temp‑then‑rename.
- `SandboxActions.installPackageAsUser(apk: File, userId: Int)` – BlackBox core; preserves split APKs.
- `SandboxActions.globalFakeLocation()` – reads `BLocationManager.get().getGlobalLocation()`.
- `YtDlp.warmUp(context: Context)` – extracts bundled Python/FFmpeg once on the download path.
- `QuickDownloadDialog.show(...)` – presents detect/⬇ UI; uses njbrowser extension for video detection.
- `SearchIconButton(isActive, onClick, contentDescription = "Search")` – `ui/components/DesignSystem.kt`.
- `SearchToggleField(query, onQueryChange, searchToggle, visible, placeholder = "Search")` – same file; the icon is placed by the caller.
- `FloatingTopBar(modifier, contentPadding, shape, useGlass, glassTint, content)` – `ui/components/FloatingTopBar.kt`.

### Important constants & prefixes
- `NAV_STACK_MAX = 50` – caps the file‑navigation history trail.
- `FOLDER_STATS_MAX = 200` – LRU cache size for folder size measurements.
- `MEDIA_SCAN_MAX_DEPTH = 4` and `MEDIA_SCAN_MAX_ENTRIES = 60_000` – walk bounds in `MainViewModel.refreshMediaIndex`.
- `DEFAULT_QUOTA_MB = 10240L` – 10 GB Recycle Bin quota.
- `SIZE_RE` – regex accepting `~`‑prefixed estimated sizes and `B` unit for yt‑dlp total‑bytes parsing.
- `CODE_EXTENSIONS` – set of file extensions mapped to `Code` icon category (private to `getFileIconAndTint`).

### Build‑time generated sources
- Room DB under `app/build/` – after changing entities/DAOs, run a full Gradle build; sources appear under `app/build/generated/ksp/debug/ksp/com/example/data/db/`.
- KSP version matches `com.example:room-ktx` version defined in `libs.versions.toml`.

## Quick navigation
- **MainActivity** – the single entry point; `MainAppContent` composes the current screen based on `immersiveAppId`.
- **Screens** – each screen lives under `ui/screens/<feature>/<Name>Screen.kt`; they receive a `viewModel: MainViewModel` (or appropriate view model) and an `onClose` callback only when needed.
- **Services** – background services (`AudioPlaybackService`, `SmsNotificationListener`, `CustomInCallService`, `ScreenRecorderService`, `HidSessionService`, `BtTransferService`, `WebAppKeepAliveService`) are declared in `AndroidManifest.xml` and wired from `MainViewModel`/`NjApp`.