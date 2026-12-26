package com.example.expensetracking.core.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Supplies the SQLCipher passphrase for the database.
 *
 * On first launch a random 256-bit secret is generated, encrypted with the
 * Keystore key and written to no-backup storage. The plaintext passphrase is
 * never written to disk, so copying the database + this file to another device
 * (or reading them on a rooted phone) does not reveal any data.
 */
@Singleton
class DatabasePassphraseProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val cipher: KeystoreCipher,
) {
    private val passphraseFile: File
        get() = File(context.noBackupFilesDir, PASSPHRASE_FILE)

    @Synchronized
    fun getPassphrase(): ByteArray {
        val file = passphraseFile
        if (file.exists()) {
            return cipher.decrypt(file.readBytes(), AAD)
        }
        val passphrase = generatePassphrase()
        val tmp = File(file.parentFile, "$PASSPHRASE_FILE.tmp")
        tmp.writeBytes(cipher.encrypt(passphrase, AAD))
        check(tmp.renameTo(file)) { "Could not persist database key" }
        return passphrase
    }

    private fun generatePassphrase(): ByteArray {
        val random = ByteArray(32).also { SecureRandom().nextBytes(it) }
        // Hex-encode so the passphrase is plain ASCII (no NUL bytes) for SQLCipher.
        return random.joinToString("") { "%02x".format(it) }.toByteArray(Charsets.US_ASCII)
            .also { random.fill(0) }
    }

    private companion object {
        const val PASSPHRASE_FILE = "vault.key"
        val AAD = "expense-tracking-db-passphrase".toByteArray()
    }
}
