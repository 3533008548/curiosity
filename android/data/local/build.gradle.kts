plugins {
    alias(libs.plugins.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "io.github.curiosity.data.local"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    testOptions.unitTests.isIncludeAndroidResources = true
}

tasks.withType<Test>().configureEach {
    inputs.dir("schemas")
    systemProperty("schemaDir", file("schemas").absolutePath)
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addStaticSourceDirectory("../../../content/cards")
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(project(":core:contracts"))
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
