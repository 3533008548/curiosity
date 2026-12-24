plugins {
    base
    alias(libs.plugins.app) apply false
    alias(libs.plugins.library) apply false
    alias(libs.plugins.jvm) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

apply(from = "gradle/boundaries.gradle.kts")

subprojects {
    dependencyLocking { lockAllConfigurations() }
    tasks.withType<Test>().configureEach {
        systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
    }
}
