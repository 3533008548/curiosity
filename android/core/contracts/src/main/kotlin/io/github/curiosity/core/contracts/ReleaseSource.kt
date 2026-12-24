package io.github.curiosity.core.contracts

import java.io.InputStream

data class Release(
    val applicationId: String,
    val versionCode: Int,
    val versionName: String,
    val minSdk: Int,
    val sizeBytes: Long,
    val sha256: String,
    val assetId: String,
)

/** P2 adapter boundary. No credentials, read history or installer access. */
interface ReleaseSource {
    suspend fun latest(): Result<Release?>
    suspend fun openPackage(release: Release): InputStream
}
