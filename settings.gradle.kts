pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral(); maven("https://jitpack.io") { content { includeGroup("com.github.cgutman") } } }
}
rootProject.name = "nx-mobile"
include(":shared", ":moonlight", ":moonlightApp")
