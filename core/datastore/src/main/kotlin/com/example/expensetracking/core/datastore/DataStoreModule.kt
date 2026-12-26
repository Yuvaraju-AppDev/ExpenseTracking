package com.example.expensetracking.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import com.example.expensetracking.core.common.AppDispatcher
import com.example.expensetracking.core.common.Dispatcher
import com.example.expensetracking.core.security.KeystoreCipher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DataStoreModule {

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
        @Dispatcher(AppDispatcher.IO) ioDispatcher: CoroutineDispatcher,
        cipher: KeystoreCipher,
    ): DataStore<StoredPreferences> = DataStoreFactory.create(
        serializer = EncryptedPreferencesSerializer(cipher),
        // If the file can't be decrypted (e.g. key was wiped) fall back to secure defaults.
        corruptionHandler = ReplaceFileCorruptionHandler { StoredPreferences() },
        scope = CoroutineScope(ioDispatcher + SupervisorJob()),
        produceFile = { context.dataStoreFile("secure_preferences.enc") },
    )
}
