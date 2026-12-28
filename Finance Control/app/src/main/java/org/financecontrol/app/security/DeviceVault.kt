package org.financecontrol.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.room.Room
import net.zetetic.database.Logger
import net.zetetic.database.NoopTarget
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.financecontrol.app.storage.LedgerDatabase
import org.financecontrol.app.storage.readUpTo
import java.io.Closeable
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEY_ALIAS = "finance-control-db-wrap-v1"
private const val DATABASE_NAME = "ledger.db"
private const val KEY_SIZE = 32
private const val NONCE_SIZE = 12
private const val TAG_BITS = 128
private val KEY_CONTEXT = "Finance Control · database key · v1".encodeToByteArray()

class DeviceVault(private val app: Context) {
    private val wrapped = AtomicFile(File(app.noBackupFilesDir, "ledger-key-v1"))
    private val keys: KeyStore
        get() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun open(): DatabaseSession {
        val secret = databaseKey()
        try {
            val database = openEncryptedDatabase(app, DATABASE_NAME, secret)
            try {
                database.openHelper.writableDatabase
            } catch (failure: Exception) {
                database.close()
                throw failure
            }
            return DatabaseSession(database, secret)
        } catch (failure: Exception) {
            secret.fill(0)
            throw failure
        }
    }

    private fun databaseKey(): ByteArray {
        val bytes = try {
            wrapped.openRead().use { it.readUpTo(1 + NONCE_SIZE + KEY_SIZE + TAG_BITS / 8 + 1) }
        } catch (_: FileNotFoundException) {
            require(!wrapped.baseFile.exists() && !app.getDatabasePath(DATABASE_NAME).exists())
            return makeDatabaseKey()
        }
        require(bytes.size == 1 + NONCE_SIZE + KEY_SIZE + TAG_BITS / 8 && bytes.first() == 1.toByte())
        val key = key(create = false)
        val nonce = bytes.copyOfRange(1, 1 + NONCE_SIZE)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(KEY_CONTEXT)
            doFinal(bytes, 1 + NONCE_SIZE, bytes.size - 1 - NONCE_SIZE)
        }
    }

    private fun makeDatabaseKey(): ByteArray {
        val key = key(create = true)
        val passphrase = ByteArray(KEY_SIZE).also(SecureRandom()::nextBytes)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            require(cipher.iv.size == NONCE_SIZE)
            cipher.updateAAD(KEY_CONTEXT)
            val payload = byteArrayOf(1) + cipher.iv + cipher.doFinal(passphrase)
            val output = wrapped.startWrite()
            try {
                output.write(payload)
                wrapped.finishWrite(output)
            } catch (failure: Exception) {
                wrapped.failWrite(output)
                throw failure
            }
            return passphrase
        } catch (failure: Exception) {
            passphrase.fill(0)
            throw failure
        }
    }

    private fun key(create: Boolean): SecretKey {
        val store = keys
        val existing = store.getKey(KEY_ALIAS, null)
        if (existing != null) return existing as SecretKey
        require(create)
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(
                    30, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
                )
                .build(),
        )
        return generator.generateKey()
    }
}

class DatabaseSession(val database: LedgerDatabase, private val secret: ByteArray) : Closeable {
    override fun close() {
        try {
            database.close()
        } finally {
            secret.fill(0)
        }
    }
}

internal fun openEncryptedDatabase(context: Context, name: String, key: ByteArray): LedgerDatabase {
    System.loadLibrary("sqlcipher")
    Logger.setTarget(NoopTarget())
    return Room.databaseBuilder(context, LedgerDatabase::class.java, name)
        .openHelperFactory(SupportOpenHelperFactory(key))
        .build()
}
