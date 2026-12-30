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
