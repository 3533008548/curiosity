plugins {
    alias(libs.plugins.library)
}

android {
    namespace = "io.github.curiosity.data.remote"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    testOptions.unitTests.isIncludeAndroidResources = true
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addStaticSourceDirectory("../../../content/editor")
}

dependencies {
    implementation(project(":core:contracts"))
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
}
