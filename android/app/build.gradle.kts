plugins {
    alias(libs.plugins.app)
    alias(libs.plugins.compose)
}

val trial = providers.gradleProperty("trial").orElse("B").get()
require(trial == "A" || trial == "B") { "Use -Ptrial=A or -Ptrial=B" }

android {
    namespace = "io.github.curiosity.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.u3533008548.curiosity"
        minSdk = 26
        targetSdk = 37
        versionCode = if (trial == "A") 1 else 2
        versionName = "0.0.1-$trial"
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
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
