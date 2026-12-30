# Porting Apps Into NJ-Dialer

Repeatable checklist for porting an Android app into NJ-Dialer as an in-app, launcher-openable module while keeping the ported app's own UI/theme intact.

Use this as the default playbook. Copy the checklist, fill in app-specific decisions, then execute in order.

## Non-negotiables

- Keep the ported app UI/theme/layout as-is (do not restyle to NJ-Dialer).
- Put source under `ports/<app>/` and keep upstream license files/notices.
- Launch from NJ-Dialer launcher (`AppCatalog` + `MainActivity.launchById(...)`; use an immersive route only when the port is a Compose screen hosted by MainActivity).
- Neutralize conflicts (launcher icon/intent, authorities, duplicate native libs, app class, DI/framework assumptions, permission collisions).
- Prefer the smallest host-side glue possible.
- No Gradle wrapper in this repo. Use system `gradle`.
- APK is arm64-only (`abiFilters += arm64-v8a`) and debug APK is already large; avoid adding unnecessary ABIs/modules.
- Do not "fix" unrelated NJ-Dialer build constraints (see `AGENTS.md`).

## 0. Pick the integration shape

Choose before editing:

| Shape | Use when | Notes |
|---|---|---|
| **A. Library modules in host build (default)** | Full app can run as activities/services inside NJ-Dialer process/build | Include selected modules from `ports/<app>` in root Gradle, add `implementation(project(":..."))` to `:app`. Preferred. |
| **B. Separate APK/process** | Hard isolation required | Higher cost (intents, permissions, shared state, install/update). Avoid unless needed. |

Rules:
- Do **not** include the port's standalone `:app` application module when it owns `@HiltAndroidApp`, custom `Application` startup incompatible with NJ-Dialer, or app-level packaging that conflicts. Import library/feature modules and bootstrap from host instead.
- Keep TV/wear/auto/donation/remote/demo modules out unless required.

**mpvEx (A, in progress):** imported `ports/mpv/app` as library module `:mpvex`; neutralized launcher manifest and bootstrapped Koin from host.

## 1. Copy source and preserve license

```bash
mkdir -p ports
cp -a /path/to/source ports/<app>
```

Checklist:
- Keep `LICENSE`, `COPYING`, `NOTICE`, and third-party license files.
- Record license in `docs/THIRD_PARTY_NOTICES.md`.
- Do not copy build outputs (`build/`, `.gradle/`) unless needed.

## 2. Preflight audit (required)

Inspect before wiring Gradle:

```bash
find ports/<app> -maxdepth 4 -name 'build.gradle*' -o -name 'AndroidManifest.xml' -o -name '*.toml'
rg -n "LAUNCHER|MAIN|android:authorities|FileProvider|@HiltAndroidApp|@AndroidEntryPoint|startKoin|Koin|Application\(|BuildConfig\.|VERSION_NAME|APPLICATION_ID" ports/<app>
rg -n "package=|namespace|applicationId|minSdk|compileSdk|targetSdk|ndk|abiFilters" ports/<app>
```

Identify:
- Modules/dependency graph and which module is the real entry UI.
- Entry activities/services/providers/receivers and exported intents.
- `Application` class/init requirements (DI, logging, DB, migrations, native libs).
- DI framework (Hilt/Koin/manual). Host has no Hilt.
- Native libs (`.so`), JNI packaging, `libc++_shared.so` conflicts.
- Build-logic/convention plugins / included builds.
- SDK/NDK/Java/Kotlin/AGP assumptions.
- BuildConfig fields referenced by code (`VERSION_NAME`, `APPLICATION_ID`, git fields, feature flags).
- Permission/storage assumptions (All Files access, media permissions, foreground services).
- Compose/Material APIs used (Material3 expressive/alpha APIs can require newer libs).
- License/notice obligations.

## 3. Wire modules into root Gradle

### `settings.gradle.kts`

Map only needed modules:

```kotlin
include(":myapp")
project(":myapp").projectDir = file("ports/myapp/app")
```

Do not `includeBuild(...)` the port's build-logic unless it is proven compatible with this repo's Gradle/AGP.

### `build.gradle.kts` (root)

Add any `rootProject.extra` values the port expects.

Align JVM/Kotlin targets for imported Android modules, but **exclude modules that need a different toolchain**:

```kotlin
subprojects {
  if (name == "mpvex") return@subprojects // example: module uses Java/Kotlin 17
  // existing Java 11 / Kotlin 11 alignment...
}
```

If the port needs Java 17, set it in that module's own `compileOptions`/`kotlin { compilerOptions { jvmTarget = JVM_17 } }`.

### `gradle/libs.versions.toml`

- Add missing aliases only when needed.
- **Dedupe keys** (duplicate TOML keys break script compilation).
- Prefer direct dependency coordinates in a vendored module build when root catalog does not contain the port's aliases/plugins.

## 4. Convert/adapt vendored module build scripts

Common fixes for standalone projects imported into this repo:

- Replace custom convention plugins with direct plugins.
- For library import, change `com.android.application` -> `com.android.library`; remove `applicationId`/versionCode/versionName splits as needed.
- Add `namespace`/`compileSdk`/`minSdk` as required.
- Keep `minSdk` compatible with host baseline (26) unless module truly requires higher.
- Replace unavailable project refs with local modules or published Maven deps.
- Use `findProperty(...) ?: default` for missing Gradle properties.
- Replace `getByName("debug"/"dev")` with `maybeCreate(...)` when build types differ.
- If port uses data binding/kapt under this repo's AGP setup, keep legacy Kotlin plugin wiring compatible (`android.builtInKotlin=false`, `android.newDsl=false`, `android.nonTransitiveRClass=false` in `gradle.properties` when required).
- If module uses plugins not present in root (`kotlinx-serialization`, `aboutlibraries`, room plugin alias), switch to root-available plugin ids/aliases or remove nonessential plugin usage.
- Add required `buildConfigField`s for values code expects (`VERSION_NAME`, `APPLICATION_ID`, feature flags, git SHA/count).

## 5. Neutralize manifest/resource conflicts

Do not let the port take over the host app.

Checklist:
- Remove `MAIN`/`LAUNCHER` intent filters from port activities.
- Remove app icon/label/roundIcon/theme/app name from port application manifest when using library import.
- Remove/neutralize port `Application` class in manifest if host bootstraps it.
- Set launcher/entry activities `android:exported="false"` unless external launch is required.
- Remove/limit VIEW/SEND/intent filters that would intercept host intents unless intentionally supported.
- Resolve `FileProvider` authority collisions (host authority wins, or give port unique authority). Patch hardcoded `${packageName}.provider` references.
- Resolve permission merge conflicts (common: `WRITE_EXTERNAL_STORAGE` `maxSdkVersion` differs) with host-side `tools:replace="android:maxSdkVersion"` / `tools:replace="android:..."` as appropriate.
- Avoid adding privileged/system permissions accidentally.
- For native libs: `packaging { jniLibs { pickFirsts += listOf("**/libc++_shared.so") } }` in `app/build.gradle.kts` when needed.

Examples:
- Remove launcher/leanback/shortcut intents from port entry activities; set non-exported unless needed.
- Keep host `${applicationId}.fileprovider` authority stable; use `tools:replace` or a unique port authority and patch hardcoded references.
- Remove/neutralize exported VIEW/SEND intent filters that would hijack host/file handling.

### Android resource (`res/`) collisions — required

`android.nonTransitiveRClass=false` (required by vendored ports) also means R fields are non-transitive, **and resource merging itself is non-namespaced**: all modules and AAR dependencies merge by `(resource type, base name)`. Duplicate names do **not** fail the build — the higher-priority source silently wins and the losing module's `R.layout.foo` points at someone else's XML. Names like `activity_main`, `fragment_main`, `dialog_progress`, `ic_search`, `ic_launcher`, `ic_add`, `ic_share`, `app_name`, `ok`, `cancel`, `search`, `file_paths` collide very easily between two ports.

- **Prefix every port's colliding base resource names with `<port>_` before merging into host.** Check layouts, drawables, mipmaps, xml, strings (and menus/anim/etc.), plus library AAR resources (`merger.xml` `<dataSet>` includes external AAR sources).
- **How to find collisions:** list `res/<type>/<basename>` (and `<values>` entry names per type) across all non-`$Generated` `<dataSet><source path>` roots in host `app/build/intermediates/incremental/debug/mergeDebugResources/merger.xml` (rebuild/merge first) and report any key claimed by both the port's config and another config. Re-run after renaming; expected leftovers are only explicit `tools:override="true"` upstream overrides.
- **Rename base files AND references:**
  - Rename files (`res/layout/activity_main.xml` -> `res/layout/zipxtract_activity_main.xml`, all densities for drawables/mipmaps). Update `@type/name` in XML/manifest and `R.type.name` in code. Only rename `<string name="...">` for string collisions — do not regex-replace `name="ok"` across `<plurals>`/`<string-array>`/`<attr>` blindly.
  - Regex guard `(?<![\w.])R\.<type>\.<name>\b` protects `android.R` and foreign `pkg.R`, **but also skips** `com.myco.R.string.ok` (dot before `R`). Grep `com.<portpackage>.R.` explicitly afterwards and fix those manually.
  - Check `getIdentifier("name", "type", ...)` callers and `com.<portpackage>.R` / raw resource name lookups.
  - **Layout file rename renames the generated ViewBinding class.** E.g. `activity_main.xml` -> `zipxtract_activity_main.xml` changes `ActivityMainBinding` to `ZipxtractActivityMainBinding` and `fragment_main.xml` renames `FragmentMainBinding`. Update all imports/usages (or keep class names aligned with the new layout names). Layouts inflated via `R.layout.x` (no ViewBinding) have no binding class to rename.
  - Leave explicit `tools:override="true"` overrides (like `abc_decor_view_status_guard`) alone unless you intend to change them.
- **Clear stale caches after resource renames, not just `assembleDebug`:** merged resources, R/symbol jars, generated ViewBinding stubs, and dex archives can serve stale references or drop classes while `assembleDebug` reports `BUILD SUCCESSFUL`. Delete:
  - Host: `app/build/.transforms` and `app/build/intermediates/{merged_res,packaged_res,merged_res_blame_folder,incremental,compile_and_runtime_r_class_jar,runtime_symbol_list,symbol_list_with_package_name,local_only_symbol_list,dex,project_dex_archive,sub_project_dex_archive,external_libs_dex_archive,external_libs_dex_archive_with_art_profile,external_file_lib_dex_archives,dex_archive_input_jar_hashes,dex_number_of_buckets_file}` (delete matching glob dirs with a script).
  - Port module `build/`: `.transforms`, `intermediates/.transforms`, `intermediates/merged_res`, `intermediates/compile_and_runtime_r_class_jar`, `intermediates/runtime_library_classes_dir`, `intermediates/javac`, `intermediates/java_res`, `kotlin`, `generated`.
  - **Preserve native libs caches** (`intermediates/merged_native_libs`, `intermediates/stripped_native_libs`, `intermediates/merged_jni_libs`, `intermediates/cxx` if present) so multi-megabyte AAR `.so` strip/extract and CMake builds aren't redone.
- **Verify in the APK, not just compile:**
  - `aapt2 dump xmltree --file res/layout/<port>_<name>.xml app/build/outputs/apk/debug/app-debug.apk` — confirm root view and widgets belong to the port, not another port.
  - `javap -c -p` on the port's binding class — confirm `inflate` loads `R$layout.<new_name>`.
  - `aapt2 dump resources` — confirm host `string/app_name` is still `"nj-dialer"` and port strings exist under prefixed names.
  - Dex completeness check — parse `L...;` definitions from every `classes*.dex` (`zipfile` + dex `class_defs` header parse) and assert 0 missing and 0 duplicate classes against every `.class` in `runtime_library_classes_dir`.

## 6. Host dependency + bootstrap

### Add dependency

In `app/build.gradle.kts`:

```kotlin
// or
implementation(project(":mpvex"))
coreLibraryDesugaring(libs.desugar.jdk.libs) // if needed
```

Enable desugaring when required:

```kotlin
compileOptions { isCoreLibraryDesugaringEnabled = true }
```

### Bootstrap port runtime

Create small host-owned bootstrap/init and call from `NjApp`:

- `app/src/main/java/com/example/util/<Port>Bootstrap.kt` or call port `App.start...()` method.
- Must be idempotent and safe across process/restarts.
- Do heavy init off main thread when possible.

Patterns:
- **No DI / manual:** initialize app context/factories/services needed by port.
- **Koin app:** add `startKoinIfNeeded(application)` in port `App` companion, call from `NjApp.onCreate()`; guard with `GlobalContext.getOrNull()`.
- **Hilt app:** do not import Hilt `Application` module into host; use library modules and manual bootstrap.

Example (mpvEx): `App.startKoinIfNeeded(this)` from `NjApp.onCreate()` (idempotent Koin guard).

## 7. Launcher wiring (NJ-Dialer)

### Catalog
Add `AppItem` in `app/src/main/java/com/example/ui/screens/apps/AppCatalog.kt`:

```kotlin
AppItem("myapp", "My App", AppIcons.PlayCircle, "Short description", "keywords", "Ported apps")
```

Use a dedicated section for ported apps when appropriate (`Ported apps`) and keep ordering deliberate.

### Icon/artwork
- Add drawable in `app/src/main/res/drawable-nodpi/` (or appropriate density).
- Map in `app/src/main/java/com/example/ui/screens/apps/AppArtwork.kt`.
- Use `fullBleedLogo` for true app icons when needed.

### Launch
Handle id in `MainActivity.launchById(...)`:

```kotlin
"myapp" -> {
    val app = context.applicationContext as android.app.Application
    MyBootstrap.init(app)
    context.startActivity(Intent(context, Class.forName("com.example.ported.MainActivity"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
```

Rules:
- Use `FLAG_ACTIVITY_NEW_TASK` for non-Activity context safety.
- Gate on permissions if the port cannot function without them (e.g. All Files Access for full media scan): show host prompt/toast and return.
- Wrap launch in `runCatching` and show a short Toast on failure.
- If module class is not directly visible/references are awkward, `Class.forName(...)` is acceptable for launch-only glue.

## 8. Build and fix in this order

```bash
gradle :app:assembleDebug
# faster iteration:
gradle :mpvex:compileDebugKotlin --console=plain
gradle :app:compileDebugKotlin --console=plain
```

Use `--no-configuration-cache` only when cache is stale/misleading.

### Troubleshooting matrix

| Symptom | Likely cause | Fix |
|---|---|---|
| Plugin not found / convention plugin missing | Port uses build-logic not included | Remove `includeBuild`; apply direct plugins |
| Duplicate TOML key | Added alias already exists | Deduplicate `gradle/libs.versions.toml` |
| `compileDebugKotlin` missing for app/module | AGP built-in Kotlin off but Kotlin Android plugin not applied | Apply `org.jetbrains.kotlin.android` (repo AGP9 setup) |
| kapt/databinding/BR errors | Data binding not wired / AGP9 mode mismatch | Enable kapt/dataBinding and use repo AGP9 legacy-Kotlin constraints where required |
| Manifest merger authority conflict | Duplicate `FileProvider` authority | Host provider wins with `tools:replace` or unique authority; patch hardcoded authority strings |
| Manifest merger permission maxSdkVersion conflict | Port and host declare different `maxSdkVersion` | Add `tools:replace="android:maxSdkVersion"` on host permission |
| Duplicate `libc++_shared.so` | Multiple native deps | `pickFirsts += "**/libc++_shared.so"` |
| JVM-target mismatch | Root forces Java 11 but module needs 17 | Exclude module from root override or set module toolchain |
| Unresolved `androidContext` / Koin startup | Wrong Koin imports/context | Use `startKoin { androidContext(application); modules(...) }` and idempotent guard |
| Unresolved `BuildConfig.VERSION_NAME/APPLICATION_ID` | Library/module fields missing | Add `buildConfigField`s or safe fallback |
| Material3 expressive/internal API errors | Module compiled against newer/alpha M3 than host | Pin compatible M3 version for module or replace unsupported APIs |
| OkHttp `body` nullability errors | OkHttp 5 API | Null-check `response.body` before use |
| Missing `R.raw.aboutlibraries` | aboutlibraries plugin/resource not generated | Remove plugin dependency/use static placeholder |
| App freeze/ANR after launch | Heavy startup/scan on main thread or missing storage permission | Move heavy init off main thread; gate on All Files/media permission; verify with logcat |
| Port intercepts file/web intents | Aggressive manifest intent filters | Remove/disable unrelated VIEW/SEND filters and exported entries |
| `IllegalStateException: You need to use a Theme.AppCompat theme` on launch | Host theme is not AppCompat but ported `AppCompatActivity`/Material components require one | Set port activity theme explicitly in manifest (`android:theme`) and/or before `super.onCreate()`; keep port's own theme, do not restyle to host |
| Duplicate classes / DEX merge conflict for same library | Port and host both package the same dependency | Use `compileOnly(...)` in the port module when host `:app` provides the runtime dependency; keep versions aligned |
| D8 `Invalid build configuration ... Record desugaring ... without a global-synthetics consumer` | Dependency jar contains Java `record` classes and D8/AGP desugaring path rejects them | Enable core library desugaring in both host and port module; if still failing, pin to a release whose jar has no records (verify with `jar tf <jar> | grep Record`) or upgrade AGP/D8 toolchain consistently |
| JitPack artifact resolves but jar is empty/manifest-only | Wrong coordinate/module name for that upstream (`NewPipeExtractor` published multiple artifact ids) | Inspect cached jar (`jar tf ...`) and Maven metadata; e.g. NewPipeExtractor uses `com.github.TeamNewPipe:NewPipeExtractor:vX.Y.Z` (and some versions also `...NewPipeExtractor:extractor:vX.Y.Z`); pick the coordinate that contains real classes |
| `NoSuchMethodError` / compile mismatch after extractor bump | Port source targets older extractor API | Check API delta with `javap -private -cp <jar> ...` before bumping; adapt source (e.g. NewPipeExtractor v0.27.2 changed `Description` to record and `PoTokenProvider` method set) |
| Port `Application` class crashes or fights host on startup | ACRA/ProcessPhoenix/uncaught-exception handler/static singleton assumes standalone app process | Add embedded init path (`ensureEmbedded(host)`), guard process-specific init, never replace host crash handler, make init idempotent, use host `applicationContext` |
| Fullscreen/video goes black or returns to host on rotation | Port activity missing `android:configChanges` for orientation/size changes; Android recreates activity and tears down player state | Add needed `android:configChanges` (e.g. `orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden`) to the port activity while keeping port UI/logic intact |
| Android 13+ notification/download issues in port | Missing `POST_NOTIFICATIONS` or foreground-service type/permission expectations | Keep required manifest permissions/service types; request runtime notification permission from host flow when needed |
| Port crashes on launch inside another app's layout/widget (e.g. `org.schabi.newpipe...` or unexpected `ToolbarSearchInputTheme`/`Resources.NotFoundException` under port theme) | Non-namespaced resource collision: generic `layout/activity_main` (or drawable/xml) shared between two ports, one port's XML silently wins | Rename port's colliding base resources with `<port>_` prefix (file + `R`/`@` refs + ViewBinding class names), fix qualified `pkg.R.*` refs, clear stale res/R/dex caches, verify merged APK layout with `aapt2 dump xmltree` |
| `ClassNotFoundException` (activity/binding/`FileAdapter`) on phone while `assembleDebug` succeeded | Stale incremental `.transforms`/`project_dex_archive`/module dex caches missing port classes | Delete host + port dex/`.transforms`/`runtime_library_classes_dir` caches and rebuild `--no-configuration-cache`; verify every port `runtime_library_classes_dir` `.class` is in APK dex |
| `Resources$NotFoundException` on `string`/`xml`/`drawable` right after porting | Renamed `R` entry missed in XML/fully-qualified `pkg.R` reference, or stale `merged_res` cache | Fix remaining `@type/old_name` / `pkg.R.type.old_name` refs and clear `merged_res`/`packaged_res` caches |

## 9. Runtime smoke checklist

- Debug APK installs (`app/build/outputs/apk/debug/app-debug.apk`).
- Ported app appears in launcher section with correct icon/label.
- Tap launches ported UI (no host restyle).
- Back navigation returns to NJ-Dialer cleanly.
- Required permissions are requested/gated sensibly.
- Media/file access works (or clear error shown).
- No host launcher/icon regression.
- No manifest merge side effects (FileProvider, share/open intents).
- No crashes from missing init/DI.
- Check logcat for ANR/fatal:

```bash
adb logcat -d | rg "FATAL EXCEPTION|ANR in|AndroidRuntime|${PACKAGE}|<port package>"
```

## 10. Docs/licensing checklist

When port is accepted:
- Update `AGENTS.md` (modules/build constraints/architecture notes).
- Update `docs/developer-guide.md` (module/wiring/pitfalls).
- Update `README.md` and `docs/quick-start.md` (feature/size notes).
- Add release note in `docs/release-notes.md`.
- Add third-party notice/license attribution (`docs/THIRD_PARTY_NOTICES.md`) and keep upstream license files.
- Record port-specific caveats (permissions, storage, known crashes/ANRs, ABI limits).

## Reference (current port: mpvEx)

Key files:
- `ports/mpv/app/build.gradle.kts` - library module conversion, Java 17, deps.
- `ports/mpv/app/src/main/AndroidManifest.xml` - launcher/exported-intent neutralization.
- `settings.gradle.kts` / `build.gradle.kts` / `app/build.gradle.kts` - module wiring.
- `ports/mpv/app/src/main/java/app/marlboroadvance/mpvex/App.kt` - idempotent `startKoinIfNeeded(...)`.
- `app/src/main/java/com/example/NjApp.kt` - host bootstrap.
- `app/src/main/java/com/example/ui/screens/apps/AppCatalog.kt` / `AppArtwork.kt` - launcher tile/icon.
- `app/src/main/java/com/example/MainActivity.kt` - launch case (permission gate + reflective launch).

Port-specific lessons:
- Gate storage-heavy media ports on All Files Access before launch.
- Keep the port's crash/exception handler from replacing the host handler.
- Remove exported VIEW/SEND/provider entries that conflict with host behavior.
- If playback fails with a black screen then returns, catch startup/playback exceptions and log/toast instead of exiting process.
- `AdvancedPreferences.verboseLogging` defaults to `false` (`ports/mpv/app/src/main/java/app/marlboroadvance/mpvex/preferences/AdvancedPreferences.kt`); `MPVView.initOptions()` maps it to mpv `msg-level=all=v` (on) or `all=warn` (off).

## Reference (current port: NewPipe)

Key files:
- `ports/NewPipe/newpipe-port.md` - port-specific update/do-don't checklist (read first when updating).
- `ports/NewPipe/app/build.gradle.kts` - library-style module, Java/Kotlin 21, desugaring, extractor compileOnly.
- `ports/NewPipe/app/src/main/AndroidManifest.xml` - launcher/exported-intent neutralization, AppCompat theme.
- `ports/NewPipe/app/src/debug/java/org/schabi/newpipe/DebugLeakCanaryConfig.kt` - applies `allow_heap_dumping_key` (default `false`) to LeakCanary when present.
- `ports/NewPipe/app/src/main/java/org/schabi/newpipe/App.kt` - embedded init (`ensureEmbedded`), no host crash-handler takeover.
- `app/src/main/java/com/example/util/NewPipeBootstrap.kt` - host bootstrap + debug-only LeakCanary config hook.
- `app/src/main/java/com/example/MainActivity.kt` / `NjApp.kt` / `AppCatalog.kt` / `AppArtwork.kt` - launch/bootstrap/catalog/icon wiring.

Port-specific lessons:
- NewPipe's `MainActivity` is AppCompat-based; set `@style/OpeningTheme` in manifest.
- Use `compileOnly` for NewPipeExtractor in `:newpipe` when `:app` provides runtime to avoid duplicate DEX classes.
- Verify extractor coordinate points to a real jar (some JitPack coordinates were empty/manifest-only).
- NewPipeExtractor `v0.27.2` contains Java records and failed D8 on current AGP setup; `v0.26.5` worked.
- After extractor bumps, test YouTube play+download and one non-YouTube service.
- Keep LeakCanary heap dumping off by default in debug settings: `allow_heap_dumping_key` defaults to `false`; `NewPipeBootstrap` reflectively applies `DebugLeakCanaryConfig` when present.

## Reference (current port: OpenDocument Reader)

Key files:
- `ports/OpenDocument/app/build.gradle` - flattened Foss `com.android.library` conversion, Java 17, `compileSdk = 37`, `minSdk = 26`, `ndkVersion = '27.1.12297006'`, `consumerProguardFiles`.
- `ports/OpenDocument/app/src/main/AndroidManifest.xml` - exported-intent/launcher/catch-all neutralization, explicit `@style/MainTheme`.
- `ports/OpenDocument/app/src/main/java/app/opendocument/droid/background/CatchAllSetting.kt` - no-op catch-all setting.
- `ports/OpenDocument/app/src/main/java/app/opendocument/droid/background/OdrFileProvider.kt` - dedicated `androidx.core.content.FileProvider` subclass used as provider `android:name`.
- `settings.gradle.kts` / `build.gradle.kts` / `gradle/libs.versions.toml` / `app/build.gradle.kts` / `app/proguard-rules.pro` - module wiring; the vendored `:opendocument` port still resolves its own `odr-core-android` AAR internally (version `7.18.0`), while the host no longer keeps `app.opendocument.core.**` (removed with the host ODR core dependency).
- `app/src/main/java/com/example/MainActivity.kt` / `AppCatalog.kt` / `AppArtwork.kt` - explicit host launch, tile, icon.

Port-specific lessons:
- Flatten `main + src/noAds/java + src/noReview/java` and drop product flavors plus Play/ads/billing/review dependencies; keep `LINKS_ADS=false`, `ADVANCED_EDITING=true`, `ON_PLAY=false`.
- `WhatsNew.isDue` requires `ACTION_MAIN` with null data; launch explicitly without `ACTION_MAIN`/data to avoid the What's New prompt.
- Remove `android:supportsRtl="false"` and `network_security_config.xml` to avoid host manifest/resource merger clashes; `FileProvider` uses dedicated `app.opendocument.droid.background.OdrFileProvider` with `${applicationId}.provider` because manifest merger keys `<provider>` by `android:name` class, not `android:authorities` (distinct authorities alone caused open/create to fail).
- Keep `CatchAllSetting` disabled; do not add host file handoff or share-sheet VIEW filters.
- Remove the ODR "Support the app" / sponsor / trial-support rows in the Foss-equivalent build.
- Keep upstream MPL-2.0 license and version `7.18.0` notice in `docs/THIRD_PARTY_NOTICES.md`.

## Reference (current port: ZipXtract)

Key files:
- `ports/ZipXtract/app/build.gradle` - Groovy `com.android.library` + Kotlin Android conversion (Java 17, `compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`, `consumerProguardFiles`, `zstd-jni@aar` + `sevenzipjbinding` + `libarchive` AARs).
- `ports/ZipXtract/app/src/main/AndroidManifest.xml` - neutralized permissions/application attrs, `exported=false` activities with port themes `AppTheme`/`AppTheme.Transparent`.
- `ports/ZipXtract/app/src/main/java/com/wirelessalien/zipxtract/fragment/MainFragment.kt` (from `src/ps`), `ArchiveFragment.kt` - FileProvider patched to `requireContext().packageName + ".fileprovider"`.
- `app/src/main/java/com/example/MainActivity.kt` / `AppCatalog.kt` / `AppArtwork.kt` - launch case, tile, full-bleed icon (`ic_ported_zipxtract.png`).

Port-specific lessons:
- **Resource collision crash (2026-12-30):** `layout/activity_main` collided with NewPipe's `activity_main`, so ZipXtract inflated NewPipe's `FocusAwareDrawerLayout` and crashed in `NewPipeEditText`/`ToolbarSearchInputTheme` under `AppTheme`. Fixed by prefixing 29 ZipXtract resource base names with `zipxtract_` (layouts, drawables, mipmaps `ic_launcher*` except non-colliding `background`/`monochrome`, `xml` `backup_rules`/`data_extraction_rules`/`file_paths`, 22 strings) and renaming `ActivityMainBinding` -> `ZipxtractActivityMainBinding` and `FragmentMainBinding` -> `ZipxtractFragmentMainBinding`. Keep the `zipxtract_` prefix on new resources; if syncing upstream, re-check collisions rather than reintroducing bare `activity_main`/`ic_*`/`string` names.
- `FileProvider` authority must be `requireContext().packageName + ".fileprovider"` (host plain `androidx.core.content.FileProvider`), never `${BuildConfig.APPLICATION_ID}.provider` (`${applicationId}.provider` belongs to OpenDocument's distinct `OdrFileProvider` class).
- Manifest merger keys `<provider>` by `android:name` class, so ZipXtract uses the shared host `androidx.core.content.FileProvider` at `${applicationId}.fileprovider` with no provider entry in the port manifest.
- Launch via `Class.forName("com.wirelessalien.zipxtract.activity.MainActivity", false, context.classLoader)` + `FLAG_ACTIVITY_NEW_TASK`; log `simpleName: message` to tag `ZipXtractLaunch` and toast on failure.
- Icon tile uses full-square `drawable-nodpi/ic_ported_zipxtract.png` in `fullBleedLogos` (raw legacy `mipmap/ic_launcher.png` has transparent rounded corners).
- Upstream GPLv3 license file is `ports/ZipXtract/License` (capital `L`).
- Settings **About** and **Privacy Policy** entries were removed from `res/xml/preference.xml` and `SettingsFragment.kt` (2026-12-30), and unused `AboutFragment.kt`, `fragment_about.xml` and `ic_privacy_policy.xml` were deleted. `@string/privacy_policy` is kept for `layout_permission_request.xml` (`tv_privacy_policy` in `MainFragment.kt`); do not re-add the settings rows on upstream sync.
- User-facing **Share** button `btnShare` was removed (2026-12-30) from `bottom_sheet_option.xml` and `bottom_sheet_compressor_archive.xml` (`btnFileInfo` `layout_toEndOf` now `@id/btnOpenWith`), its click handlers removed from `MainFragment.kt` and `ArchiveFragment.kt` (and `btnShare` `View.GONE` line from `SevenZipFragment.kt`, plus `src/ps`/`src/foss` `MainFragment.kt` kept consistent), and unused `res/drawable/zipxtract_ic_share.xml` deleted; do not re-add it on upstream sync. Incoming shares (`OpenWithActivity` `ACTION_SEND`/`ACTION_SEND_MULTIPLE` handling and `key_shared_archive_action` setting) are separate and stay.
- **Open button + in-app media bridge (2026-12-30):** `btnOpenWith` keeps its ID (so ViewBinding and `SevenZipFragment` `View.GONE` logic stay valid) but its label is `@string/btn_open` ("Open") in `bottom_sheet_option.xml` and `bottom_sheet_compressor_archive.xml`. All `btnOpenWith` handlers (`src/main` `MainFragment.kt` ×2 and `ArchiveFragment.kt` ×1, plus non-compiled `src/ps`/`src/foss` `MainFragment.kt`) call `helper/OpenFileHelper.open(requireContext(), file, getMimeType(file.absolutePath))` then dismiss the bottom sheet. `OpenFileHelper` sends image/audio/video files straight to host `MainActivity` via explicit `com.example.OPEN_MEDIA` intent (`MEDIA_PATH`/`MEDIA_MIME` extras; literals duplicated in host `util/ExternalMediaOpen.kt` — keep both and their unit tests `OpenFileHelperTest`/`ExternalMediaOpenTest` in sync), falling back to `FileProvider` (`context.packageName + ".fileprovider"`) `ACTION_VIEW` chooser (`@string/zipxtract_open_with`) for non-media or failed launches. Because the explicit intent carries no `NEW_TASK`/`CLEAR_TOP` and host `MainActivity` is `singleTop`, media opens create a fresh host `MainActivity` directly above ZipXtract's `MainActivity` in ZipXtract's task; host `MainActivity` tracks `externalMediaSession` (`rememberSaveable`, set true when the bridge request is consumed) and routes Back (`ImageViewerScreen`/`VideoPlayerScreen` `onBack` plus `closeImmersive()`, which covers audio Back and image-editor close) to `closeExternalMediaSession()`, which resets session/media state, clears persisted last-screen/last-app/media-file restore prefs, and calls `finish()` so Back (and on-screen close) returns straight to ZipXtract with its state intact instead of landing on NJ-Dialer's Home launcher. Normal internal NJ-Dialer media opens (`externalMediaSession == false`) keep their previous Back destinations. Do not restore `btnOpenWith` `ACTION_VIEW`-only behavior or the old `"${BuildConfig.APPLICATION_ID}.provider"` authority on upstream syncs.

## Final pre-PR checklist

- [ ] Source copied under `ports/<app>/` with license files.
- [ ] Only required modules included.
- [ ] Manifest conflicts neutralized.
- [ ] `res/` base-name collisions checked across host + all ports + AARs; colliding port names prefixed and merged APK XML verified.
- [ ] Host bootstrap added and idempotent.
- [ ] Launcher entry/icon/launch route added.
- [ ] `gradle :app:compileDebugKotlin` passes.
- [ ] `gradle :app:assembleDebug` passes and APK dex verified to contain every port class (0 missing, 0 duplicates).
- [ ] Device smoke test done.
- [ ] Docs + third-party notices updated.
