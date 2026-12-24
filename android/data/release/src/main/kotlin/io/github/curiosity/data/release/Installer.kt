package io.github.curiosity.data.release

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.provider.Settings
import android.util.AtomicFile
import io.github.curiosity.core.contracts.PackageInstallerPort
import io.github.curiosity.core.contracts.Release
import io.github.curiosity.core.contracts.ReleaseSource
import io.github.curiosity.core.contracts.UpdateFailure
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal fun space(free: Long, size: Long) {
    if (free < size * 2 + 8_388_608) throw UpdateFailure("存储空间不足，保留了当前版本")
}

internal suspend fun verifiedCopy(input: InputStream, file: File, item: Release, progress: (Int) -> Unit) {
    val digest = MessageDigest.getInstance("SHA-256")
    var total = 0L
    file.outputStream().use { output ->
        val buffer = ByteArray(32768)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= item.sizeBytes)
            output.write(buffer, 0, count)
            digest.update(buffer, 0, count)
            progress((100L * total / item.sizeBytes).toInt())
        }
    }
    val hash = digest.digest().joinToString("") { "%02x".format(it) }
    if (total != item.sizeBytes || hash != item.sha256) throw UpdateFailure("安装包不完整或校验失败")
}

@Suppress("DEPRECATION")
internal fun validatePackage(current: PackageInfo, apk: PackageInfo, expected: Release) {
    fun PackageInfo.code() = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
    fun PackageInfo.certificate() = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners?.singleOrNull()
        else signatures?.singleOrNull()
    require(apk.packageName == current.packageName && apk.packageName == expected.applicationId)
    require(apk.code() == expected.versionCode.toLong() && apk.code() > current.code())
    require(apk.versionName == expected.versionName && apk.applicationInfo?.minSdkVersion == expected.minSdk)
    require(expected.minSdk <= Build.VERSION.SDK_INT)
    val signer = current.certificate()
    if (signer == null || signer != apk.certificate()) throw UpdateFailure("签名不一致，已阻止安装")
}

class Installer(private val app: Context, override val version: Int) : PackageInstallerPort {
    private val prefs = app.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val pm get() = app.packageManager
    override val canInstall get() = pm.canRequestPackageInstalls()
    override fun requestPermission() = app.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + app.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    override fun skipped() = prefs.getInt("skip", 0)
    override fun skip(version: Int) = prefs.edit().putInt("skip", version).apply()
    override fun pending() = prefs.getInt("expected", 0)
    override fun result() = prefs.getString("result", null)
    override fun acknowledge() = prefs.edit().remove("expected").remove("result").apply()

    @Suppress("DEPRECATION")
    private fun verify(apk: File, item: Release) {
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        val expected = pm.getPackageInfo(app.packageName, flags)
        val target = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: throw UpdateFailure("无法识别安装包")
        validatePackage(expected, target, item)
    }

    override suspend fun download(release: Release, source: ReleaseSource, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        require(release.applicationId == app.packageName && release.versionCode > version)
        val storage = app.getSystemService(StorageManager::class.java)
        space(storage.getAllocatableBytes(storage.getUuidForPath(app.cacheDir)), release.sizeBytes)
        val file = File.createTempFile("p2-", ".apk", app.cacheDir)
        try {
            source.openPackage(release).use { verifiedCopy(it, file, release, progress) }
            verify(file, release)
            currentCoroutineContext().ensureActive()
            file
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    override suspend fun snapshot(bytes: ByteArray) = withContext(Dispatchers.IO) {
        val backup = AtomicFile(File(app.noBackupFilesDir, "before-update.json"))
        val out = backup.startWrite()
        try {
            out.write(bytes)
            backup.finishWrite(out)
        } catch (e: Exception) {
            backup.failWrite(out)
            throw e
        }
        check(backup.readFully().contentEquals(bytes))
    }

    override suspend fun install(release: Release, file: File) = withContext(Dispatchers.IO) {
        check(canInstall && file.parentFile == app.cacheDir)
        verify(file, release)
        val installer = pm.packageInstaller
        val parameters = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(release.sizeBytes)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        val id = installer.createSession(parameters)
        try {
            installer.openSession(id).use { session ->
                val digest = MessageDigest.getInstance("SHA-256")
                session.openWrite("base.apk", 0, release.sizeBytes).use { out ->
                    val size = java.security.DigestInputStream(file.inputStream(), digest).use { it.copyTo(out) }
                    require(size == release.sizeBytes)
                    require(digest.digest().joinToString("") { "%02x".format(it) } == release.sha256)
                    session.fsync(out)
                }
                val callback = Intent(app, InstallStatus::class.java).setAction(app.packageName + ".INSTALL." + id)
                val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    else PendingIntent.FLAG_UPDATE_CURRENT
                val sender = PendingIntent.getBroadcast(app, id, callback, flags).intentSender
                currentCoroutineContext().ensureActive()
                check(prefs.edit().putInt("expected", release.versionCode).remove("result").commit())
                session.commit(sender)
            }
        } catch (e: Exception) {
            installer.abandonSession(id)
            acknowledge()
            throw e
        } finally { file.delete() }
    }
}

class InstallStatus : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val prompt = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (prompt != null) {
                    try {
                        context.startActivity(prompt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        return
                    } catch (_: Exception) { /* system confirmation unavailable */ }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> return // Version and data are checked on the next start.
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                prefs.edit().remove("expected").putString("result", "已取消，仍可继续阅读").apply()
                return
            }
        }
        prefs.edit().remove("expected").putString("result", "安装未完成，请检查空间和来源权限").apply()
    }
}
