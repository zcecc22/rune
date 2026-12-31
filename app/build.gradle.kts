import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application)
}

// The release workflow passes -Prune.versionName from the tag (v1.2.3 -> 1.2.3). versionCode is
// derived from it so it always increases with the version: major*1_000_000 + minor*1_000 + patch.
// Local builds without the property are 0.1.0-dev / 1, below every release.
val runeVersionName: String? = project.findProperty("rune.versionName") as String?
val runeVersionCode: Int =
    runeVersionName?.let { name ->
        val parts = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(name)?.destructured
            ?: throw GradleException("rune.versionName must be MAJOR.MINOR.PATCH with each part 0-999, got '$name'")
        val (major, minor, patch) = parts
        (major.toInt() * 1_000_000 + minor.toInt() * 1_000 + patch.toInt()).also {
            if (it < 2) throw GradleException("rune.versionName must be above 0.0.1, got '$name'")
        }
    } ?: 1

// Signing config comes from RUNE_RELEASE_STORE_FILE / _STORE_PASSWORD / _KEY_ALIAS / _KEY_PASSWORD,
// as env vars or in ~/.gradle/gradle.properties. Nothing inside the checkout.
//
// Unset, release builds are unsigned. Do not "fix" that by falling back to the debug key: it is a
// well-known key, and a real signed APK will not install over one signed with it.
//
// -Prune.allowDebugSignedRelease=true debug-signs a release for local R8 testing. Throwaway devices only.
fun releaseSigningProp(name: String): String? =
    System.getenv(name) ?: (project.findProperty(name) as String?)

val releaseStoreFilePath = releaseSigningProp("RUNE_RELEASE_STORE_FILE")
val releaseStorePassword = releaseSigningProp("RUNE_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = releaseSigningProp("RUNE_RELEASE_KEY_ALIAS")
val releaseKeyPassword = releaseSigningProp("RUNE_RELEASE_KEY_PASSWORD")

val hasReleaseSigningConfig =
    releaseStoreFilePath != null &&
            File(releaseStoreFilePath).exists() &&
            releaseStorePassword != null &&
            releaseKeyAlias != null &&
            releaseKeyPassword != null

val allowDebugSignedRelease =
    (project.findProperty("rune.allowDebugSignedRelease") as String?)?.toBoolean() == true

if (!hasReleaseSigningConfig) {
    if (allowDebugSignedRelease) {
        logger.warn("Rune: the release build will be signed with the DEBUG key. For local checks only, never distribute it.")
    } else {
        logger.warn(
            "Rune: no release signing config (RUNE_RELEASE_*), so the release build will be UNSIGNED. " +
                    "Pass -Prune.allowDebugSignedRelease=true for a debug-signed, local-only build.",
        )
    }
}

android {
    namespace = "xyz.frentzel.rune"
    buildToolsVersion = "37.0.0"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "xyz.frentzel.rune"
        minSdk = 31
        targetSdk = 37
        versionCode = runeVersionCode
        versionName = runeVersionName ?: "0.1.0-dev"
        testInstrumentationRunner = "xyz.frentzel.rune.DeviceTest"
    }

    // tools/device-tests.sh tests what ships: the shrunk build.
    if (project.hasProperty("rune.testShrunk")) testBuildType = "release"

    // A dependency list only Google can read, in the APK's signing block: nobody else could check it,
    // and a rebuild (tools/reproduce.sh) should differ from a release in nothing but the signature.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        if (hasReleaseSigningConfig) {
            create("release") {
                storeFile = File(releaseStoreFilePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (hasReleaseSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            } else if (allowDebugSignedRelease) {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    // Only Kotlin's reflection reads these.
    packaging {
        resources.excludes += setOf("kotlin/**", "META-INF/*.version", "DebugProbesKt.bin")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // In full: "AssertionError" alone in a CI log leaves nothing to go on.
                test.testLogging.exceptionFormat = TestExceptionFormat.FULL
            }
        }
    }

    lint {
        warningsAsErrors = true
        // They change whenever upstream publishes, not when Rune does.
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }
}

/** The licences, for the settings page. */
abstract class CopyLicences : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val texts: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val into: DirectoryProperty

    @TaskAction
    fun copy() = texts.forEach { it.copyTo(into.file(it.name).get().asFile, overwrite = true) }
}

val copyLicences = tasks.register<CopyLicences>("copyLicences") {
    texts.from(listOf("NOTICE", "LICENSE", "LICENSE-Apache-2.0").map { rootProject.file(it) })
}

androidComponents {
    onVariants { it.sources.assets?.addGeneratedSourceDirectory(copyLicences, CopyLicences::into) }
}

// The app itself uses nothing but Android and Kotlin's standard library. Keep it so.
dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
