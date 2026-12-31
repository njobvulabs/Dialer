# Release Notes

## Version 2026-12-31 (this release)
- **Scan to PDF removed:** deleted the Scan to PDF screen (`ui/screens/scanpdf/ScanPdfScreen.kt`), removed the `scanpdf` Home-grid/catalog entry and artwork mapping, removed camera-to-ScanPDF handoff extras (`scan_pdf_uri`/capture flag), and kept `"scanpdf"` in `MainActivity`'s non-restore immersive-id guard so stale saved state cannot restore a removed route. Updated README/docs/AGENTS to match.

- Added **ScreenStream** (4.6.0, MIT) from `ports/ScreenStream/` as ten Android library modules (`:screenstream` plus nine `:screenstream-*` modules), launched from the Home grid **Ported apps** → **ScreenStream** tile (`info.dvkr.screenstream.SingleActivity`, non-exported, in its own task via `taskAffinity`, hosted in the main process). Upstream UI/theme are kept intact; mirrors the screen over **MJPEG**, **RTSP**, and **VNC**. About keeps only privacy options when required; Rate app/Source code/Terms and conditions/Privacy policy/License links and their locale strings were removed.
- **Fixed:** ScreenStream no longer crashes on open with `AbstractMethodError` for `StreamingModule.Ui.CaptureActionButton(...)` (MJPEG Compose default-wrapper mismatch from the default `modifier` argument). `CaptureActionButton` now requires an explicit `modifier` in the contract and MJPEG/RTSP/VNC implementations/callers pass it; clean stale ScreenStream/host dex caches when rebuilding.
- ScreenStream uses F-Droid flavor sources only (no ads, in-app updates, Play Store billing/review code); Play Store source sets and WebRTC streaming modules/runtime are removed. `ScreenStreamBootstrap` idempotently loads ScreenStream's Koin modules in the main process only (sharing Koin `4.1.0` `GlobalContext` with mpvEx and preserving host night mode).
- ScreenStream permissions/caveats: MediaProjection consent prompt on capture start, foreground services (`specialUse|mediaProjection`, plus `microphone` for RTSP) and notifications, optional `RECORD_AUDIO` for RTSP mic audio, and `CHANGE_WIFI_MULTICAST_STATE` (re-introduced for RTSP). Its Quick Settings tile service is non-exported and cannot bind cross-UID from SystemUI by design. Changing language inside ScreenStream settings calls process-wide `AppCompatDelegate.setApplicationLocales`, which also changes the host locale until changed back. Host resolved dependencies move to Compose UI/runtime/foundation/animation `1.13.1` and Material3 `1.5.0` (using `-Xskip-prerelease-check`); offline build, unit/Robolectric tests, and APK audits pass, but on-device runtime smoke testing of ScreenStream is still pending.

## Version 2026-12-29
- FeurTok settings: removed **Permanent lock** from the Settings footer and removed its frozen-surface and Unlock Timer restrictions from `FeurConfig`/`UnlockTimerManager`; all surface blocks and Unlock Timer options are reversible.
- FeurTok settings: removed **Automatic update check** and **Check for updates now** from Privacy (previously Privacy and updates), along with the launch-time GitHub Releases check, `UpdateChecker`, `auto_update_check` pref, `GITHUB_REPO` build-config field, and `feurtok.repo` property. FeurTok makes no outbound update-check requests; the Privacy subpage keeps only the Block telemetry toggle and version info.
- Fixed **Terminal showing “Copying rootfs…” then exiting to the launcher**: rootfs installation now streams `debian-rootfs.tar.xz` directly from assets through XZ/TAR into a `.tmp` directory, applies `etc/passwd`/`resolv.conf` and the ready marker before atomic rename, cleans stale transient archives, guards archive entry paths, preserves symlinks/permissions, and deletes symlink-safe on failure. Terminal setup failures now stay in-app with Retry / Clear terminal data instead of auto-creating a broken session, a finished last session no longer exits the route automatically, and Clear terminal data wipes internal/external rootfs + temp dirs and retriggers setup.
- **Web App Creator** desktop‑mode switch now takes effect: `GeckoWebAppHolder.sessionFor` verifies session spec (URL + desktop) before reuse, preventing stale UA mode.
- **Web App Creator** clear data now works across processes: a new `CustomWebAppMaintenanceService` (declared per `:webappN` process) releases the Gecko session, stops the keep‑alive service, deletes the profile directory, and kills the process so the main process can safely remove `filesDir/custom_webapp_N`.
- **Web App Creator** `https` → `http` downgrade fixed: `CustomWebApps.normalizeUrl` preserves explicit `https://` schemes and defaults to `https` for addresses without a scheme, preventing accidental HTTP loading.

## Version 2026-12-28
- Vendored **OpenDocument Reader** integrated as library module `:opendocument` (`ports/OpenDocument/app`, `app.opendocument.droid`), Foss-equivalent flat build with no ads/Play/billing/review dependencies, launched from the Home grid **Ported apps** tile; manifest neutralized (no launcher/catch-all intent filters, `exported=false` activities, catch-all disabled, conflicting network security config removed) and NDK pinned to `27.1.12297006`.
- Removed the in-app Document Viewer and Text Editor permanently: `DocumentViewerScreen.kt`, `util/OdrDocumentRenderer.kt`, `TextEditorScreen.kt`, `util/TextFileCodec.kt`, `CodeHighlighter`, the `"documents"`/`"texteditor"` routes/catalog tiles/artwork entries, the host `odr` version/catalog entries, `implementation(libs.odr)`, and the `app.opendocument.core.**` keep rule. Supported text/code/document files opened from the File Manager now route to the OpenDocument Reader ported app via `MainActivity.openInOdrApp` (host FileProvider URI -> explicit `app.opendocument.droid.ui.activity.MainActivity` with `FLAG_GRANT_READ_URI_PERMISSION`).
- Added **Bing wallpapers** mode for the launcher background (`launcher_wallpaper_mode = 2`, `util/BingWallpapers.kt`): fetches up to 8 recent daily Bing images on a 12-hour throttle with optional Wi-Fi-only guard, caches under `filesDir/bing_wallpapers`, reuses existing slideshow interval/shuffle settings, shows Bing image copyright attribution in Launcher Settings, and clears Bing cache on reset.
- Removed ODR “Support the app” / sponsor / trial-support rows from the Foss-equivalent build.
- Removed mpvEx About-screen Donate section and NewPipe Donate drawer/About links/strings; donation URLs/resources are no longer exposed in the ported app UI.
- Fixed WhatsGo/WhatsGo2 Settings > About not opening (use `ic_whatsgo_launcher_foreground` + required Material3 expressive imports) and made the Updates/Status 3-dots menu actionable (opens Status privacy settings) in both ports.
- Removed **Call Stats** and **Contact Tools** apps permanently (catalog entries, routes, screens, utility, and artwork mappings).
- OpenDocument Reader settings: removed **What's new** and **Help and contact** rows/flow (`WhatsNewActivity`/`WhatsNew` wiring removed).
- mpvEx About: removed **Libraries** and **GitHub** buttons/screen.
- Floating Assistant: removed **Contacts** and **Clipboard snippets** actions/sections; low panel opacity now forces readable white content text.
- WhatsGo/WhatsGo2 About: removed website, Telegram, star, support-the-developer, creator/collaborators, and share-crash-log actions; removed support prompt flow.
- NewPipe: removed **About & FAQ** drawer entry.
- FeurTok settings: simplified Privacy and updates options (retained the telemetry toggle).
- Fixed **deletes failing on the SD card** in the File Manager ("Delete failed — file left in place" even with All files access granted): the Recycle bin now keeps a **per-volume `.nj-trash`** (internal file → internal bin, SD file → SD-card bin; the single `index.json` stays on primary storage and each entry records its `payloadDir`), so an SD delete takes the same instant same-volume `renameTo` an internal delete always took instead of the failing cross-volume copy+delete. Also verifies the source is actually gone after a move (a refused unlink reported `false`, not an exception, and was counted as success) and records folders as directories again (the flag was read after the move, so it was always false).

## Version 2026-12-26
- Removed the GeckoView WhatsApp / WhatsApp 2 web apps permanently (`GeckoWebActivity`, `GeckoWebActivity2`, `:whatsapp`, `:whatsapp2`, `KeepAliveWhatsapp1Service`, `KeepAliveWhatsapp2Service`, `ic_brand_whatsapp.xml`, WhatsApp catalog/artwork entries, WhatsApp-specific WebView bridges/diagnostics, and stale persisted WhatsApp IDs). Native ports `WhatsGo` and `WhatsGo2` and general browser URL loading remain intact.
- Synced WhatsGo/WhatsGo2 ports from upstream WhatsGo source (push disabled in NJ-Dialer: `PushSetup.supported=false`, no GMS/FCM wiring). Rebuilt `engine.aar` with upstream `tools/build_engine.sh` + meowcaller (`whatsgo` branch); `:whatsgo2` compileOnly-uses `:whatsgo`'s AAR to avoid duplicate `go.Seq`/`go.engine.gojni` packaging (both AARs have identical Java bindings and differ only in `libgojni.so`). Fixed host-launch crash by resolving the container via `WhatsGoBootstrap.container(Application)` in `ViewModelFactory` (no host-app cast).
- Restored WhatsGo2 isolation strings clobbered by upstream sync (`whatsgo2.db*`, `whatsgo2_messages.db`, `whatsgo2_settings`, `whatsgo2_exit_bubble/sync/profile_edits`, `whatsgo2_push*`, `whatsgo2:push`/`whatsgo2:notification`, `whatsgo2://call/...`) so WhatsGo2 no longer points at WhatsGo1's engine DB/prefs/markers.

## Version 2026-12-23
- Browser desktop mode is off by default (`desktop_mode` pref defaults to `false`; can still be toggled on and persists).
- Restored the Exit button on the browser's navigation row (Back / Forward / Home / Downloads / Exit), wired to the existing two-choice Exit & keep running / Close browser dialog.
- Browser external downloads show a "Download file? Yes / No" confirmation before starting; web-app downloads stay dialog-free.
- mpvEx Advanced > Logging > Verbose logging defaults to off (`verbose_logging` pref default `false`).
- NewPipe debug settings LeakCanary heap dumping defaults to off; `NewPipeBootstrap` applies debug `DebugLeakCanaryConfig` so `allow_heap_dumping_key` (default `false`) is respected.
- WhatsGo: renamed port launcher foreground drawable to avoid host resource merge collision (fixes About screen `painterResource` crash), and clear `ViewModelStore` on post-logout recreate only after the new Activity starts (fixes NavHost `setGraph` crash/freeze).
- Ported apps (Fork Lite, WhatsGo, FeurTok): floating exit bubbles are consistently 48dp, use `.requiredSize(48.dp)`/fixed `FrameLayout` size to prevent parent constraints from expanding them (fixes WhatsGo full-screen bubble), and remember their last x/y position in per-app SharedPreferences (`forklite_exit_bubble`, `whatsgo_exit_bubble`, `feurtok_exit_bubble`). Dragging near a left/right edge docks them half-offscreen (24dp overhang, 24dp snap margin, matching the sandbox exit bubble), while y stays clamped to the display.
- Removed the YouTube, TikTok, Perplexity, and Grok web apps permanently (`WEB_APPS`, `WEB_APP_MODULES`, `AppArtwork` gradients/logos, and `ic_brand_youtube.xml`/`ic_brand_tiktok.xml`/`ic_brand_perplexity.xml`/`ic_brand_grok.xml`); remaining Gecko web apps are WhatsApp/WhatsApp 2/Telegram/Gemini/ChatGPT/AI Studio/Classroom/Meet/Gmail/Web App Creator.

## Version 2026-12-22
- Vendored NewPipe integrated as an in-app launcher app in **Ported apps** category while keeping NewPipe original UI/theme.
- NewPipe wired as library module `:newpipe` (`ports/NewPipe/app`); host bootstraps embedded NewPipe via `NewPipeBootstrap.ensure()` / `App.ensureEmbedded()` and launches `org.schabi.newpipe.MainActivity`.
- NewPipe port fixes: AppCompat theme for MainActivity, embedded Application init (no host crash-handler takeover), core library desugaring, removed empty/broken extractor coordinate, pinned NewPipeExtractor to `v0.26.5` (v0.27.2 jar contains Java records and fails D8 on current AGP setup).
- Added `ports/NewPipe/newpipe-port.md` with update/do-don't checklist and extractor bump guidance.

## Version 2026-12-21
- Vendored mpvEx integrated as an in-app launcher app in **Ported apps** category while keeping mpvEx original UI/theme/icon.
- mpvEx wired as library module `:mpvex` (`ports/mpv/app`); host bootstraps Koin via `App.startKoinIfNeeded()` and launches `app.marlboroadvance.mpvex.MainActivity`.
- Port conflicts neutralized (launcher/exported intents, crash handler ownership, FileProvider/provider conflicts handled by host manifest rules).

## Version 2026‑12‑18
- Local/IP URLs in the browser and Web App Creator default to `http://` instead of being upgraded to HTTPS.
- GeckoView load failures now show `assets/browser_error.html` with Retry/Back and temporary bad-certificate/HTTPS-only overrides in the browser and all Gecko web apps, including custom slots.
- Web App Creator custom slots share the browser URL normalization and use WebAppEngine insecure-connection handling for local/self-signed sites.
- Browser: removed the obsolete download confirmation dialog; direct downloads no longer overwrite canceled jobs and now report ETA correctly.
- Browser: URL normalization accepts trailing `/ ? #`, bookmark add/remove guards empty/NTP states, and find-in-page shows “No matches”.
- Browser: image long-press can open in a new tab and downloads go through the in-app download queue (blocked in private tabs); site-permission sheet gained “Reset this site”.

## Version 2026‑12‑13
- **Back‑button removal**: Video Downloader and OCR top bars no longer display an on‑screen back button; the UI relies solely on the system back gesture.
- **Glassmorphism**: `FloatingTopBar` now respects `viewModel.useGlassmorphism.value` on Video Downloader, OCR, and other immersive screens.
- **Settings search UI**: Search bar moved to the Settings top‑bar as an icon; clicking the icon toggles visibility of the `AppSearchField`. Section‑jump chips remain unchanged.
- **Hard‑coded color replacements**: All `Color(0xFF…)` in ContactsScreen and CallHistoryScreen replaced with `MaterialTheme.colorScheme.primary/secondary/tertiary/error` and appropriate `onPrimary/onSecondary/onTertiary` roles.
- **Search‑clear target**: Fixed to 48 dp in `DesignSystem.kt:433‑455`.
- **Launcher preferences**: System Tools page state and `launcherShowSystemPage` removed from `MainViewModel` and `LauncherSettingsScreen`.
- **README & AGENTS updates**: stale “Retro Games” section removed from README; AGENTS.md claims updated to reflect current architecture.
- **Documentation**: New `/docs/` folder created with `quick-start.md`, `developer-guide.md`, `contributing.md`, `ui-design-specs.md`, `api-reference.md`, and `release-notes.md`; `THIRD_PARTY_NOTICES.md` moved into `docs/`.

## Version 2026‑10‑27 (performance profile)
- Reduced idle RAM/CPU via gated contact subscription, stale‑while‑revalidate media index, lifecycle‑aware tickers, and bounded folder‑stats walks.
- Removed `WorkManager` for temp cleanup; `TempCleanup.runIfDue(context, 24h)` runs on `MainActivity.onResume`.
- Launcher slideshow wallpaper: mode switch, interval config, shuffle, up‑to‑20 images; decoded once and cached across pages.

## Version 2026‑10‑23 (launcher overhaul)
- Bottom dock permanently removed; every dock destination now a Home grid tile.
- `mainScreen`/`phoneTab` now switched only by `launchById` (Home tiles) and Phone sub‑pager.
- Launcher grid/list layout controls, clock/date header, search, section headers, recent/favourite/pinned shelves.
- “Show bottom dock” toggle deleted; `show_dock`/`launcherShowDock` removed.
- Launcher background: wallpaper + opacity + dim scrim; decoded once in `LauncherPager` and passed to all pages.
- Wallpaper modes: static (`launcher_wallpaper`) and slideshow (`launcher_wallpaper_paths`, `launcher_slideshow_interval`, `launcher_slideshow_shuffle`).
- Reset launcher defaults rewrites all prefs and clears wallpaper.
- Launcher search: matches title + description + keywords; auto‑focuses field; hides keyboard on tile tap.
- Tiles render 2‑line labels; swatch+icon scale by `launcherTileSize`.
- `launcher_show_labels` can hide grid‑tile/shelf names; list rows always show title + description.
- Tile taps go through `MainActivity.launchById(id)`; phone/contacts/messages → `showPhone`, settings/terminal/launchersettings → `immersiveAppId`, web‑app ids → Gecko activities, everything else → `immersiveAppId = id`.
- Dock badges removed; missed‑call/unread‑SMS counts now surface as summary chips on the launcher.
- Recent row shown only when search query is blank and non‑empty; tiles pinned=false.
- Pinned‑app ids persisted as CSV in `launcher_pinned`; unknown ids ignored on render.
- `resetLauncherDefaults()` also clears `launcher_recent`.

## Version 2026‑10‑16 (Bible/Recycle‑bin swap)
- Bible moved from Apps Hub to Tools tab; Nyimbo added after Bible in Tools.
- Recycle bin left Tools tab for Apps Hub; now a launcher tile (`immersiveAppId = "trash"`).

## Version 2026‑10‑12 (Terminal settings)
- Terminal settings dialog (font size, zoom, theme, bell vibration) opened from ⋮ menu; no longer on Settings screen.

## Version 2026‑10‑06 (immersive fullscreen decisions)
- Video fullscreen immersive restored via `shouldBeImmersive` + `SystemBarsImmersiveUtility`.
- Camera and Bible remain edge‑to‑edge (no immersive) – they self‑inset their chrome.
- Gallery grid keeps normal `innerPadding`; only the full‑screen viewer escapes it.
- Video player gains `.statusBarsPadding()` / `.navigationBarsPadding()` because it is outside any Scaffold.
- FloatingTopBar used for gallery folder header, image viewer bars, and now‑playing card.
- DUAL mode removed from Camera entirely.

## Version 2026‑09 (Compose BOM & Material 3 1.4)
- Compose BOM `2026.09.00` forces `compileSdk 37`; `minSdk` 26, `targetSdk` 36 unchanged.
- Material 3 1.4 introduces 48 color roles, 3 extra shape roles, `MotionScheme` internal (not usable from app code), `Shapes` roles `largeIncreased`/`extraLargeIncreased`/`extraExtraLarge`.
- All hard‑coded literals mapped to existing tokens where possible; zero‑visual‑change sweep performed (`tools/sweep_shapes.py`).

## Earlier versions (summary)
- **2026‑08**: APK Sandbox overhauled – shared folders, SAF bridge, per‑user GMS, exit‑overlay, hide‑root, disable‑Flag Secure, request‑install‑package.
- **2026‑07**: Floating Assistant revamp – quick/media/notes/SMS tabs, inline recorder, collapsed bubble, idle‑fade, size/opacity presets.
- **2026‑06**: Bluetooth HID (mouse/keyboard) added; BT Mouse & Keyboard tool.
- **2026‑05**: Screen Recorder with system audio, pause/resume, duration auto‑stop, MP4 mux.
- **2026‑04**: GeckoView 153 web‑app isolation, per‑process keep‑alive services, cookie export via bundled extension.
- **2026‑03**: APK Sandbox dark‑mode enforcement at Bcore level; sandbox UI reorganised.
- **2026‑02**: File‑manager navigation history (back/forward trail), folder stats with size/count, recycle‑bin quota enforcement.
- **2026‑01**: Camera AI CAM / Portrait / Pro / Video modes; beauty built‑in; portrait blur via ML Kit; default aspect FULL (4:3); HDR off by default.

*For a complete historic changelog, see the git log (`git log --oneline -50`).*