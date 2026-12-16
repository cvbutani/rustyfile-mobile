import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.kotlinxSerialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.skie)
}

kotlin {
    // AGP 9 no longer allows com.android.library together with the KMP plugin, so the Android
    // target is declared with the Android-KMP library plugin (com.android.kotlin.multiplatform.library).
    android {
        namespace = "com.sonicstarsolutions.rustyfiles.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }

        // Enables the androidHostTest source set, which runs commonTest on the Android target.
        withHostTest {}
    }

    // iosMain is created automatically by the default hierarchy template.
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
        iosX64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.sqldelight.runtime)
            implementation(libs.okio)
        }
        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.sqldelight.android.driver)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native.driver)
        }
        // Host-side Android unit tests (commonTest runs here as well) use JUnit 4.
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.sqldelight.sqlite.driver)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.okio.fakefilesystem)
        }
    }
}

sqldelight {
    databases {
        // Tables (.sq files) are added under src/commonMain/sqldelight in Phase 3.
        create("RustyFileDatabase") {
            packageName.set("com.sonicstarsolutions.rustyfiles.shared.db")
        }
    }
}

skie {
    analytics {
        enabled.set(false)
    }
}
