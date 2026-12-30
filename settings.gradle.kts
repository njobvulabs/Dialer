pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    maven("https://maven.mozilla.org/maven2/")
    maven("https://jitpack.io")
  }
}

rootProject.name = "nj-dialer"

include(":app")
include(":terminal-emulator")
include(":terminal-view")
include(":Bcore")
include(":black-reflection")
include(":compiler")


include(":mpvex")
project(":mpvex").projectDir = file("ports/mpv/app")

include(":newpipe")
project(":newpipe").projectDir = file("ports/NewPipe/app")

include(":forklite")
project(":forklite").projectDir = file("ports/fork-lite/app")

include(":whatsgo")
project(":whatsgo").projectDir = file("ports/WhatsGo/app")

include(":whatsgo2")
project(":whatsgo2").projectDir = file("ports/WhatsGo2/app")

include(":feurtok")
project(":feurtok").projectDir = file("ports/FeurTok/app")

include(":opendocument")
project(":opendocument").projectDir = file("ports/OpenDocument/app")

include(":zipxtract")
project(":zipxtract").projectDir = file("ports/ZipXtract/app")

include(":screenstream")
project(":screenstream").projectDir = file("ports/ScreenStream/app")

include(":screenstream-shared")
project(":screenstream-shared").projectDir = file("ports/ScreenStream/shared")

include(":screenstream-analytics")
project(":screenstream-analytics").projectDir = file("ports/ScreenStream/analytics")

include(":screenstream-capture-engine")
project(":screenstream-capture-engine").projectDir = file("ports/ScreenStream/capture/engine")

include(":screenstream-encoder-jpeg")
project(":screenstream-encoder-jpeg").projectDir = file("ports/ScreenStream/capture/encoder-jpeg")

include(":screenstream-encoder-vnc")
project(":screenstream-encoder-vnc").projectDir = file("ports/ScreenStream/capture/encoder-vnc")

include(":screenstream-streaming-core")
project(":screenstream-streaming-core").projectDir = file("ports/ScreenStream/streaming/core")

include(":screenstream-mjpeg")
project(":screenstream-mjpeg").projectDir = file("ports/ScreenStream/streaming/mjpeg")

include(":screenstream-rtsp")
project(":screenstream-rtsp").projectDir = file("ports/ScreenStream/streaming/rtsp")

include(":screenstream-vnc")
project(":screenstream-vnc").projectDir = file("ports/ScreenStream/streaming/vnc")
