import java.time.Duration

plugins {
    id("com.android.application")
    id("dagger.hilt.android.plugin")
    id("androidx.room")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.yushirm.mabele"
        minSdk = 29
        targetSdk = 36
        versionCode = 40
        versionName = "0.29.1"
    }

    ksp {
        arg("dagger.hilt.disableModulesHaveInstallInCheck", "true")
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }

        getByName("release") {
            isMinifyEnabled = true
            // A throwaway key. The sign job in build.yml puts the real one on.
            signingConfig = signingConfigs.getByName("debug")

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true

        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    packaging {
        // Multiple dependency bring these files in. Exclude them to enable
        // our test APK to build (has no effect on our AARs)
        resources.excludes += "/META-INF/AL2.0"
        resources.excludes += "/META-INF/LGPL2.1"
    }
    namespace = "com.danilkinkin.buckwheat"
}

room {
    schemaDirectory("$projectDir/schemas")
}

// List every test in the log, so CI shows what actually ran.
tasks.withType<Test>().configureEach {
    // A stuck test fails here instead of holding up the build
    timeout.set(Duration.ofMinutes(8))
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.runtime:runtime:1.13.1")
    implementation("androidx.compose.foundation:foundation:1.13.1")
    implementation("androidx.compose.foundation:foundation-layout:1.13.1")
    implementation("androidx.compose.ui:ui-util:1.13.1")
    implementation("androidx.compose.material3:material3-window-size-class:1.5.0")
    implementation("androidx.compose.animation:animation:1.13.1")
    implementation("androidx.compose.ui:ui-tooling-preview:1.13.1")
    implementation("androidx.compose.runtime:runtime-livedata:1.13.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.material:material:1.13.1")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    implementation("androidx.room:room-paging:2.8.5")
    implementation("androidx.hilt:hilt-navigation-compose:1.3.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.11.1")
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-appwidget-preview:1.2.0")
    implementation("androidx.glance:glance-preview:1.2.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("com.google.accompanist:accompanist-systemuicontroller:0.36.0")
    implementation("com.google.dagger:dagger:2.61")
    implementation("com.google.dagger:hilt-android:2.61")
    implementation("org.apache.commons:commons-csv:1.14.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    ksp("androidx.room:room-compiler:2.8.5")
    ksp("androidx.hilt:hilt-compiler:1.3.0")
    ksp("com.google.dagger:dagger-compiler:2.61")
    ksp("com.google.dagger:hilt-android-compiler:2.61")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    // Debug
    debugImplementation("androidx.compose.ui:ui-tooling:1.13.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.13.1")

    // Testing
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.compose.ui:ui-test-junit4:1.13.1")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
