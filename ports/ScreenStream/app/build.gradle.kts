plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.10"
}

android {
    namespace = "info.dvkr.screenstream"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    sourceSets {
        getByName("main") {
            java.srcDir("src/FDroid/kotlin")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            freeCompilerArgs.add("-opt-in=kotlin.uuid.ExperimentalUuidApi")
            freeCompilerArgs.add("-XXLanguage:+ExplicitBackingFields")
        }
    }
}

dependencies {
    implementation(project(":screenstream-analytics"))
    implementation(project(":screenstream-shared"))
    implementation(project(":screenstream-streaming-core"))
    implementation(project(":screenstream-mjpeg"))
    implementation(project(":screenstream-rtsp"))
    implementation(project(":screenstream-vnc"))
    implementation("androidx.annotation:annotation:1.11.0")
    implementation("androidx.core:core:1.20.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-io-core:0.8.0")
    implementation("io.insert-koin:koin-core:4.1.0")
    implementation("io.insert-koin:koin-android:4.1.0")
    implementation("io.insert-koin:koin-compose:4.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("co.touchlab:kermit:2.1.0")
    implementation("androidx.compose.runtime:runtime:1.13.1")
    implementation("androidx.compose.runtime:runtime-retain:1.13.1")
    implementation("androidx.compose.ui:ui:1.13.1")
    implementation("androidx.compose.foundation:foundation:1.13.1")
    implementation("androidx.compose.animation:animation:1.13.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.activity:activity:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.window:window:1.5.1")
    implementation("androidx.window:window-core:1.5.1")
    implementation("androidx.appcompat:appcompat:1.8.0")
}
