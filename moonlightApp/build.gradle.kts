import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// NX Moonlight: the Moonlight streaming app. It uses :moonlight (the engine) and :shared (the drawn pages and skins), and
// none of the emulator's modules. :androidApp is NX Redux itself, kept as upstream has it so its updates still merge.
val appVersion = "1.1.0"

android {
    namespace = "com.nxredux.moonlight"
    compileSdk = 37
    ndkVersion = "29.0.14206865"   // :moonlight's: without it the native library is packed unstripped
    defaultConfig {
        // The id, the debug key and the stored files' names are those of the versions up to 0.1.11: an update keeps the paired PCs.
        applicationId = "com.nxredux.moonlight.dev"
        minSdk = 26
        targetSdk = 36
        versionName = appVersion
        versionCode = appVersion.split(".").map { it.toInt() }.let { (major, minor, patch) -> major * 1_000_000 + minor * 1_000 + patch }
        ndk { abiFilters += "arm64-v8a" }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")   // what every version so far is signed with
        }
    }
    packaging {
        jniLibs { useLegacyPackaging = true }
        resources { excludes += "/META-INF/*.md" }   // both BouncyCastle jars have a LICENSE.md; its text is in licences/java-libraries.txt
    }
    // :shared is NX Redux's whole; these pictures of its console pages and its font are never drawn here, and the logos may not be sold.
    androidResources { ignoreAssetsPatterns += listOf("!menu_logo_*", "!menu_pad_*", "!onboarding_*", "!layout_ref_*", "!misans_*", "!nx_logo*", "!nx_mark*") }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":shared"))
    implementation(project(":moonlight"))
    implementation(libs.compose.runtime)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.window)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Two folders of assets are staged at build time, so each file lives in one place:
// - skins/: the pad skins, NX Redux's own (androidApp/src/main/assets/skins), so an update of theirs reaches both apps.
// - licences/: the texts of Settings -> Licences (MOONLIGHT_LICENCES in :shared; LicencesTest checks each is there).
abstract class StageAssets : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val skins: DirectoryProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val gpl: RegularFileProperty
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val own: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) abstract val shared: ConfigurableFileCollection
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun stage() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        skins.get().asFile.copyRecursively(out.resolve("skins"))
        val texts = out.resolve("licences").apply { mkdirs() }
        own.get().asFile.listFiles().orEmpty().filter { it.name != "app-notice.txt" }.forEach { it.copyTo(texts.resolve(it.name)) }
        shared.forEach { it.copyTo(texts.resolve(it.name)) }
        texts.resolve("app-gpl-3.0.txt").writeText(own.get().file("app-notice.txt").asFile.readText() + gpl.get().asFile.readText())
    }
}

val stageAssets = tasks.register<StageAssets>("stageAssets") {
    val root = rootProject.layout.projectDirectory
    skins.set(root.dir("androidApp/src/main/assets/skins"))
    gpl.set(root.file("LICENSE"))
    own.set(layout.projectDirectory.dir("licences"))
    shared.from(root.file("LICENSES/moonlight-android.txt"), root.file("LICENSES/kenney-input-prompts.txt"))
}

androidComponents {
    onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(stageAssets, StageAssets::outputDir) }
}

// The licence test reads what is staged.
tasks.withType<Test>().configureEach {
    dependsOn(stageAssets)
    val staged = stageAssets.flatMap { it.outputDir }
    inputs.dir(staged).withPathSensitivity(PathSensitivity.RELATIVE)
    doFirst { (this as Test).systemProperty("moonlight.assets", staged.get().asFile.path) }
}
