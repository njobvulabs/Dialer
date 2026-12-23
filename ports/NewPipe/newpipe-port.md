# NewPipe Port (NJ-Dialer)

This folder contains the vendored NewPipe source used by NJ-Dialer as an in-app, launcher-openable port.

Goal: keep NewPipe's own UI/theme/behavior intact, while making it safe to run inside NJ-Dialer.

## What is wired

- Gradle module: `:newpipe` -> `ports/NewPipe/app` (`settings.gradle.kts`).
- Host dependency: `implementation(project(":newpipe"))` in `app/build.gradle.kts`.
- Launcher entry: `AppCatalog.PORTED_APPS` item `newpipe` ("NewPipe") in `app/src/main/java/com/example/ui/screens/apps/AppCatalog.kt`.
- Launcher icon/artwork: `app/src/main/res/drawable-nodpi/ic_ported_newpipe.png`, mapped in `app/src/main/java/com/example/ui/screens/apps/AppArtwork.kt` (`fullBleedLogo`).
- Launch path: `MainActivity.launchById("newpipe")` calls `NewPipeBootstrap.ensure(app)` then starts `org.schabi.newpipe.MainActivity` with `FLAG_ACTIVITY_NEW_TASK` (`Class.forName` used for launch glue).
- Host bootstrap: `app/src/main/java/com/example/util/NewPipeBootstrap.kt` -> `org.schabi.newpipe.App.ensureEmbedded(app)`; called from `NjApp.onCreate()` (idempotent, wrapped in `runCatching`).
- Extractor dependency (runtime, host): `com.github.TeamNewPipe:NewPipeExtractor:v0.26.5` in `app/build.gradle.kts`.
- Extractor dependency (compileOnly, port module): same coordinate/version in `ports/NewPipe/app/build.gradle.kts` to avoid duplicate classes in merged DEX.

## Files changed for embedding (high-value)

When updating from upstream NewPipe, re-check these first:

- `ports/NewPipe/app/build.gradle.kts`
  - Converted to Android library-style integration for host build (no standalone app assumptions).
  - `namespace = "org.schabi.newpipe"`, Java/Kotlin 21 toolchain, desugaring enabled.
  - `buildConfigField`s for `APPLICATION_ID`/`VERSION_NAME`/`VERSION_CODE` (NewPipe code expects them).
  - `compileOnly("com.github.TeamNewPipe:NewPipeExtractor:vX.Y.Z")` (host provides runtime).
  - Keep `coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")`.
- `ports/NewPipe/app/src/main/AndroidManifest.xml`
  - No launcher intent filters. `MainActivity` is `android:exported="false"`.
  - MainActivity theme set explicitly to `@style/OpeningTheme` (AppCompat/MaterialComponents required).
  - Removed conflicting exported intents/app-entry behavior not needed for embedded launch.
  - Kept required services/receivers/permissions for NewPipe playback/download features.
  - `WRITE_EXTERNAL_STORAGE` uses `tools:replace="android:maxSdkVersion"` to resolve manifest merge conflict.
- `ports/NewPipe/app/src/main/java/org/schabi/newpipe/App.kt`
  - Added embedded mode (`embeddedMode`, `hostApp`, `appContext`, `initialized` guards).
  - Added `ensureEmbedded(host)` / `initEmbedded(host)` / shared `initApp(context)`.
  - Avoids replacing host crash handler in embedded mode.
  - Guards process-specific init (`isPhoenixProcess`) to non-embedded mode.
  - Uses host `applicationContext` for settings/downloader/notification/image-loader init.
  - Reports RxJava undeliverable critical errors via Log in embedded mode (does not kill host process).
- `app/src/main/java/com/example/util/NewPipeBootstrap.kt`
  - Small idempotent host-owned bootstrap.
- `app/src/main/java/com/example/NjApp.kt`
  - Calls `NewPipeBootstrap.ensure(this)` after `CrashLog.install()`.

## Do / Don't

### Do

- Keep NewPipe UI/theme/layout unchanged.
- Keep NewPipe source under `ports/NewPipe/` and keep `ports/NewPipe/LICENSE`.
- Use host `gradle` (no wrapper in this repo).
- Keep `:newpipe` out of root Java 11/Kotlin 11 forcing (root `build.gradle.kts` excludes `mpvex` and `newpipe`).
- Keep desugaring enabled in both `:app` and `:newpipe`.
- Make initialization idempotent; NewPipe may be launched after process/activity recreation.
- Use host app context for embedded init.
- Keep MainActivity theme AppCompat-compatible (`@style/OpeningTheme` or another NewPipe AppCompat theme).
- Verify NewPipeExtractor jar actually contains classes before trusting the coordinate.
- Test both YouTube and a non-YouTube service (e.g. SoundCloud/PeerTube/media.ccc.de) after extractor bumps.

### Don't

- Don't make NewPipe the launcher app or add MAIN/LAUNCHER intents.
- Don't let NewPipe `Application` replace NJ-Dialer crash handling/process behavior.
- Don't remove NJ-Dialer host constraints (`arm64-v8a` only, no wrapper, no secrets, etc.).
- Don't package extractor twice with mismatched versions (host runtime + port compileOnly must match).
- Don't bump NewPipeExtractor blindly; check API and bytecode compatibility first.
- Don't use the broken/empty JitPack coordinates we observed:
  - `com.github.TeamNewPipe.NewPipeExtractor:NewPipeExtractor:v0.24.6` (cached jar manifest-only / 2 entries)
  - `com.github.TeamNewPipe.NewPipeExtractor:NewPipeExtractor:v0.24.8` (cached jar manifest-only / 2 entries)
- Don't switch to `com.github.TeamNewPipe:NewPipeExtractor:v0.27.2` on this current AGP/D8 setup without solving record desugaring first (build failed with: `Invalid build configuration. Attempt to create a global synthetic for 'Record desugaring' without a global-synthetics consumer.`).
- Don't omit `android:configChanges` on NewPipe `MainActivity`; fullscreen/orientation changes can recreate the activity and break playback (black video / return to host).

## Known issues we hit (and fixes)

### 1) Launch crash: `IllegalStateException: You need to use a Theme.AppCompat theme`

Cause: NewPipe `MainActivity` extends `AppCompatActivity` but was launched under a non-AppCompat host context/theme path.

Fix:
- Set `android:theme="@style/OpeningTheme"` on NewPipe `MainActivity` in `ports/NewPipe/app/src/main/AndroidManifest.xml`.
- Keep embedded init safe (`ensureEmbedded`) before launch.

### 2) D8/build failures around Java 8+/desugaring and records

Symptoms seen during porting:
- D8 errors requiring core library desugaring.
- D8 `UnsupportedOperationException` related to record desugaring / missing globals in some attempts.

Fixes:
- Enable core library desugaring in host and port:
  - `app/build.gradle.kts`: `isCoreLibraryDesugaringEnabled = true` + `coreLibraryDesugaring(libs.desugar.jdk.libs)`
  - `ports/NewPipe/app/build.gradle.kts`: `isCoreLibraryDesugaringEnabled = true` + `coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")`
- Rewrite NewPipe Java `record` usages to plain classes:
  - `ports/NewPipe/app/src/main/java/org/schabi/newpipe/util/text/TimestampExtractor.java` (`TimestampMatchDTO`)
  - `ports/NewPipe/app/src/main/java/org/schabi/newpipe/player/helper/PlayerHelper.java` (`Formatters`)
- Keep `android.useFullClasspathForDexingTransform=true` in `gradle.properties` (present in this repo; helpful for dexing/desugaring stability).

### 3) Wrong NewPipeExtractor coordinate/artifact was empty

Cause: JitPack has multiple artifact ids/naming patterns; some resolved jars were manifest-only.

Fix:
- Verify jar contents before using:
  - `jar tf ~/.gradle/caches/.../NewPipeExtractor-<ver>.jar | head`
- Working coordinate used: `com.github.TeamNewPipe:NewPipeExtractor:v0.26.5`.
- Also valid for older real jar in cache: `com.github.TeamNewPipe.NewPipeExtractor:extractor:v0.24.6` (but old YouTube extraction behavior may be broken).

### 4) YouTube playback/download failed on extractor v0.24.8

Observed runtime error (focused log): `ContentNotAvailableException: Got error: "The page needs to be reloaded."` from `YoutubeStreamExtractor.checkPlayabilityStatus/fetchHtml5Client/onFetchPage`.

Status/fix:
- Bumped to `v0.26.5` (real jar, no Java records) and rebuilt. User confirmed NewPipe now works (Trending/search/play/download).
- `v0.27.2` looked promising API-wise but its jar contains Java records and failed D8 in this project.

### 5) Fullscreen playback went black then returned to host

Observed symptom (user report): tapping fullscreen during playback played audio but showed a black screen, then after a few seconds the app closed and returned to the NJ-Dialer launcher.

Likely cause:
- NewPipe `MainActivity` had no `android:configChanges` in the port manifest. Fullscreen/rotation handling can trigger an Activity configuration change; without config-change handling Android recreates the Activity, which can tear down the player fragment/surface state.

Fix:
- Added `android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden"` to `.MainActivity` in `ports/NewPipe/app/src/main/AndroidManifest.xml`.
- Keep NewPipe's own fullscreen/orientation logic intact; no host UI/theme patching.

## NewPipeExtractor bump checklist (important)

Before changing version:

1. Confirm coordinate resolves to a real jar:
   - `curl -s https://jitpack.io/com/github/TeamNewPipe/NewPipeExtractor/extractor/maven-metadata.xml`
   - download/inspect jar with `jar tf`.
2. Check for Java records:
   - `javap -private -cp <jar> org.schabi.newpipe.extractor.stream.Description | head`
   - If it's a `record` and D8 fails, prefer a non-record release or upgrade toolchain.
3. Check API delta against port code:
   - `PoTokenProvider` (method count/names changed across versions)
   - `Description` API (`getContent()/getType()` class vs `content()/type()` record)
4. Update both:
   - `app/build.gradle.kts` (runtime)
   - `ports/NewPipe/app/build.gradle.kts` (compileOnly)
5. Rebuild:
   - `gradle :newpipe:compileDebugKotlin --console=plain`
   - `gradle :app:assembleDebug --console=plain`
6. Smoke test on device:
   - Launch NewPipe from Home
   - YouTube Trending/search opens
   - YouTube playback works
   - YouTube download works
   - One non-YouTube service works (SoundCloud/PeerTube/media.ccc.de)

## API adaptation notes (when bumping extractor)

### v0.24.8 / v0.26.5 style (current compatible)
- `PoTokenProvider` has 4 methods: `getWebClientPoToken`, `getWebEmbedClientPoToken`, `getAndroidClientPoToken`, `getIosClientPoToken`.
- `Description` is a class with `getContent()`, `getType()`, constants like `Description.PLAIN_TEXT`.

### v0.27.2+ style (record-era, verify D8 first)
- `PoTokenProvider` may only expose `getWebClientPoToken(String)`.
- `Description` may be a Java `record` (`content()`, `type()`, `Description.Type.HTML/MARKDOWN/PLAIN_TEXT`).
- If adopting this API, update:
  - `ports/NewPipe/app/src/main/java/org/schabi/newpipe/util/potoken/PoTokenProviderImpl.kt`
  - `ports/NewPipe/app/src/main/java/org/schabi/newpipe/util/text/TextLinkifier.java`
  - `ports/NewPipe/app/src/main/java/org/schabi/newpipe/fragments/list/channel/ChannelAboutFragment.java`

## Update workflow (syncing upstream NewPipe source)

1. Copy/update source under `ports/NewPipe/` (keep `LICENSE`).
2. Re-apply/verify host-integration patches listed above (manifest, App.kt, build.gradle.kts, removed launcher intents).
3. Keep module wiring in root `settings.gradle.kts`, root `build.gradle.kts` (exclude `newpipe` from Java11/Kotlin11 forcing), and `app/build.gradle.kts`.
4. Rebuild incrementally:
   - `gradle :newpipe:compileDebugKotlin --console=plain`
   - `gradle :app:assembleDebug --console=plain`
5. If build fails, classify first: manifest merge / theme / desugaring-D8 / dependency coordinate / extractor API / duplicate classes.
6. Install debug APK and smoke test (YouTube + one non-YouTube + download + back navigation to NJ-Dialer).

## Runtime smoke checklist

- NewPipe tile appears in launcher (Ported apps).
- NewPipe opens without AppCompat theme crash.
- Back returns to NJ-Dialer.
- Trending/search loads.
- YouTube video plays.
- YouTube download works.
- Non-YouTube source plays/downloads (regression check).
- No host crash-handler takeover / no NJ-Dialer launcher regression.
