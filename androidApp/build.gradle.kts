import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    // AGP 9 compiles Kotlin itself (built-in Kotlin); do not apply org.jetbrains.kotlin.android here.
}

// Single source of truth for versionName/versionCode (also consumed by the iOS app via
// iosApp/Configuration/Config.xcconfig). Read through providers.fileContents so the Gradle
// configuration cache is invalidated whenever version.properties changes.
val versionProperties = providers.fileContents(
    rootProject.layout.projectDirectory.file("version.properties"),
).asText.map { text ->
    Properties().apply { load(text.reader()) }
}.get()

val appVersionName = versionProperties.getProperty("VERSION_NAME")?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: error("VERSION_NAME is missing from version.properties")
val appVersionCode = versionProperties.getProperty("VERSION_CODE")?.trim()?.toIntOrNull()
    ?: error("VERSION_CODE must be an integer in version.properties")

// Release signing is configured only when the CI environment provides the keystore path and
// credentials. Local builds keep working without any signing secrets.
val releaseKeystorePath = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull
val releaseKeystorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull

android {
    namespace = "com.sonicstarsolutions.rustyfiles.app"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    // Compose 1.13 / Material3 1.5 AARs require compileSdk 37.1+.
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.sonicstarsolutions.rustyfiles.app"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (releaseKeystorePath != null) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(projects.shared)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.ui)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Background sync (Phase 3) and foreground transfers (Phase 4). Declared now so the dependency
    // is part of the scaffold; nothing is wired up yet.
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
}
