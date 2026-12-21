import com.android.build.api.variant.FilterConfiguration
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  id("com.android.library")
  id("org.jetbrains.kotlin.android")
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "app.marlboroadvance.mpvex"
  compileSdk = 37

  defaultConfig {
    minSdk = 26

    vectorDrawables {
      useSupportLibrary = true
    }

    buildConfigField("String", "GIT_SHA", "\"unknown\"")
    buildConfigField("int", "GIT_COUNT", "0")
    buildConfigField("boolean", "ENABLE_UPDATE_FEATURE", "false")
    buildConfigField("boolean", "SCOPED_STORAGE_ONLY", "false")
    buildConfigField("String", "VERSION_NAME", "\"1.3.1-ported\"")
    buildConfigField("String", "APPLICATION_ID", "\"com.njobvu.fullapp.dialer.app\"")
  }

  buildTypes {
    named("release") {
      isMinifyEnabled = false
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
      )
    }
    named("debug") {
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    viewBinding = true
    buildConfig = true
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
      excludes += "META-INF/DEPENDENCIES"
      excludes += "META-INF/LICENSE*"
      excludes += "META-INF/NOTICE*"
      excludes += "META-INF/*.kotlin_module"
      excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
    }
    jniLibs {
      useLegacyPackaging = true
    }
  }

}


kotlin {
  compilerOptions {
    freeCompilerArgs.addAll(
      "-Xcontext-parameters",
      "-Xannotation-default-target=param-property",
      "-opt-in=com.google.accompanist.permissions.ExperimentalPermissionsApi",
      "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"
    )
    jvmTarget.set(JvmTarget.JVM_17)
  }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_17)
  }
}

composeCompiler {
  includeSourceInformation = true
}


dependencies {
  implementation("androidx.activity:activity-compose:1.12.4")
  implementation(platform("androidx.compose:compose-bom:2026.09.00"))
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.ui:ui-graphics")
  implementation("androidx.compose.material3:material3:1.5.0-alpha15")
  implementation("com.google.android.material:material:1.13.0")
  implementation("androidx.compose.material:material")
  implementation("androidx.compose.ui:ui-tooling-preview")
  debugImplementation("androidx.compose.ui:ui-tooling")
  implementation("androidx.navigation3:navigation3-runtime:1.0.0")
  implementation("androidx.navigation3:navigation3-ui:1.0.0")
  implementation("androidx.appcompat:appcompat:1.7.1")
  implementation("androidx.constraintlayout:constraintlayout-compose:1.1.1")
  implementation("androidx.preference:preference-ktx:1.2.1")
  implementation("androidx.constraintlayout:constraintlayout:2.2.0")
  implementation("androidx.compose.material:material-icons-extended")
  implementation("androidx.compose.animation:animation-graphics")
  implementation("androidx.media:media:1.7.1")
  implementation("androidx.documentfile:documentfile:1.1.0")
  implementation("androidx.compose.runtime:runtime-saveable")

  implementation(platform("io.insert-koin:koin-bom:4.1.0"))
  implementation("io.insert-koin:koin-core")
  implementation("io.insert-koin:koin-android")
  implementation("io.insert-koin:koin-compose")
  implementation("io.insert-koin:koin-compose-viewmodel")

  implementation("com.github.abdallahmehiz:seeker:2.0.1")
  implementation("me.zhanghai.compose.preference:preference:2.0.0")
  implementation("com.mikepenz:aboutlibraries-compose-m3:12.2.4")

  implementation("com.google.accompanist:accompanist-permissions:0.37.3")

  implementation("androidx.room:room-runtime:2.7.0")
  ksp("androidx.room:room-compiler:2.7.0")
  implementation("androidx.room:room-ktx:2.7.0")

  implementation("org.jetbrains.kotlinx:kotlinx-collections-immutable:0.4.0")
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
  implementation("com.squareup.okhttp3:okhttp:5.3.2")

  implementation("io.github.yubyf:truetypeparser-light:2.1.4")
  implementation("com.github.K1rakishou:Fuck-Storage-Access-Framework:1.1.3")
  implementation("io.github.marlboro-advance:mediainfo-android:1.0.2")
  implementation("io.github.marlboro-advance:mpv-android:1.0.0")

  // Network protocol libraries
  implementation("com.hierynomus:smbj:0.14.0")
  implementation("commons-net:commons-net:3.11.1")
  implementation("com.github.thegrizzlylabs:sardine-android:0.8") {
    exclude(group = "xpp3", module = "xpp3")
  }
  implementation("org.nanohttpd:nanohttpd:2.3.1")
  implementation("com.github.nanihadesuka:LazyColumnScrollbar:2.2.0")
  implementation("sh.calvin.reorderable:reorderable:2.4.3")
}

/* ---------------- Git helpers ---------------- */

fun getCommitCount(): String =
  runCommand("git rev-list --count HEAD") ?: "0"

fun getCommitSha(): String =
  runCommand("git rev-parse --short HEAD") ?: "unknown"

fun runCommand(command: String): String? =
  try {
    val parts = command.split(' ')
    val process = ProcessBuilder(parts)
      .redirectErrorStream(true)
      .start()

    val output = process.inputStream
      .bufferedReader()
      .readText()
      .trim()

    process.waitFor()
    output.ifEmpty { null }
  } catch (e: Exception) {
    null
  }
