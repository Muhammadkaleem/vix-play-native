package com.devbytes.vixplayer.app.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.devbytes.vixplayer.app.BuildConfig

/** The store this build ships through: Google Play, or the Amazon Appstore for the amazon flavour. */
object StoreListing {
    val isAmazon: Boolean get() = BuildConfig.FLAVOR == "amazon"

    /**
     * Opens VixPlay's page in its store app, or in the browser when the store app isn't there.
     * Unlike Play's in-app review card this always opens, so it's the user's own way to rate.
     */
    fun open(context: Context): Boolean {
        val pkg = context.packageName
        val (app, web) = if (isAmazon) {
            "amzn://apps/android?p=$pkg" to "https://www.amazon.com/gp/mas/dl/android?p=$pkg"
        } else {
            "market://details?id=$pkg" to "https://play.google.com/store/apps/details?id=$pkg"
        }
        return listOf(app, web).any { url ->
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }
}
