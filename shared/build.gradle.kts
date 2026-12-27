import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    android {
        namespace = "com.nxredux.mobile.shared"
        compileSdk = 37
        minSdk = 26
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        // Compose resources (fonts, strings) are packaged as Android resources/assets; the KMP library plugin leaves them off.
        androidResources { enable = true }
        withHostTest { }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.coil.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        // runTest's scheduler controls (advanceUntilIdle, StandardTestDispatcher) are experimental API. On every test set:
        // the host test compiles commonTest with its own set's settings.
        matching { it.name.endsWith("Test") }.configureEach { languageSettings.optIn("kotlinx.coroutines.ExperimentalCoroutinesApi") }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "com.nxredux.mobile.shared.res"
    generateResClass = auto
}

// NX Redux's font, MiSans, is neither here nor in the app: font/misans_*.ttf are empty files that keep its name in the code.
sqldelight {
    databases {
        create("GameTimeDb") {
            packageName.set("com.nxredux.mobile.gametime.db")
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
            verifyMigrations.set(true)
        }
    }
}
