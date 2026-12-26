package com.example.expensetracking.core.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.example.expensetracking.core.security.KeystoreCipher
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException

/**
 * DataStore serializer that encrypts the entire preferences file with the
 * Keystore-backed AES-GCM key. The file on disk is opaque ciphertext.
 */
internal class EncryptedPreferencesSerializer(
    private val cipher: KeystoreCipher,
) : Serializer<StoredPreferences> {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override val defaultValue: StoredPreferences = StoredPreferences()

    override suspend fun readFrom(input: InputStream): StoredPreferences {
        val bytes = input.readBytes()
        if (bytes.isEmpty()) return defaultValue
        return try {
            val plaintext = cipher.decrypt(bytes, AAD)
            json.decodeFromString(StoredPreferences.serializer(), plaintext.decodeToString())
        } catch (e: GeneralSecurityException) {
            throw CorruptionException("Unable to decrypt preferences", e)
        } catch (e: SerializationException) {
            throw CorruptionException("Unable to parse preferences", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Unable to parse preferences", e)
        }
    }

    override suspend fun writeTo(t: StoredPreferences, output: OutputStream) {
        val plaintext = json.encodeToString(StoredPreferences.serializer(), t).encodeToByteArray()
        output.write(cipher.encrypt(plaintext, AAD))
    }

    private companion object {
        val AAD = "expense-tracking-preferences".toByteArray()
    }
}
