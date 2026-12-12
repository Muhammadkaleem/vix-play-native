package com.devbytes.vixplayer.app.data.network

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores share passwords in EncryptedSharedPreferences, keyed by server id — never in
 * the Room DB (which is plaintext and included in backups). Mirrors the JWT decision from
 * the subtitle-search grill: credentials go here, not in a queryable table.
 *
 * The file is encrypted with a Keystore key that never leaves the phone, so a copy of it
 * on another phone (a restore, or an old backup from before the backup rules excluded it)
 * can't be read: opening it throws. That file is then deleted and a fresh one made — the
 * passwords are gone, and the share asks for its password again. If even a fresh file
 * can't be made (a broken Keystore on some devices), passwords live in memory only.
 */
@Singleton
class CredentialStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs: SharedPreferences? by lazy {
        open() ?: run {
            Log.w(TAG, "credentials unreadable (restored from another device?); starting fresh")
            context.deleteSharedPreferences(FILE)
            open()
        }
    }

    /** Used when the encrypted file can't be opened at all; lost when the app closes. */
    private val memory = mutableMapOf<String, String>()

    private fun open(): SharedPreferences? = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        ).also { it.all } // decrypts every entry, so a bad file fails here and not later
    }.onFailure { FirebaseCrashlytics.getInstance().recordException(it) }.getOrNull()

    fun setPassword(serverId: Long, password: String) {
        val p = prefs
        if (p == null) memory[key(serverId)] = password
        else runCatching { p.edit().putString(key(serverId), password).apply() }
            .onFailure { memory[key(serverId)] = password }
    }

    fun getPassword(serverId: Long): String? =
        memory[key(serverId)] ?: prefs?.let { p -> runCatching { p.getString(key(serverId), null) }.getOrNull() }

    fun removePassword(serverId: Long) {
        memory.remove(key(serverId))
        prefs?.let { p -> runCatching { p.edit().remove(key(serverId)).apply() } }
    }

    private fun key(serverId: Long) = "pw_$serverId"

    private companion object {
        const val TAG = "CredentialStore"
        const val FILE = "network_credentials"
    }
}
