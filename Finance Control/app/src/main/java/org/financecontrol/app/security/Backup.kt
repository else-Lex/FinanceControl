package org.financecontrol.app.security

import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.storage.LedgerJson
import org.financecontrol.app.storage.readUpTo
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object Backup {
    private val signature = "FCBK01".encodeToByteArray()
    private const val SALT_SIZE = 16
    private const val NONCE_SIZE = 12
    private const val AUTH_TAG_BITS = 128
    private const val MAX_PAYLOAD = 16 * 1024 * 1024

    fun write(ledger: Ledger, password: CharArray, output: OutputStream) {
        require(password.size in 12..256)
        val plaintext = LedgerJson.encode(ledger)
        try {
            require(plaintext.size <= MAX_PAYLOAD)
            val random = SecureRandom()
            val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
            val nonce = ByteArray(NONCE_SIZE).also(random::nextBytes)
            val header = signature + salt + nonce
            val ciphertext = cipher(Cipher.ENCRYPT_MODE, password, salt, nonce, header).doFinal(plaintext)
            output.write(header)
            output.write(ciphertext)
            output.flush()
        } finally {
            plaintext.fill(0)
        }
    }

    fun read(input: InputStream, password: CharArray): Ledger {
        require(password.size in 12..256)
        val headerSize = signature.size + SALT_SIZE + NONCE_SIZE
        val header = input.readUpTo(headerSize)
        require(header.size == headerSize && signature.contentEquals(header.copyOf(signature.size)))
        val maxCiphertext = MAX_PAYLOAD + AUTH_TAG_BITS / 8
        val ciphertext = input.readUpTo(maxCiphertext + 1)
        require(ciphertext.size in AUTH_TAG_BITS / 8..maxCiphertext)
        val salt = header.copyOfRange(signature.size, signature.size + SALT_SIZE)
        val nonce = header.copyOfRange(signature.size + SALT_SIZE, header.size)
        val plaintext = cipher(Cipher.DECRYPT_MODE, password, salt, nonce, header).doFinal(ciphertext)
        try {
            return LedgerJson.decode(plaintext)
        } finally {
            plaintext.fill(0)
        }
    }

    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, nonce: ByteArray, header: ByteArray): Cipher {
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        val bytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        try {
            return Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(bytes, "AES"), GCMParameterSpec(AUTH_TAG_BITS, nonce))
                updateAAD(header)
            }
        } finally {
            bytes.fill(0)
        }
    }
}
