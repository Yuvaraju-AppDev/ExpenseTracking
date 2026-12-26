package com.example.expensetracking.core.security

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AES-256-GCM authenticated encryption backed by a Keystore key.
 *
 * Output format: [version:1][ivLength:1][iv][ciphertext + 128-bit tag].
 * GCM also authenticates the data, so any tampering makes [decrypt] throw.
 */
@Singleton
class KeystoreCipher @Inject constructor(
    private val keyProvider: KeystoreKeyProvider,
) {

    fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray? = null,
        keyAlias: String = KeystoreKeyProvider.MASTER_KEY_ALIAS,
    ): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateKey(keyAlias))
        associatedData?.let(cipher::updateAAD)
        val ciphertext = cipher.doFinal(plaintext)
        val iv = cipher.iv

        return ByteBuffer.allocate(2 + iv.size + ciphertext.size)
            .put(FORMAT_VERSION)
            .put(iv.size.toByte())
            .put(iv)
            .put(ciphertext)
            .array()
    }

    @Throws(GeneralSecurityException::class)
    fun decrypt(
        payload: ByteArray,
        associatedData: ByteArray? = null,
        keyAlias: String = KeystoreKeyProvider.MASTER_KEY_ALIAS,
    ): ByteArray {
        if (payload.size < 2) throw GeneralSecurityException("Payload too short")
        val buffer = ByteBuffer.wrap(payload)
        val version = buffer.get()
        if (version != FORMAT_VERSION) throw GeneralSecurityException("Unknown format version $version")
        val ivLength = buffer.get().toInt()
        if (ivLength <= 0 || ivLength > buffer.remaining()) throw GeneralSecurityException("Bad IV length")
        val iv = ByteArray(ivLength).also(buffer::get)
        val ciphertext = ByteArray(buffer.remaining()).also(buffer::get)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            keyProvider.getOrCreateKey(keyAlias),
            GCMParameterSpec(TAG_LENGTH_BITS, iv),
        )
        associatedData?.let(cipher::updateAAD)
        return cipher.doFinal(ciphertext)
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_LENGTH_BITS = 128
        const val FORMAT_VERSION: Byte = 1
    }
}
