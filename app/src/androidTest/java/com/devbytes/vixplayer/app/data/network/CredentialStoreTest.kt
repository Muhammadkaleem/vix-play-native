package com.devbytes.vixplayer.app.data.network

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The password file as a restore from another phone leaves it: present, but encrypted with a
 * key this phone doesn't have. The store must start fresh instead of crashing, and keep what's
 * saved afterwards.
 */
@RunWith(AndroidJUnit4::class)
class CredentialStoreTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @After fun cleanUp() {
        context.deleteSharedPreferences("network_credentials")
    }

    @Test fun anUnreadableFileIsReplacedNotACrash() {
        context.getSharedPreferences("network_credentials", Context.MODE_PRIVATE).edit()
            .putString("__androidx_security_crypto_encrypted_prefs_key_keyset__", "bm90IGEga2V5c2V0")
            .putString("__androidx_security_crypto_encrypted_prefs_value_keyset__", "bm90IGEga2V5c2V0")
            .putString("AQx1c2VyLXBhc3N3b3Jk", "c2VjcmV0")
            .commit()

        val store = CredentialStore(context)
        assertNull(store.getPassword(7))
        store.setPassword(7, "hunter2")
        assertEquals("hunter2", store.getPassword(7))

        // Saved to the fresh file, not just kept in memory.
        assertEquals("hunter2", CredentialStore(context).getPassword(7))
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
}
