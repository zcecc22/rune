plugins {
    alias(libs.plugins.android.application) apply false
    // Never applied: AGP compiles Kotlin itself, and this only sets which version it uses.
    alias(libs.plugins.kotlin.android) apply false
}
