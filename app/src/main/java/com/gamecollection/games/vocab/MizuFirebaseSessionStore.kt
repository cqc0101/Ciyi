package com.gamecollection.games.vocab

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class MizuFirebaseSessionStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "mizu_firebase_session"))

    fun read(): MizuFirebaseSession? = synchronized(LOCK) {
        val input = try { file.openRead() } catch (_: FileNotFoundException) { return@synchronized null }
        input.use {
            if (it.channel.size() !in 30L..12_000L) throw MizuSyncException("本机登录记录无效。")
            val bytes = it.readBytes()
            val data = ByteBuffer.wrap(bytes)
            val ivSize = data.get().toInt()
            if (ivSize != 12) throw MizuSyncException("本机登录记录无效。")
            val iv = ByteArray(ivSize).also { ivBytes -> data.get(ivBytes) }
            val encrypted = ByteArray(data.remaining()).also { cipherBytes -> data.get(cipherBytes) }
            val key = keyStore().getKey(KEY_ALIAS, null) as? SecretKey
                ?: throw MizuSyncException("本机登录记录无法解密。")
            val plain = Cipher.getInstance(CIPHER).apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            }.doFinal(encrypted)
            MizuFirebaseSession.decode(JSONObject(plain.toString(Charsets.UTF_8)))
        }
    }

    fun write(session: MizuFirebaseSession) = synchronized(LOCK) {
        val store = keyStore()
        val key = (store.getKey(KEY_ALIAS, null) as? SecretKey) ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
                init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build())
            }.generateKey()
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key) }
        val encrypted = cipher.doFinal(session.asJson().toString().toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        val output = file.startWrite()
        try {
            output.write(iv.size)
            output.write(iv)
            output.write(encrypted)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    fun clear() = synchronized(LOCK) {
        val store = keyStore()
        if (store.containsAlias(KEY_ALIAS)) store.deleteEntry(KEY_ALIAS)
        file.delete()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private companion object {
        val LOCK = Any()
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "GameCollection_MizuFirebase"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}
