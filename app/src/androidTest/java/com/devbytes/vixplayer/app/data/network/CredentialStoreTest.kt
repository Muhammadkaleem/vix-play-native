package com.devbytes.vixplayer.app.data.network

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Share passwords: Keystore-encrypted, moved over from the old EncryptedSharedPreferences file
 * once, and a file that can't be read here (restored from another phone) means "enter the
 * password again", never a crash.
 */
@RunWith(AndroidJUnit4::class)
class CredentialStoreTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun prefsFile(name: String) = File(context.applicationInfo.dataDir, "shared_prefs/$name.xml")

    @Before @After fun cleanUp() {
        context.deleteSharedPreferences(CredentialStore.FILE)
        context.deleteSharedPreferences(CredentialStore.LEGACY_FILE)
    }

    @Test fun passwordsRoundTrip() {
        val store = CredentialStore(context)
        store.setPassword(1, "a")
        store.setPassword(2, "b")
        store.removePassword(1)
        val reopened = CredentialStore(context)
        assertNull(reopened.getPassword(1))
        assertEquals("b", reopened.getPassword(2))
    }

    @Test fun passwordsAreNotStoredInPlainText() {
        CredentialStore(context).setPassword(3, "hunter2-plain")
        val raw = context.getSharedPreferences(CredentialStore.FILE, Context.MODE_PRIVATE).all
        assertTrue(raw.containsKey("pw_3"))
        assertFalse(raw.values.any { (it as? String)?.contains("hunter2") == true })
    }

    @Test fun oldPasswordsAreMovedOnceAndTheOldFileDeleted() {
        LegacyCredentials.writeForTest(context, CredentialStore.LEGACY_FILE, mapOf("pw_7" to "hunter2", "pw_9" to "letmein"))
        assertTrue(prefsFile(CredentialStore.LEGACY_FILE).exists())

        val store = CredentialStore(context)
        assertEquals("hunter2", store.getPassword(7))
        assertEquals("letmein", store.getPassword(9))
        assertFalse(prefsFile(CredentialStore.LEGACY_FILE).exists())
        // Kept in the new file, not just in memory.
        assertEquals("hunter2", CredentialStore(context).getPassword(7))
    }

    @Test fun anUnreadableOldFileIsDroppedNotACrash() {
        context.getSharedPreferences(CredentialStore.LEGACY_FILE, Context.MODE_PRIVATE).edit()
            .putString("__androidx_security_crypto_encrypted_prefs_key_keyset__", "bm90IGEga2V5c2V0")
            .putString("__androidx_security_crypto_encrypted_prefs_value_keyset__", "bm90IGEga2V5c2V0")
            .putString("AQx1c2VyLXBhc3N3b3Jk", "c2VjcmV0")
            .commit()

        val store = CredentialStore(context)
        assertNull(store.getPassword(7))
        assertFalse(prefsFile(CredentialStore.LEGACY_FILE).exists())
        store.setPassword(7, "hunter2")
        assertEquals("hunter2", CredentialStore(context).getPassword(7))
    }

    @Test fun aPasswordFromAnotherPhoneReadsAsMissing() {
        // What a restored file looks like here: values sealed with a key this phone doesn't have.
        context.getSharedPreferences(CredentialStore.FILE, Context.MODE_PRIVATE).edit()
            .putString("pw_5", "AAAAAAAAAAAAAAAAcmFuZG9tIGJ5dGVzIGZyb20gZWxzZXdoZXJl")
            .commit()
        val store = CredentialStore(context)
        assertNull(store.getPassword(5))
        assertFalse(context.getSharedPreferences(CredentialStore.FILE, Context.MODE_PRIVATE).contains("pw_5"))
        store.setPassword(5, "new")
        assertEquals("new", CredentialStore(context).getPassword(5))
    }
}
