package com.devbytes.vixplayer.app.data.network

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores share passwords, keyed by server id — never in the Room DB (which is plaintext and
 * included in backups).
 *
 * Each password is encrypted with AES-256-GCM under a key in the Android Keystore
 * ([KEY_ALIAS]), which never leaves the phone, and stored as Base64(iv + ciphertext) in the
 * `share_passwords` preferences file; the entry's name is bound to it as associated data, so
 * a value can't be moved to another server. A copy of the file on another phone (a restore)
 * can't be decrypted there: such entries read as missing and are removed, and the share asks
 * for its password again. If the Keystore itself fails (broken on some devices), passwords
 * live in memory only.
 *
 * Up to 3.5.0 passwords were in `network_credentials` (androidx.security EncryptedSharedPreferences,
 * deprecated). They're moved here once, the first time the store is used, and that file is
 * deleted; [LegacyCredentials] is the only code still using the old library.
 */
@Singleton
class CredentialStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).also { migrateLegacy(it) }
    }

    /** Null when the Keystore can't give us a key; then nothing is written to disk. */
    private val key: SecretKey? by lazy {
        runCatching { loadOrCreateKey() }
            .onFailure { report("Keystore key unavailable; passwords kept in memory", it) }
            .getOrNull()
    }

    /** Used when the Keystore can't be used at all; lost when the app closes. */
    private val memory = mutableMapOf<String, String>()

    fun setPassword(serverId: Long, password: String) {
        val name = key(serverId)
        val sealed = key?.let { k -> runCatching { encrypt(k, name, password) }.getOrNull() }
        if (sealed == null) {
            memory[name] = password
        } else {
            memory.remove(name)
            prefs.edit().putString(name, sealed).apply()
        }
    }

    fun getPassword(serverId: Long): String? {
        val name = key(serverId)
        memory[name]?.let { return it }
        val sealed = prefs.getString(name, null) ?: return null
        val k = key ?: return null
        return runCatching { decrypt(k, name, sealed) }.getOrElse {
            // Encrypted with a key this phone doesn't have (restored from another phone), or damaged.
            Log.w(TAG, "a saved share password can't be read; it has to be entered again")
            prefs.edit().remove(name).apply()
            null
        }
    }

    fun removePassword(serverId: Long) {
        val name = key(serverId)
        memory.remove(name)
        prefs.edit().remove(name).apply()
    }

    /** Moves passwords from the old EncryptedSharedPreferences file, then deletes it. */
    private fun migrateLegacy(target: SharedPreferences) {
        val legacyFile = File(context.applicationInfo.dataDir, "shared_prefs/$LEGACY_FILE.xml")
        if (!legacyFile.exists()) return
        val old = runCatching { LegacyCredentials.readAll(context, LEGACY_FILE) }
            .onFailure { report("old credentials unreadable (restored from another device?); dropped", it) }
            .getOrDefault(emptyMap())
        val k = key
        if (k != null) {
            val editor = target.edit()
            old.forEach { (name, password) ->
                if (name.startsWith(PREFIX) && !target.contains(name)) {
                    runCatching { encrypt(k, name, password) }.getOrNull()?.let { editor.putString(name, it) }
                }
            }
            editor.commit()
        } else {
            old.forEach { (name, password) -> if (name.startsWith(PREFIX)) memory.putIfAbsent(name, password) }
        }
        context.deleteSharedPreferences(LEGACY_FILE)
        Log.i(TAG, "moved ${old.size} saved share password(s) to the Keystore store")
    }

    private fun report(message: String, error: Throwable) {
        Log.w(TAG, message, error)
        runCatching { FirebaseCrashlytics.getInstance().recordException(error) }
    }

    private fun key(serverId: Long) = "$PREFIX$serverId"

    companion object {
        private const val TAG = "CredentialStore"
        internal const val FILE = "share_passwords"
        internal const val LEGACY_FILE = "network_credentials"
        private const val PREFIX = "pw_"
        private const val KEY_ALIAS = "vixplay_share_passwords"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128

        private fun loadOrCreateKey(): SecretKey {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            return generator.generateKey()
        }

        private fun encrypt(key: SecretKey, name: String, plain: String): String {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.updateAAD(name.toByteArray(Charsets.UTF_8))
            val sealed = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(sealed, Base64.NO_WRAP)
        }

        private fun decrypt(key: SecretKey, name: String, value: String): String {
            val bytes = Base64.decode(value, Base64.NO_WRAP)
            require(bytes.size > IV_BYTES) { "too short" }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            cipher.updateAAD(name.toByteArray(Charsets.UTF_8))
            return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        }
    }
}
