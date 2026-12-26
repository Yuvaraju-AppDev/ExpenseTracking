package com.example.expensetracking.core.data.backup

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based encryption for backup files.
 *
 * Why a password and not the Keystore key: Keystore keys can never leave this phone, so a
 * backup encrypted with one would be useless exactly when you need it (lost or new phone).
 *
 * File layout: "ETBK" | version(1) | iterations(int) | salt(16) | iv(12) | AES-256-GCM ciphertext+tag.
 * The header is authenticated as AAD, so tampering with any byte makes decryption fail.
 * Key = PBKDF2-HMAC-SHA256(password, salt, iterations).
 */
object BackupCodec {
    private val MAGIC = "ETBK".toByteArray()
    private const val VERSION: Byte = 1
    private const val ITERATIONS = 310_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private val random = SecureRandom()

    fun encrypt(plaintext: ByteArray, password: CharArray, iterations: Int = ITERATIONS): ByteArray {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val header = ByteBuffer.allocate(MAGIC.size + 1 + 4 + SALT_BYTES + IV_BYTES)
            .put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(iv).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(header)
        }
        return header + cipher.doFinal(plaintext)
    }

    /** @throws NotABackupException if the file isn't one; [GeneralSecurityException] on a wrong password. */
    fun decrypt(file: ByteArray, password: CharArray): ByteArray {
        val headerSize = MAGIC.size + 1 + 4 + SALT_BYTES + IV_BYTES
        if (file.size <= headerSize || !file.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw NotABackupException()
        val buffer = ByteBuffer.wrap(file)
        buffer.position(MAGIC.size)
        if (buffer.get() != VERSION) throw NotABackupException()
        val iterations = buffer.int
        if (iterations !in 10_000..5_000_000) throw NotABackupException()
        val salt = ByteArray(SALT_BYTES).also { buffer.get(it) }
        val iv = ByteArray(IV_BYTES).also { buffer.get(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(file, 0, headerSize)
        }
        return cipher.doFinal(file, headerSize, file.size - headerSize)
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}

class NotABackupException : Exception("Not an Expense Tracker backup file")
