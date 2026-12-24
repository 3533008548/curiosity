package io.github.curiosity.data.release

import io.github.curiosity.core.contracts.Release
import io.github.curiosity.core.contracts.ReleaseSource
import io.github.curiosity.core.contracts.UpdateFailure
import java.io.FilterInputStream
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal fun manifest(data: String, appId: String, api: Int): Release {
    val json = JSONObject(data)
    fun int(key: String) = (json.get(key) as Int).also { require(it > 0) }
    require(int("schemaVersion") == 1 && json.getString("channel") == "stable")
    require(!json.optBoolean("prerelease") && !json.optBoolean("draft"))
    require(json.getString("applicationId") == appId)
    val name = json.getString("assetName")
    require(name == "curiosity-" + json.getString("versionName") + ".apk")
    val sha = json.getString("sha256")
    require(sha.matches(Regex("[0-9a-f]{64}")))
    val size = int("sizeBytes").toLong()
    require(size in 1L..64L * 1024 * 1024)
    val notes = json.getJSONArray("notes")
    require(notes.length() in 1..8)
    val min = int("minSdk")
    if (min > api) throw UpdateFailure("系统版本过低，暂时无法安装")
    val version = json.getString("versionName")
    require(version.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+")))
    return Release(appId, int("versionCode"), version, min, size, sha, name,
        json.get("dataMigration") as Boolean,
        List(notes.length()) { notes.getString(it).also { s -> require(s.length in 1..200) } })
}

private const val API = "https://api.github.com/repos/3533008548/curiosity/releases"

internal fun releaseAsset(release: JSONObject, name: String): JSONObject {
    require(!release.getBoolean("draft") && !release.getBoolean("prerelease"))
    val assets = release.getJSONArray("assets")
    return (0 until assets.length()).map { assets.getJSONObject(it) }.single {
        it.getString("name") == name && it.getString("state") == "uploaded"
    }.also { require(it.getLong("id") > 0) }
}

internal fun downloadUrl(location: String): URL {
    val url = URL(location)
    require(url.protocol == "https" && url.userInfo == null && url.port in setOf(-1,443))
    require(url.host in setOf("release-assets.githubusercontent.com", "objects.githubusercontent.com"))
    return url
}

class GitHubReleases(private val appId: String, private val api: Int) : ReleaseSource {
    private fun open(url: URL, binary: Boolean): HttpsURLConnection =
        (url.openConnection() as HttpsURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 10_000
            readTimeout = 20_000
            useCaches = false
            setRequestProperty("User-Agent", "Curiosity-Android")
            setRequestProperty("Accept", if (binary) "application/octet-stream" else "application/vnd.github+json")
        }

    private fun asset(id: String): InputStream {
        require(id.matches(Regex("[0-9]+")))
        var conn = open(URL("$API/assets/$id"), true)
        try {
            if (conn.responseCode == 302) {
                val location = downloadUrl(checkNotNull(conn.getHeaderField("Location")))
                conn.disconnect()
                conn = open(location, true)
            }
            require(conn.responseCode == 200)
            return object : FilterInputStream(conn.inputStream) {
                override fun close() = try { super.close() } finally { conn.disconnect() }
            }
        } catch (e: Exception) {
            conn.disconnect()
            throw e
        }
    }

    private fun limited(input: InputStream, limit: Int): String = input.use {
        val buffer = ByteArray(limit + 1)
        var n = 0
        while (n < buffer.size) {
            val count = it.read(buffer, n, buffer.size - n)
            if (count < 0) break
            n += count
        }
        require(n in 1..limit)
        String(buffer, 0, n, Charsets.UTF_8)
    }

    override suspend fun latest(): Release = withContext(Dispatchers.IO) {
        val conn = open(URL("$API/latest"), false)
        val release = try {
            if (conn.responseCode != 200) throw UpdateFailure("无法读取 GitHub 最新发行版，稍后可重试")
            JSONObject(limited(conn.inputStream, 262_144))
        } finally { conn.disconnect() }
        val update = releaseAsset(release, "update.json")
        val item = manifest(limited(asset(update.getLong("id").toString()), 16_384), appId, api)
        require(release.getString("tag_name") == "v" + item.versionName)
        val apk = releaseAsset(release, item.assetId)
        require(apk.getLong("size") == item.sizeBytes)
        item.copy(assetId = apk.getLong("id").toString())
    }

    override suspend fun openPackage(release: Release): InputStream = withContext(Dispatchers.IO) {
        asset(release.assetId)
    }
}
