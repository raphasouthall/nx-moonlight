plugins {
    alias(libs.plugins.androidLibrary)
}

// Moonlight's streaming engine (GameStream / Sunshine client), vendored from moonlight-stream/moonlight-android
// (GPL-3.0, see UPSTREAM.md): the nvstream protocol and its native moonlight-core, the MediaCodec video and audio
// renderers, input handling and the Game activity. Its own screens (PC list, app list, settings) are gone; NX Redux's
// menu draws those (androidApp's moonlight package) and starts Game.

android {
    namespace = "com.limelight"
    compileSdk = 37
    // The NDK moonlight-android builds with; libretrodroid's native build uses the same one.
    ndkVersion = "29.0.14206865"

    defaultConfig {
        minSdk = 26
        ndk { abiFilters += listOf("arm64-v8a") }
        // The rooted (evdev) flavor of upstream is not built; the Shield and native pointer capture providers are.
        buildConfigField("boolean", "ROOT_BUILD", "false")
        externalNativeBuild { ndkBuild { arguments += "PRODUCT_FLAVOR=nonRoot" } }
        // The app's release build is shrunk: what Moonlight's native code and BouncyCastle reach by name stays.
        consumerProguardFiles("proguard-rules.pro")
    }

    buildFeatures { buildConfig = true }

    externalNativeBuild { ndkBuild { path = file("src/main/jni/Android.mk") } }

    compileOptions {
        encoding = "UTF-8"
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint { disable += "MissingTranslation" }
}

// Versions are written here, not in gradle/libs.versions.toml, so that file stays upstream's. They are moonlight-android 12.2's.
dependencies {
    // Game is a ComponentActivity: the app's bottom screen (Compose) runs on its lifecycle.
    api("androidx.activity:activity:${libs.versions.activityCompose.get()}")
    // Activity embedding's animation options need 1.5; the app's own request for an older one gives way to it.
    api("androidx.window:window:1.5.1")
    api("org.bouncycastle:bcprov-jdk18on:1.85.2")
    api("org.bouncycastle:bcpkix-jdk18on:1.85")
    implementation("org.jcodec:jcodec:0.2.5")
    implementation("com.squareup.okhttp3:okhttp:5.5.0")
    implementation("org.jmdns:jmdns:3.6.3")
    implementation("com.github.cgutman:ShieldControllerExtensions:1.0.1")
}
