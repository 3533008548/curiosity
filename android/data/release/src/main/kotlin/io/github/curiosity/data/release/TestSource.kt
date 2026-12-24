package io.github.curiosity.data.release

import io.github.curiosity.core.contracts.Release
import io.github.curiosity.core.contracts.ReleaseSource
import io.github.curiosity.core.contracts.UpdateFailure
import java.io.FilterInputStream
import java.io.InputStream
import java.net.HttpURLConnection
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
    require(name == "next.apk")
    val sha = json.getString("sha256")
    require(sha.matches(Regex("[0-9a-f]{64}")))
    val size = int("sizeBytes").toLong()
    require(size in 1L..64L * 1024 * 1024)
    val notes = json.getJSONArray("notes")
    require(notes.length() in 1..8)
    val min = int("minSdk")
    if (min > api) throw UpdateFailure("系统版本过低，暂时无法安装")
    val version = json.getString("versionName")
    require(version.length in 1..48)
    return Release(appId, int("versionCode"), version, min, size, sha, name,
        json.get("dataMigration") as Boolean,
        List(notes.length()) { notes.getString(it).also { s -> require(s.length in 1..200) } })
}

class TestSource(
    private val appId: String, private val api: Int, private val open: (String) -> HttpURLConnection,
) : ReleaseSource {
    override suspend fun latest(): Release = withContext(Dispatchers.IO) {
        val conn = open("/v1/releases/stable")
        try {
            if (conn.responseCode != 200) throw UpdateFailure("未能获取更新清单，请检查电脑发行源")
            val bytes = ByteArray(16_385)
            val count = conn.inputStream.use { input ->
                var n = 0
                while (n < bytes.size) {
                    val read = input.read(bytes, n, bytes.size - n)
                    if (read < 0) break
                    n += read
                }
                n
            }
            require(count in 1 until bytes.size)
            manifest(String(bytes, 0, count, Charsets.UTF_8), appId, api)
        } finally { conn.disconnect() }
    }

    override suspend fun openPackage(release: Release): InputStream = withContext(Dispatchers.IO) {
        check(release.assetId == "next.apk")
        val conn = open("/v1/releases/assets/next.apk")
        try {
            require(conn.responseCode == 200 && conn.contentLengthLong == release.sizeBytes)
            object : FilterInputStream(conn.inputStream) {
                override fun close() = try { super.close() } finally { conn.disconnect() }
            }
        } catch (e: Exception) {
            conn.disconnect()
            throw e
        }
    }
}
