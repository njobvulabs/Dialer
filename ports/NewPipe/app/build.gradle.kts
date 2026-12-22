/*
 * SPDX-FileCopyrightText: 2025 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.parcelize")
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.10"
}

val NEWPIPE_APPLICATION_ID_OLD = "org.schabi.newpipe"
val NEWPIPE_APPLICATION_ID_NEW = "net.newpipe.app"
val NEWPIPE_VERSION_CODE = 1017
val NEWPIPE_VERSION_NAME = "0.29.3"
val NEWPIPE_VERSION_SDK_COMPILE_MAJOR = 37
val NEWPIPE_VERSION_SDK_COMPILE_MINOR = 0
val NEWPIPE_VERSION_SDK_MIN = 26
val NEWPIPE_VERSION_SDK_TARGET = 35

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        freeCompilerArgs.addAll("-Xskip-metadata-version-check")
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        freeCompilerArgs.addAll("-Xskip-metadata-version-check")
    }
}

android {
    compileSdk = NEWPIPE_VERSION_SDK_COMPILE_MAJOR
    namespace = NEWPIPE_APPLICATION_ID_OLD

    defaultConfig {
        minSdk = NEWPIPE_VERSION_SDK_MIN
        buildConfigField("String", "APPLICATION_ID", "\"${NEWPIPE_APPLICATION_ID_OLD}\"")
        buildConfigField("String", "VERSION_NAME", "\"${NEWPIPE_VERSION_NAME}\"")
        buildConfigField("int", "VERSION_CODE", "${NEWPIPE_VERSION_CODE}")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            resValue("string", "app_name", "NewPipe")
        }
        release {
            isMinifyEnabled = false
            resValue("string", "app_name", "NewPipe")
            consumerProguardFiles("proguard-rules.pro")
        }
    }

    lint {
        abortOnError = false
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        encoding = "utf-8"
    }

    sourceSets {
        getByName("androidTest") {
            assets.directories += "$projectDir/schemas"
        }
    }

    androidResources {
        // generateLocaleConfig disabled for host integration
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        resValues = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/README.md",
                "META-INF/CHANGES",
                "META-INF/COPYRIGHT"
            )
        }
    }
}


dependencies {
    // Desugaring
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    // NewPipe libraries (shared module omitted for host integration; only legacy screens used)
    implementation("com.github.TeamNewPipe:nanojson:e9d656ddb49a412a5a0a5d5ef20ca7ef09549996")
    compileOnly("com.github.TeamNewPipe:NewPipeExtractor:v0.26.5")
    implementation("com.github.TeamNewPipe:NoNonsense-FilePicker:5.0.0")

    // Debug
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")

    // AndroidX
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.10.0")
    implementation("androidx.localbroadcastmanager:localbroadcastmanager:1.1.0")
    implementation("androidx.media:media:1.7.1")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.room3:room3-runtime:3.0.3")
    implementation("androidx.room3:room3-rxjava3:3.0.3")
    implementation("androidx.sqlite:sqlite-bundled:2.7.1")
    ksp("androidx.room3:room3-compiler:3.0.3")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.2.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.work:work-rxjava3:2.10.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.webkit:webkit:1.12.1")

    // Coroutines interop
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-rx3:1.10.2")

    // Kotlinx Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")

    // Third-party libraries
    implementation("com.github.livefront:bridge:v2.0.2")
    implementation("com.evernote:android-state:1.4.1")
    // kapt state-saver processor omitted for host build

    // HTML parser
    implementation("org.jsoup:jsoup:1.19.1")

    // HTTP client
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-brotli:4.12.0")

    // Media player
    implementation("com.google.android.exoplayer:exoplayer-core:2.19.1")
    implementation("com.google.android.exoplayer:exoplayer-dash:2.19.1")
    implementation("com.google.android.exoplayer:exoplayer-database:2.19.1")
    implementation("com.google.android.exoplayer:exoplayer-datasource:2.19.1")
    implementation("com.google.android.exoplayer:exoplayer-hls:2.19.1")
    implementation("com.google.android.exoplayer:extension-mediasession:2.19.1")
    implementation("com.google.android.exoplayer:exoplayer-smoothstreaming:2.19.1")
    implementation("com.google.android.exoplayer:exoplayer-ui:2.19.1")

    // Manager for complex RecyclerView layouts
    implementation("com.github.lisawray.groupie:groupie:2.10.1")
    implementation("com.github.lisawray.groupie:groupie-viewbinding:2.10.1")

    // Image loading
    implementation("io.coil-kt.coil3:coil-compose:3.1.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.1.0")

    // Markdown library for Android
    implementation("io.noties.markwon:core:4.6.2")
    implementation("io.noties.markwon:linkify:4.6.2")

    // Crash reporting
    implementation("ch.acra:acra-core:5.12.0")
    // autservice ksp omitted

    // Properly restarting
    implementation("com.jakewharton:process-phoenix:3.0.0")

    // Reactive extensions for Java VM
    implementation("io.reactivex.rxjava3:rxjava:3.1.10")
    implementation("io.reactivex.rxjava3:rxandroid:3.0.2")
    // RxJava binding APIs for Android UI widgets
    implementation("com.jakewharton.rxbinding4:rxbinding:4.0.0")

    // Date and time formatting
    implementation("org.ocpsoft.prettytime:prettytime:5.0.8.Final")

    // Debugging and memory leak detection
    debugImplementation("com.squareup.leakcanary:leakcanary-object-watcher-android:2.14")
    debugImplementation("com.squareup.leakcanary:plumber-android:2.14")
    debugImplementation("com.squareup.leakcanary:leakcanary-android-core:2.14")
    // Debug bridge for Android
    debugImplementation("com.facebook.stetho:stetho:1.6.0")
    debugImplementation("com.facebook.stetho:stetho-okhttp3:1.6.0")

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito:mockito-core:5.16.1")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.room3:room3-testing:3.0.3")
    androidTestImplementation("org.assertj:assertj-core:3.27.3")
    androidTestImplementation("androidx.sqlite:sqlite-bundled:2.7.1")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
