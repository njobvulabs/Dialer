// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.android.library) apply false
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.roborazzi) apply false
  alias(libs.plugins.google.services) apply false
  alias(libs.plugins.hilt) apply false
}

subprojects {
  if (name == "mpvex" || name == "newpipe" || name == "opendocument" || name == "zipxtract" || name.startsWith("screenstream")) return@subprojects
  plugins.withId("com.android.library") {
    extensions.configure<com.android.build.api.dsl.LibraryExtension>("android") {
      compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
      }
    }
  }
  plugins.withId("com.android.application") {
    extensions.configure<com.android.build.api.dsl.ApplicationExtension>("android") {
      compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
      }
    }
  }
  plugins.withId("org.jetbrains.kotlin.android") {
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
      compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }
  }
}

