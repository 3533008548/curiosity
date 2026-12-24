plugins {
    alias(libs.plugins.library)
}

android {
    namespace = "io.github.curiosity.data.release"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(project(":core:contracts"))
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
}
