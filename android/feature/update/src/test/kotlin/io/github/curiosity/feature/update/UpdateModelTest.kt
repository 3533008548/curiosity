package io.github.curiosity.feature.update

import io.github.curiosity.core.contracts.Archive
import io.github.curiosity.core.contracts.PackageInstallerPort
import io.github.curiosity.core.contracts.Release
import io.github.curiosity.core.contracts.ReleaseSource
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateModelTest {
    private val main = StandardTestDispatcher()
    private var next = Release("app",8,"v8",26,1024,"sha","next.apk",true,listOf("migration"))
    private var interrupted = false
    private var installed = false
    private var saved = false
    private var fail = false
    private val archive = object : Archive {
        override suspend fun check() = true
        override suspend fun export(): ByteArray { check(!fail); return byteArrayOf(5) }
        override suspend fun restore(bytes: ByteArray) = Unit
    }
    private val source = object : ReleaseSource {
        override suspend fun latest() = next
        override suspend fun openPackage(release: Release): InputStream = error("unused")
    }
    private val installer = object : PackageInstallerPort {
        override val version = 7
        override var canInstall = false
        var requested = false
        var lastSkip = 0
        override fun requestPermission() { requested = true }
        override fun skipped() = lastSkip
        override fun skip(version: Int) { lastSkip = version }
        override fun pending() = 0
        override fun result(): String? = null
        override fun acknowledge() = Unit
        override suspend fun snapshot(bytes: ByteArray) { saved = bytes.contentEquals(byteArrayOf(5)) }
        override suspend fun download(release: Release, source: ReleaseSource, progress: (Int) -> Unit): File {
            progress(30)
            if (interrupted) awaitCancellation()
            return File.createTempFile("candidate",".apk")
        }
        override suspend fun install(release: Release, file: File) {
            check(saved)
            installed = true
            file.delete()
        }
    }

    @Before fun before() = Dispatchers.setMain(main)
    @After fun after() = Dispatchers.resetMain()
    private fun idle() = main.scheduler.runCurrent()

    @Test fun sameOrOlderAreIgnoredAndSkipIsVisibleOnlyOnManualCheck() {
        val model = UpdateModel(source,installer,archive)
        for (n in listOf(7,6)) {
            next = next.copy(versionCode = n)
            model.checkLatest(); idle()
            assertNull(model.view.value.release)
        }
        next = next.copy(versionCode = 8)
        model.checkLatest(); idle()
        model.dismiss(true)
        assertEquals(8,installer.skipped())
        model.checkLatest(); idle()
        assertTrue(model.view.value.message.contains("跳过"))
        assertEquals(next,model.view.value.release)
    }

    @Test fun interruptionDenialAndFailedMigrationBackupNeverInstall() {
        val model = UpdateModel(source,installer,archive)
        model.checkLatest(); idle()
        interrupted = true
        model.download(); idle()
        assertEquals(30,model.view.value.percent)
        model.dismiss(); idle()
        assertFalse(installed)
        interrupted = false
        model.checkLatest(); idle()
        model.download(); idle()
        model.install()
        assertTrue(installer.requested)
        assertFalse(installed)
        installer.canInstall = true
        fail = true
        model.resume(); model.install(); idle()
        assertFalse(installed)
        fail = false
        model.checkLatest(); idle()
        model.download(); idle()
        model.install(); idle()
        assertTrue(installed)
    }
}
