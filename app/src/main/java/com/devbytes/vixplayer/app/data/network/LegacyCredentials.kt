package com.devbytes.vixplayer.app.data.network

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Reads share passwords saved by 3.5.0 and earlier in androidx.security's EncryptedSharedPreferences
 * (the library is deprecated). [CredentialStore] calls it once to move them to its own
 * Keystore-encrypted file. Remove this file and the `security-crypto` dependency once nearly
 * everyone has updated past that release: anyone who skipped it just enters share passwords
 * again.
 */
@Suppress("DEPRECATION")
internal object LegacyCredentials {
    /** Every string in the old file; throws if it can't be decrypted on this phone. */
    fun readAll(context: Context, file: String): Map<String, String> {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val prefs = EncryptedSharedPreferences.create(
            context,
            file,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        return prefs.all.mapNotNull { (name, value) -> (value as? String)?.let { name to it } }.toMap()
    }

    /** For tests: writes passwords the way 3.5.0 and earlier did. */
    fun writeForTest(context: Context, file: String, values: Map<String, String>) {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val prefs = EncryptedSharedPreferences.create(
            context,
            file,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        prefs.edit().apply { values.forEach { (k, v) -> putString(k, v) } }.commit()
    }
}
