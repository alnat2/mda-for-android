import java.io.File
import java.security.KeyStore
import java.time.Duration
import java.util.Properties
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.kotlin.kapt)
}

val localSigningProperties = Properties().apply {
    val propsFile = rootProject.file("local.properties")
    if (propsFile.exists()) {
        propsFile.inputStream().use(::load)
    }
}

fun signingProp(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: localSigningProperties.getProperty(name)?.takeIf { it.isNotBlank() }

fun resolveReleaseKeystoreFile(path: String): File {
    val candidate = File(path)
    return if (candidate.isAbsolute) candidate else rootProject.file(path)
}

val releaseSigningKeys = listOf(
    "MDA_RELEASE_STORE_FILE",
    "MDA_RELEASE_STORE_PASSWORD",
    "MDA_RELEASE_KEY_ALIAS",
    "MDA_RELEASE_KEY_PASSWORD",
)
val releaseSigning = releaseSigningKeys.associateWith(::signingProp)

configurations.all {
    resolutionStrategy.eachDependency {
        when (requested.group) {
            "androidx.lifecycle" -> useVersion("2.8.7")
            "androidx.activity" -> useVersion("1.9.3")
            "androidx.core" -> useVersion("1.13.1")
        }
    }
}

android {
    namespace = "com.mda.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.mda.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.1.1"

        buildConfigField("String", "MDA_BASE_URL", "\"http://192.168.0.222:5050\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            storeFile = releaseSigning["MDA_RELEASE_STORE_FILE"]?.let(::resolveReleaseKeystoreFile)
            storePassword = releaseSigning["MDA_RELEASE_STORE_PASSWORD"]
            keyAlias = releaseSigning["MDA_RELEASE_KEY_ALIAS"]
            keyPassword = releaseSigning["MDA_RELEASE_KEY_PASSWORD"]
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".test"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
            all {
                it.maxHeapSize = "1024m"
                it.timeout.set(Duration.ofMinutes(5))
                it.testLogging {
                    events("failed", "skipped")
                    exceptionFormat = TestExceptionFormat.FULL
                    showExceptions = true
                    showCauses = true
                    showStackTraces = true
                }
            }
        }
    }
}

val validateReleaseSigning = tasks.register("validateReleaseSigning") {
    group = "verification"
    description = "Checks that a distributable release has a complete private signing configuration."
    doLast {
        val missing = releaseSigningKeys.filter { releaseSigning[it] == null }
        check(missing.isEmpty()) {
            "Release signing is incomplete. Set ${missing.joinToString()} in environment variables or local.properties (outside Git)."
        }
        val keystore = resolveReleaseKeystoreFile(releaseSigning.getValue("MDA_RELEASE_STORE_FILE")!!)
        check(keystore.isFile) { "MDA_RELEASE_STORE_FILE must point to an existing keystore file." }
        check(keystore.canonicalFile != file("debug.keystore").canonicalFile) {
            "The checked-in debug.keystore cannot sign a distributable release."
        }
        val store = KeyStore.getInstance(
            keystore,
            releaseSigning.getValue("MDA_RELEASE_STORE_PASSWORD")!!.toCharArray(),
        )
        val certificate = store.getCertificate(releaseSigning.getValue("MDA_RELEASE_KEY_ALIAS")!!)
            ?: error("MDA_RELEASE_KEY_ALIAS was not found in the release keystore.")
        val debugCertificate = KeyStore.getInstance(file("debug.keystore"), "android".toCharArray())
            .getCertificate("androiddebugkey")
            ?: error("The checked-in debug.keystore has no androiddebugkey certificate.")
        check(!certificate.encoded.contentEquals(debugCertificate.encoded)) {
            "The checked-in debug certificate cannot sign a distributable release."
        }
    }
}

tasks.matching {
    val name = it.name
    val assemblesReleaseArtifact = name.startsWith("assembleRelease") &&
        !name.endsWith("UnitTest") && !name.endsWith("AndroidTest")
    val bundlesReleaseArtifact = name.startsWith("bundleRelease") &&
        name != "bundleReleaseResources" && !name.startsWith("bundleReleaseClasses")
    assemblesReleaseArtifact || bundlesReleaseArtifact ||
        (name.startsWith("packageRelease") && name != "packageReleaseResources") ||
        name.startsWith("signRelease")
}.configureEach {
    dependsOn(validateReleaseSigning)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Network & JSON
    implementation(libs.okhttp)
    implementation(libs.gson)

    // Preferences
    implementation(libs.androidx.datastore.preferences)

    // Hilt
    implementation(libs.hilt.android)
    kapt(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Media3 ExoPlayer
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)

    // Navigation & Coil
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.mockwebserver)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
