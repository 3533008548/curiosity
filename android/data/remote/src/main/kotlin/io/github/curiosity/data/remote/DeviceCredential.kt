package io.github.curiosity.data.remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

private const val ALIAS = "curiosity.deepseek.v1"
private const val STORE = "AndroidKeyStore"

internal fun seal(secret: ByteArray, key: SecretKey): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key)
    require(cipher.iv.size == 12)
    return cipher.iv + cipher.doFinal(secret)
}

internal fun unseal(blob: ByteArray, key: SecretKey): ByteArray {
    require(blob.size in 29..540)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, blob, 0, 12))
    return cipher.doFinal(blob, 12, blob.size - 12)
}

class DeviceCredential(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "editor-credential"))
    private val hasKey = MutableStateFlow(file.baseFile.isFile)
    val configured = hasKey.asStateFlow()

    private fun store() = KeyStore.getInstance(STORE).apply { load(null) }
    private fun generate(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        generator.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return generator.generateKey()
    }

    suspend fun save(value: String) = withContext(Dispatchers.IO) {
        require(valid(value))
        val bytes = value.toByteArray()
        try {
            val key = store().getKey(ALIAS, null) as? SecretKey ?: generate()
            val blob = seal(bytes, key)
            val roundTrip = unseal(blob, key)
            try { check(bytes.contentEquals(roundTrip)) } finally { roundTrip.fill(0) }
            val out = file.startWrite()
            try {
                out.write(blob)
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
            check(blob.contentEquals(file.readFully()))
            hasKey.value = true
        } finally { bytes.fill(0) }
    }

    suspend fun remove() = withContext(Dispatchers.IO) {
        store().deleteEntry(ALIAS)
        file.delete()
        hasKey.value = false
    }

    internal fun read(): ByteArray {
        val key = store().getKey(ALIAS, null) as? SecretKey ?: error("Missing local key")
        return unseal(file.readFully(), key)
    }

    companion object {
        fun valid(input: String) = input.matches(Regex("sk-[a-zA-Z0-9_-]{16,509}"))
    }
}
