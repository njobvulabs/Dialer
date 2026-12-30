# Quick start

**Prerequisites:** Android Studio or system Gradle with Android SDK 37.

1. Open Android Studio.
2. Choose **Open** and select this project folder.
3. Let Android Studio install missing SDK components.
4. Run the app on an emulator or physical device.

There is no `gradlew` wrapper. On this machine:

```bash
gradle :app:assembleDebug --offline
gradle :app:testDebugUnitTest --offline
gradle :app:lintDebug --offline --no-configuration-cache
```

If system Gradle is broken:

```bash
/home/njobvu/gradle-9.7.0-full/bin/gradle :app:assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Build notes: APK is **arm64-v8a** only and large because it includes GeckoView, yt-dlp, native emulator code, a Debian rootfs, and vendored mpvEx/NewPipe/OpenDocument/ZipXtract/ScreenStream ports (~400 MB debug APK, 400.2 MB measured for ScreenStream 2026-12-31; ScreenStream adds MJPEG/RTSP/VNC mirroring and arm64 `libscreenstream_jpeg.so`); `:opendocument` requires JDK 17 and NDK `27.1.12297006`. Launcher wallpapers support a Bing wallpaper mode that fetches daily Bing images at runtime. `google-services.json` is not required; release builds need `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD`.