buildscript {
    dependencies {
        // The Android plugin brings its own, older Kotlin. Hilt 2.61 can't read 2.5 yet.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
    id("com.google.dagger.hilt.android") version "2.61" apply false
    id("androidx.room") version "2.8.5" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
}
