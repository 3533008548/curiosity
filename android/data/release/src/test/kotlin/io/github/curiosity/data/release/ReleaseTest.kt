package io.github.curiosity.data.release

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@Suppress("DEPRECATION")
class ReleaseTest {
    private val body = "pilot".toByteArray()
    private val hash = MessageDigest.getInstance("SHA-256").digest(body).joinToString("") { "%02x".format(it) }
    private val manifest = """{"schemaVersion":1,"channel":"stable","applicationId":"pkg","versionCode":8,
        "versionName":"0.2.1","minSdk":26,"assetName":"curiosity-0.2.1.apk","sizeBytes":5,"sha256":"$hash",
        "notes":["test"],"dataMigration":false}"""
    private fun item() = manifest(manifest,"pkg",27)
    private fun apk(n: Int, signer: String = "1122") = PackageInfo().apply {
        packageName = "pkg"; versionCode = n; versionName = "0.2.1"
        signingInfo = android.content.pm.SigningInfo().also {
            org.robolectric.Shadows.shadowOf(it).setSignatures(arrayOf(Signature(signer)))
        }
        applicationInfo = ApplicationInfo().apply { minSdkVersion = 26 }
    }

    @Test fun invalidChannelsAssetsPackagesAndSystemAreRejected() {
        assertEquals(8, item().versionCode)
        for ((a,b) in listOf("stable" to "beta", "curiosity-0.2.1.apk" to "https://elsewhere",
            "pkg" to "other", "26," to "28,", "5," to "0,", "8," to "8.1,",
            "\"notes\"" to "\"prerelease\":true,\"notes\"")) {
            assertTrue(runCatching { manifest(manifest.replace(a,b), "pkg", 27) }.isFailure)
        }
    }

    @Test fun acceptsOnlyUploadedAssetsFromStableReleasesAndTrustedHttps() {
        val release = org.json.JSONObject("""{"draft":false,"prerelease":false,"assets":[
            {"id":7,"name":"update.json","state":"uploaded"}]}""")
        assertEquals(7L, releaseAsset(release,"update.json").getLong("id"))
        assertTrue(runCatching { releaseAsset(release,"missing") }.isFailure)
        release.put("prerelease",true)
        assertTrue(runCatching { releaseAsset(release,"update.json") }.isFailure)
        downloadUrl("https://release-assets.githubusercontent.com/f")
        for (url in listOf("http://objects.githubusercontent.com/f","https://a.test/f",
            "https://objects.githubusercontent.com.evil.invalid/f","https://user@objects.githubusercontent.com/f")) {
            assertTrue(runCatching { downloadUrl(url) }.isFailure)
        }
    }

    @Test fun sameOldWrongSignatureAndSpoofedMetadataFail() {
        validatePackage(apk(7), apk(8), item())
        for (bad in listOf(apk(6),apk(7),apk(8,"3344"),apk(8).apply { packageName = "other" },
                apk(8).apply { applicationInfo!!.minSdkVersion = 27 },apk(8).apply { signingInfo = null })) {
            assertTrue(runCatching { validatePackage(apk(7), bad, item()) }.isFailure)
        }
        assertTrue(runCatching { validatePackage(apk(8), apk(8), item()) }.isFailure)
    }

    @Test fun truncationWrongDigestSurplusAndStorageAreRejected() = runBlocking {
        val tmp = File.createTempFile("test", ".apk")
        try {
            verifiedCopy(body.inputStream(), tmp, item()) { }
            assertTrue(tmp.readBytes().contentEquals(body))
            for (data in listOf("pilo","pilos","pilot!")) {
                assertTrue(runCatching { verifiedCopy(data.byteInputStream(), tmp, item()) {} }.isFailure)
            }
            assertTrue(runCatching { space(100, 80) }.isFailure)
        } finally { tmp.delete() }
    }
}
