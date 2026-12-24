package io.github.curiosity.core.contracts

import java.io.File
import java.io.InputStream

data class Release(
    val applicationId: String,
    val versionCode: Int,
    val versionName: String,
    val minSdk: Int,
    val sizeBytes: Long,
    val sha256: String,
    val assetId: String,
    val migration: Boolean,
    val notes: List<String>,
)

interface ReleaseSource {
    suspend fun latest(): Release
    suspend fun openPackage(release: Release): InputStream
}

interface PackageInstallerPort {
    val version: Int
    val canInstall: Boolean
    fun requestPermission()
    suspend fun download(release: Release, source: ReleaseSource, progress: (Int) -> Unit): File
    suspend fun install(release: Release, file: File)
    suspend fun snapshot(bytes: ByteArray)
    fun skipped(): Int
    fun skip(version: Int)
    fun pending(): Int
    fun result(): String?
    fun acknowledge()
}

class UpdateFailure(val reason: String) : Exception(reason)
