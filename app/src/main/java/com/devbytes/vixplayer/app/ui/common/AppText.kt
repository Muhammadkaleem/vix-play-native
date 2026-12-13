package com.devbytes.vixplayer.app.ui.common

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * Translated text for code outside composables: ViewModel messages, notifications, enum labels
 * and the pure rule files. Composables use `stringResource` / `pluralStringResource` instead.
 *
 * Reads the application's resources at call time, so a language change (the activity is
 * recreated) shows up on the next read. Never store the result in a field that outlives a screen.
 *
 * JVM unit tests have no Android resources: they install [EnglishStrings] (test sources), which
 * reads the real `values/strings.xml`, so tests still check the English wording.
 */
object AppText {
    /** Looks up a string; `args` is empty for plain strings. */
    fun interface Resolver {
        fun string(@StringRes id: Int, args: Array<out Any>): String
        fun plural(@PluralsRes id: Int, count: Int, args: Array<out Any>): String =
            error("plurals not supported by this resolver")
    }

    @Volatile private var resolver: Resolver? = null

    fun init(context: Context) {
        val app = context.applicationContext
        resolver = object : Resolver {
            override fun string(id: Int, args: Array<out Any>): String =
                if (args.isEmpty()) app.getString(id) else app.getString(id, *args)

            override fun plural(id: Int, count: Int, args: Array<out Any>): String =
                app.resources.getQuantityString(id, count, *args)
        }
    }

    /** For tests. */
    fun install(resolver: Resolver) {
        this.resolver = resolver
    }

    fun get(@StringRes id: Int, vararg args: Any): String =
        checkNotNull(resolver) { "AppText.init wasn't called" }.string(id, args)

    /** A count-dependent string; [args] default to the count itself. */
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        checkNotNull(resolver) { "AppText.init wasn't called" }
            .plural(id, count, if (args.isEmpty()) arrayOf(count) else args)
}
