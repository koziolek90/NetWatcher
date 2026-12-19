// Top-level build file. Versions live in gradle/libs.versions.toml.
// AGP 9 uses built-in Kotlin; declaring the Compose compiler plugin at the catalog's Kotlin
// version aligns the Kotlin Gradle plugin to that version (see AGP "built-in Kotlin" docs).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
}
