# Third-party notices

## mGBA libretro core

Source: https://github.com/libretro/mgba
License: Mozilla Public License 2.0 (see `app/src/main/cpp/mgba/LICENSE`)

This application includes a modified vendored copy of the mGBA libretro core under
`app/src/main/cpp/mgba/`. mGBA is Copyright (c) 2010-2026 by Michael Steil and
others. The MPL 2.0 license text is included in that directory.

No BIOS images or game ROMs are bundled with this application.

## OpenDocument.core

Source: https://github.com/opendocument-app/OpenDocument.core
License: Mozilla Public License 2.0 (https://www.mozilla.org/MPL/2.0/; see `ports/OpenDocument/LICENSE`)
Version: 7.18.0

This application uses the `app.opendocument:odr-core-android` library to render
Office and OpenDocument files offline inside the document reader. It also includes a
vendored Foss-equivalent copy of OpenDocument Reader under `ports/OpenDocument/`
(`app.opendocument.droid`), adapted as an in-app library module with no ads, Play
Services, billing, or review dependencies.

## Simple Icons

Source: https://github.com/simple-icons/simple-icons
License: CC0 1.0 Universal (https://creativecommons.org/publicdomain/zero/1.0/)

The bundled app/web-service logo vectors under
`app/src/main/res/drawable/ic_brand_*.xml` are derived from Simple Icons SVG
assets. Simple Icons is a community project and is not affiliated with the
brands it depicts.

## NewPipe

Source: https://github.com/TeamNewPipe/NewPipe
License: GNU General Public License v3.0 (see `ports/NewPipe/LICENSE`)

This application includes a vendored copy of NewPipe source under
`ports/NewPipe/` for in-app launcher integration. NewPipe is developed by the
NewPipe contributors/TeamNewPipe. Modifications in this repository adapt it for
embedded host launching and build compatibility.

## ZipXtract

Source: https://github.com/WirelessAlien/ZipXtract
License: GNU General Public License v3.0 (see `ports/ZipXtract/License`)

This application includes a vendored copy of ZipXtract source under
`ports/ZipXtract/` (`com.wirelessalien.zipxtract`) for in-app launcher
integration (extraction/creation of zip/tar/7z/rar archives plus the bundled
zstd/7-Zip-JBinding/libarchive native libraries). The donation UI was removed
like the other ported modules; upstream license/notice in
`ports/ZipXtract/License`.

## ScreenStream

Source: https://github.com/dkrivoruchko/ScreenStream
License: MIT (see `ports/ScreenStream/LICENSE`, Copyright (c) 2016 Dmytro Kryvoruchko)
Version: 4.6.0

This application includes a modified vendored copy of ScreenStream under
`ports/ScreenStream/` (`info.dvkr.screenstream` and `io.screenstream` packages) as
ten Android library modules for in-app screen mirroring over MJPEG, RTSP, and VNC.
Play Store sources, WebRTC streaming modules/runtime, and ad/in-app-update/review
integrations are omitted; the app bootstrap (`ScreenStreamBootstrap`) is embedded
into the host process. The upstream MIT license text is kept in
`ports/ScreenStream/LICENSE`.

## Bing wallpapers

Launcher Bing wallpapers fetch daily image metadata and images from Microsoft Bing
(`https://www.bing.com/HPImageArchive.aspx`) at runtime. Bing wallpaper images,
titles, and copyright notices remain the property of Microsoft and their respective
photographers/rights holders. They are not bundled with this application; the
copyright attribution is displayed in Launcher Settings alongside the active Bing
wallpaper. This feature is not affiliated with or endorsed by Microsoft.

## Brand names and trademarks

Telegram, Google, Gemini, ChatGPT, Google Classroom, Google Meet and
Gmail are trademarks of their respective owners. Their logos are used only to
identify the associated web services inside this launcher. Use of these marks
does not imply any affiliation with or endorsement by the trademark owners.
