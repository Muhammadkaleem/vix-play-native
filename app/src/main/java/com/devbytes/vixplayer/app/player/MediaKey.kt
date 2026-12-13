package com.devbytes.vixplayer.app.player

import java.net.URI
import java.security.MessageDigest

/**
 * What a played URI is keyed by for its resume position and per-file settings.
 *
 * Only a MediaStore URI (`content://media/…/<id>`) has a MediaStore id. Every other URI —
 * a stream, a share, a file another app hands over (`content://…downloads…/document/1234`) —
 * is keyed by a hash of the URI instead. Reading "the last path segment as a number" for
 * those used to give a stream ending in a number the id of an unrelated local video, so it
 * read and overwrote that video's resume point.
 *
 * Pure (no Android types), so it's unit-tested on the JVM.
 */
object MediaKey {

    /** The MediaStore id of a `content://media/…/<id>` URI; null for anything else. */
    fun mediaStoreIdOf(uri: String): Long? {
        val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
        if (parsed.scheme != "content" || parsed.authority != "media") return null
        return parsed.path?.substringAfterLast('/')?.toLongOrNull()
    }

    /**
     * A stable key for any other URI: a SHA-256 of it, so credentials in a URL
     * (`smb://user:pass@…`) never end up in storage or backups.
     */
    fun streamKeyOf(uri: String): String =
        MessageDigest.getInstance("SHA-256").digest(uri.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(32)
}
