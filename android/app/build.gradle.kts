import java.util.Base64
import java.security.cert.CertificateFactory

plugins {
    alias(libs.plugins.app)
    alias(libs.plugins.compose)
}

val deviceTrial = providers.gradleProperty("deviceTrial").orNull == "true"
val pilot = providers.gradleProperty("pilot").orNull == "true"
val next = providers.gradleProperty("next").orNull == "true"
val local = rootProject.file("../.tools/p2")
val publicCert = local.resolve("tls.crt")
val certificate = if (publicCert.exists()) publicCert.inputStream().use {
    Base64.getEncoder().encodeToString(CertificateFactory.getInstance("X.509").generateCertificate(it).encoded)
} else ""
require(!pilot || (!deviceTrial && certificate.isNotEmpty()))
require(!providers.gradleProperty("trial").isPresent) { "For legacy A/B builds check out 3b3958b." }

android {
    namespace = "io.github.curiosity.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.u3533008548.curiosity"
        minSdk = 26
        targetSdk = 37
        versionCode = if (next) 8 else 7
        versionName = if (next) "0.2.1" else "0.2.0"
        buildConfigField("String", "LOOPBACK_CERT", "\"$certificate\"")
        manifestPlaceholders["appTitle"] = "@string/app_name"
    }
    if (pilot) signingConfigs.create("pilot") {
        storeFile = local.resolve("pilot.p12")
        storePassword = local.resolve("password").readText().trim()
        keyAlias = "pilot"
        keyPassword = storePassword
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            if (pilot) {
                applicationIdSuffix = ".pilot"
                signingConfig = signingConfigs.getByName("pilot")
                manifestPlaceholders["appTitle"] = "@string/pilot_name"
            } else if (deviceTrial) {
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
    implementation(project(":feature:editor"))
    implementation(project(":feature:update"))
    implementation(project(":data:remote"))
    implementation(project(":data:release"))
    implementation(libs.lifecycle.viewmodel)
    implementation(project(":data:local"))
    implementation(libs.activity.compose)
}
