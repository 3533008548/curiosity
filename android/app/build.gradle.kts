plugins {
    alias(libs.plugins.app)
    alias(libs.plugins.compose)
}

val deviceTrial = providers.gradleProperty("deviceTrial").orNull == "true"
require(!providers.gradleProperty("trial").isPresent) { "For legacy A/B builds check out 3b3958b." }

android {
    namespace = "io.github.curiosity.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.u3533008548.curiosity"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "0.1.1"
        manifestPlaceholders["appTitle"] = "@string/app_name"
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            if (deviceTrial) {
                // Non-debuggable for timing. Stay in the trial sandbox, with the P0 test key.
                applicationIdSuffix = ".debug"
                signingConfig = signingConfigs.getByName("debug")
                manifestPlaceholders["appTitle"] = "@string/trial_name"
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:contracts"))
    implementation(project(":core:design"))
    implementation(project(":feature:feed"))
    implementation(project(":data:local"))
    implementation(libs.activity.compose)
}
