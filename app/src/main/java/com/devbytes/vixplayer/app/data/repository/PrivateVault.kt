package com.devbytes.vixplayer.app.data.repository

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/** A hidden item, listed by scanning the vault directory — never MediaStore. */
data class PrivateItem(
    val file: File,
    val displayName: String,
    val sizeBytes: Long,
) {
    /** file:// URI — ExoPlayer reads it directly; app-private, so no FileProvider needed. */
    val uri: Uri get() = Uri.fromFile(file)
}

/** What [PrivateVault.hide] did: the sources it copied, and how many didn't fit. */
data class HideResult(val copied: List<Uri>, val noSpace: Int)

/** Outcome of an unlock attempt. */
enum class UnlockResult { OK, WRONG, NO_PIN, LOCKED_OUT }

private val Context.vaultStore: DataStore<Preferences> by preferencesDataStore("private_vault")

/**
 * The private folder: a vault in app-private storage (`filesDir/private`), gated by a
 * locally-hashed PIN.
 *
 * **Why app-private, not "hide in place":** on API 30+ scoped storage, a file cannot be
 * hidden from other apps or from MediaStore without `MANAGE_EXTERNAL_STORAGE` (opt-in
 * power mode, gated by a Play Console declaration). App-private storage needs no
 * permission and is invisible to MediaStore by construction, so hidden items genuinely
 * never appear in the library, history, or system gallery — the PRD's actual guarantee.
 *
 * **What this is not:** encryption. The PIN gates *access*; a PIN is only ever *verified*,
 * never read back, so it is stored as a salted PBKDF2 hash. Someone with the unlocked
 * device and ADB/root can still reach the files — per-item encryption is the PRD's P2.
 * The vault is removed with the app on uninstall unless the user keeps the app's data — the
 * manifest's `hasFragileUserData` makes Android offer that choice (API 29+).
 */
@Singleton
class PrivateVault @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dir: File by lazy { File(context.filesDir, "private").apply { mkdirs() } }

    // ── PIN / recovery ────────────────────────────────────────────────────────

    /** True once a PIN has been set — drives setup vs. unlock. */
    suspend fun hasPin(): Boolean = context.vaultStore.data.first()[PIN_HASH] != null

    /**
     * Sets [pin] and returns a freshly generated recovery code to show **once**. Both are
     * stored only as salted hashes.
     */
    suspend fun setPin(pin: String): String = withContext(Dispatchers.IO) {
        val recovery = generateRecoveryCode()
        val (pinSalt, pinHash) = hash(pin)
        val (recSalt, recHash) = hash(recovery)
        context.vaultStore.edit {
            it[PIN_SALT] = pinSalt
            it[PIN_HASH] = pinHash
            it[REC_SALT] = recSalt
            it[REC_HASH] = recHash
        }
        recovery
    }

    suspend fun verifyPin(pin: String): UnlockResult = check(pin, PIN_SALT, PIN_HASH)

    /**
     * How long wrong PINs keep the vault shut, 0 when they don't. PIN and recovery-code tries
     * share the count; the first wrong ones cost nothing, then the wait grows ([pinLockoutMs]).
     */
    suspend fun lockoutRemainingMs(now: Long = System.currentTimeMillis()): Long {
        val prefs = context.vaultStore.data.first()
        return lockoutRemaining(
            now = now,
            lockedUntil = prefs[LOCKED_UNTIL] ?: 0L,
            lastFailAt = prefs[LAST_FAIL_AT] ?: 0L,
            failures = prefs[FAILED_TRIES] ?: 0,
        )
    }

    /** Verifies a recovery code; on success the caller lets the user set a new PIN. */
    suspend fun verifyRecovery(code: String): UnlockResult =
        check(code.trim().uppercase(), REC_SALT, REC_HASH)

    private suspend fun check(value: String, saltKey: Preferences.Key<String>, hashKey: Preferences.Key<String>): UnlockResult =
        withContext(Dispatchers.IO) {
            val prefs = context.vaultStore.data.first()
            val salt = prefs[saltKey] ?: return@withContext UnlockResult.NO_PIN
            val stored = prefs[hashKey] ?: return@withContext UnlockResult.NO_PIN
            val now = System.currentTimeMillis()
            if (lockoutRemainingMs(now) > 0) return@withContext UnlockResult.LOCKED_OUT
            val computed = hashWith(value, Base64.getDecoder().decode(salt))
            if (computed == stored) {
                context.vaultStore.edit {
                    it.remove(FAILED_TRIES)
                    it.remove(LOCKED_UNTIL)
                    it.remove(LAST_FAIL_AT)
                }
                UnlockResult.OK
            } else {
                context.vaultStore.edit {
                    val failures = (it[FAILED_TRIES] ?: 0) + 1
                    it[FAILED_TRIES] = failures
                    it[LAST_FAIL_AT] = now
                    it[LOCKED_UNTIL] = now + pinLockoutMs(failures)
                }
                UnlockResult.WRONG
            }
        }

    // ── File vault ────────────────────────────────────────────────────────────

    /**
     * Where each hidden file came from and what type it is, so unhiding puts it back in its
     * own folder with its real MIME type. One small file per item in `private/.meta/`, so it
     * stays with the vault (and out of cloud backup with it) — names of private videos must
     * not end up in a backed-up store.
     */
    private val metaDir: File get() = File(dir, ".meta").apply { mkdirs() }

    /**
     * Copies each source's bytes into the vault, returning the URIs successfully copied so
     * the caller can remove the public originals (through the consent-based delete path).
     * Copy-then-delete ordering: an interruption leaves the public copy intact. A file is
     * skipped, not started, when internal storage can't hold it with room to spare — the
     * vault is in internal storage, so filling it would leave the phone unable to work.
     */
    suspend fun hide(videos: List<VideoFile>): HideResult = withContext(Dispatchers.IO) {
        val copied = mutableListOf<Uri>()
        var noSpace = 0
        for (video in videos) {
            val size = video.sizeBytes.takeIf { it > 0 } ?: sizeOf(video.uri)
            if (!hasRoomFor(dir.usableSpace, size)) {
                noSpace++
                continue
            }
            val target = File(dir, "${System.currentTimeMillis()}_${video.name}")
            val ok = runCatching {
                val input = context.contentResolver.openInputStream(video.uri)
                    ?: error("can't open ${video.uri}")
                input.use { target.outputStream().use { out -> it.copyTo(out) } }
                val mime = context.contentResolver.getType(video.uri)
                    ?.takeIf { it.startsWith("video/") }
                    ?: mimeFromName(video.name)
                File(metaDir, target.name).writeText(
                    "${relativeFolderOf(video.path)}\n$mime",
                )
            }.isSuccess
            if (ok) copied.add(video.uri)
            else {
                runCatching { target.delete() }
                runCatching { File(metaDir, target.name).delete() }
            }
        }
        HideResult(copied, noSpace)
    }

    suspend fun list(): List<PrivateItem> = withContext(Dispatchers.IO) {
        (dir.listFiles()?.filter { it.isFile } ?: emptyList())
            .sortedByDescending { it.lastModified() }
            .map {
                PrivateItem(
                    file = it,
                    // Strip the timestamp prefix added at hide time.
                    displayName = it.name.substringAfter('_', it.name),
                    sizeBytes = it.length(),
                )
            }
    }

    /**
     * Restores an item to public storage — its own folder when it was in one MediaStore
     * accepts for videos, else Movies/ — then removes the vault copy. MediaStore renames
     * the copy if a file of that name is already there.
     */
    suspend fun unhide(item: PrivateItem): Boolean = withContext(Dispatchers.IO) {
        val (folder, mime) = metaOf(item)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, item.displayName)
            put(MediaStore.Video.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, restoreFolder(folder))
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val target = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext false
        runCatching {
            item.file.inputStream().use { input ->
                val output = resolver.openOutputStream(target) ?: error("can't write $target")
                output.use { input.copyTo(it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(target, ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }, null, null)
            }
        }.onFailure {
            runCatching { resolver.delete(target, null, null) }
            return@withContext false
        }
        File(metaDir, item.file.name).delete()
        item.file.delete()
    }

    /** Permanently removes an item from the vault (no public copy is made). */
    suspend fun delete(item: PrivateItem): Boolean = withContext(Dispatchers.IO) {
        File(metaDir, item.file.name).delete()
        item.file.delete()
    }

    private fun metaOf(item: PrivateItem): Pair<String?, String> {
        val lines = runCatching { File(metaDir, item.file.name).readLines() }.getOrDefault(emptyList())
        val folder = lines.getOrNull(0)?.takeIf { it.isNotBlank() }
        val mime = lines.getOrNull(1)?.takeIf { it.startsWith("video/") } ?: mimeFromName(item.displayName)
        return folder to mime
    }

    private fun sizeOf(uri: Uri): Long = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
    }.getOrNull()?.takeIf { it > 0 } ?: 0L

    // ── Hashing ───────────────────────────────────────────────────────────────

    private fun hash(value: String): Pair<String, String> {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return Base64.getEncoder().encodeToString(salt) to hashWith(value, salt)
    }

    private fun hashWith(value: String, salt: ByteArray): String {
        val spec = PBEKeySpec(value.toCharArray(), salt, ITERATIONS, KEY_LENGTH)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
        return Base64.getEncoder().encodeToString(key.encoded)
    }

    /** Grouped for readability: XXXX-XXXX, from an unambiguous alphabet (no 0/O/1/I). */
    private fun generateRecoveryCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rnd = SecureRandom()
        val chars = CharArray(8) { alphabet[rnd.nextInt(alphabet.length)] }
        return "${String(chars, 0, 4)}-${String(chars, 4, 4)}"
    }

    private companion object {
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val REC_SALT = stringPreferencesKey("recovery_salt")
        val REC_HASH = stringPreferencesKey("recovery_hash")
        val FAILED_TRIES = intPreferencesKey("failed_tries")
        val LOCKED_UNTIL = longPreferencesKey("locked_until")
        val LAST_FAIL_AT = longPreferencesKey("last_fail_at")
        const val ITERATIONS = 120_000
        const val KEY_LENGTH = 256
    }
}

/** Free space to leave on internal storage after a copy into the vault. */
/** Wrong tries allowed before the vault makes the user wait. */
internal const val FREE_PIN_TRIES = 5

/** The wait after [failures] wrong tries in a row: none for the first four, then 30 s, 1, 5, 15 and 60 min. */
internal fun pinLockoutMs(failures: Int): Long = when {
    failures < FREE_PIN_TRIES -> 0L
    failures == FREE_PIN_TRIES -> 30_000L
    failures == FREE_PIN_TRIES + 1 -> 60_000L
    failures == FREE_PIN_TRIES + 2 -> 5 * 60_000L
    failures == FREE_PIN_TRIES + 3 -> 15 * 60_000L
    else -> 60 * 60_000L
}

/**
 * What's left of a lockout. A clock set back past the last wrong try restarts the full wait,
 * so moving the date doesn't open the vault early.
 */
internal fun lockoutRemaining(now: Long, lockedUntil: Long, lastFailAt: Long, failures: Int): Long = when {
    failures < FREE_PIN_TRIES -> 0L
    now < lastFailAt -> pinLockoutMs(failures)
    else -> (lockedUntil - now).coerceAtLeast(0L)
}

/** True for a file:// URI inside the vault (`files/private`). Such files never show their name outside the app. */
fun isPrivateUri(context: Context, uri: String?): Boolean =
    isInsideDir(uri, File(context.filesDir, "private").absolutePath)

internal fun isInsideDir(uri: String?, dir: String): Boolean {
    if (uri == null || !uri.startsWith("file:")) return false
    // file:///a/b → /a/b (the vault's own URIs come from Uri.fromFile, so no host part).
    val path = uri.removePrefix("file:").trimStart('/').let { "/$it" }
        .substringBefore('?').substringBefore('#')
    if (path.split('/').any { it == ".." || it.equals("%2e%2e", ignoreCase = true) }) return false
    return path.startsWith(dir.trimEnd('/') + "/")
}

internal const val VAULT_SPARE_BYTES = 500L * 1024 * 1024

/** Whether [usable] bytes hold a file of [size] bytes and still leave [VAULT_SPARE_BYTES]. */
internal fun hasRoomFor(usable: Long, size: Long): Boolean = usable - size >= VAULT_SPARE_BYTES

/** "/storage/emulated/0/Movies/Trips/a.mp4" → "Movies/Trips"; null when it can't tell. */
internal fun relativeFolderOf(path: String): String? {
    // With a trailing slash, so a file at a volume's root ("/storage/emulated/0/") has no folder.
    val folder = path.substringBeforeLast('/', "") + "/"
    val volume = Regex("^/storage/(emulated/\\d+|(?!emulated/)[^/]+)/").find(folder) ?: return null
    return folder.substring(volume.range.last + 1).trim('/').ifBlank { null }
}

/**
 * Where to put an unhidden video: MediaStore only takes videos under DCIM, Movies or
 * Pictures, so a file from anywhere else (Download, WhatsApp, an app's folder) goes to Movies.
 */
internal fun restoreFolder(folder: String?): String {
    val top = folder?.substringBefore('/')
    return if (folder != null && top in setOf("DCIM", "Movies", "Pictures")) "$folder/" else "Movies/"
}

/** The video MIME type for a file name, for when nothing better is known. */
internal fun mimeFromName(name: String): String =
    when (name.substringAfterLast('.', "").lowercase()) {
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "avi" -> "video/x-msvideo"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "ts", "m2ts" -> "video/mp2t"
        "flv" -> "video/x-flv"
        "wmv" -> "video/x-ms-wmv"
        else -> "video/mp4"
    }
