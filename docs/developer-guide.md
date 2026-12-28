# Developer Guide

## Build system
- **No `gradlew` wrapper** – use the system Gradle installation.
- **Default Gradle version**: `9.7` (see `gradle.properties` and `settings.gradle.kst`).
- **Common build commands** (run from the project root):
  ```bash
  # Assemble a debug APK (offline, fast)
  gradle :app:assembleDebug --offline

  # Run unit tests (offline)
  gradle :app:testDebugUnitTest --offline

  # Run lint (offline, no configuration cache)
  gradle :app:lintDebug --offline --no-configuration-cache

  # If the system Gradle is broken, use the full distribution:
  /home/njobvu/gradle-9.7.0-full/bin/gradle :app:assembleDebug
  ```
- **Debug APK location**: `app/build/outputs/apk/debug/app-debug.apk` (arm64‑v8a only).

## Modules
| Module | Purpose |
|--------|---------|
| `:app` | Main UI (Jetpack Compose, Kotlin). Depends on all other modules. |
| `:Bcore` | BlackBox vendor module (sandboxing, native code). |
| `:black-reflection` | Reflection vendor module. |
| `:compiler` | Compiler‑related module. |
| `:terminal-emulator` / `:terminal-view` | Linux terminal via PRoot. |
| `:mpvex` | Vendored mpvEx player module (`ports/mpv/app`), launched by NJ-Dialer. |
| `:newpipe` | Vendored NewPipe module (`ports/NewPipe/app`), launched by NJ-Dialer. |
| `:opendocument` | Vendored OpenDocument Reader module (`ports/OpenDocument/app`, `app.opendocument.droid`), Foss-equivalent library launched by NJ-Dialer. |

## Dependency management
- **BOM (Bill of Materials)**: `libs.versions.toml` defines `composeBom = "2026.09.00"`, `kotlin = "2.2.10"`, `geckoview = "153.0.20260810162159"`, etc.
- **Important**: Keep `implementation(platform(libs.firebase.bom))` even though Firestore/Auth are commented out – ML Kit transitive dependencies need the BOM for version alignment.
- **After changing Room entities/DAOs**: a full build (not just an edit) is required; generated sources appear under `app/build`.

## Code style / conventions
- All app code lives under `com.example` (namespace/package), even though the APK is “nj-dialer”.
- **KSP codegen** – after entity/DAO changes, rebuild so sources appear under `app/build`.
- **ProGuard / R8** – release builds have `isMinifyEnabled = true` and `isShrinkResources = true`; keep rules in `app/proguard-rules.pro` and `Bcore/consumer-rules.pro`.
- **Never commit secrets** or add `google-services.json`; release signing needs env vars `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`.
- **Do not remove `kotlin.compiler.execution.strategy=daemon`** from `gradle.properties` – `in‑process` breaks under Gradle 9.7.

## Lint & tests
- Lint exits non‑zero (~151 pre‑existing errors). Verify that new files add **zero** new errors.
- Unit / Robolectric tests live in `app/src/test/java/com/example`; instrumented tests in `app/src/androidTest`.
- Run tests with the same offline flags as the build commands above.

## Common pitfalls
- Bumping the Compose BOM alone fails at `checkDebugAarMetadata` with “requires compile against version 37” – the BOM and `compileSdk 37` must be coupled.
- SDK platform is installed as `platforms;android-37.0` (modern minor‑versioned name); `compileSdk` uses `release(37)` with no `minorApiLevel`.
- `minSdk` stays `26` and `targetSdk` stays `36` – neither was in scope.
- Vendored ported modules may need AGP9 legacy Kotlin plugin wiring: keep `android.builtInKotlin=false`, `android.newDsl=false`, and `android.nonTransitiveRClass=false` in `gradle.properties`, and keep `org.jetbrains.kotlin.android` applied to Kotlin Android modules.
- Do not add `BLUETOOTH_SCAN` for Bluetooth Transfer – only `BLUETOOTH_CONNECT` + `BLUETOOTH_ADMIN` are needed.
- Do not re‑add a bottom dock or the “Show System Tools page” toggle – those were removed permanently.
- Vendored `:opendocument` needs JDK 17 and NDK `27.1.12297006`; flatten `main + src/noAds/java + src/noReview/java` (no product flavors or Play/ads/billing/review deps), keep `CatchAllSetting` a no-op, and keep the host-managed `Theme.MyApplication*`/network security config free of collisions.
- `OdrDocumentRenderer` uses `libs.odr` `7.18.0`; keep the `app.opendocument.core.**`, Room, and exception keep rules in `app/proguard-rules.pro`.
- Bing wallpapers (`util/BingWallpapers.kt`) are network-fetched on demand with bounded JSON/image sizes, a 12-hour throttle, optional Wi-Fi-only guard, and display of Bing's copyright attribution; clearing wallpapers/reset also clears the Bing cache.