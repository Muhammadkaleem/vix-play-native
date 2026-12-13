package com.devbytes.vixplayer.baselineprofile

import android.content.Intent
import android.net.Uri
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The paths almost every session takes: cold start to Home, the Video tab, and opening the
 * player. Media permissions are granted first so Home shows the library rather than the
 * permission screen; if the device has a video, the player is opened on it.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    private val pkg = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "com.devbytes.vixplayer.app"

    @Test
    fun generate() = rule.collect(packageName = pkg, includeInStartupProfile = true) {
        listOf("android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_AUDIO", "android.permission.POST_NOTIFICATIONS")
            .forEach { device.executeShellCommand("pm grant $pkg $it") }

        pressHome()
        startActivityAndWait()
        device.wait(Until.hasObject(By.text("Video")), 10_000)

        device.findObject(By.text("Video"))?.click()
        device.waitForIdle()
        device.findObject(By.text("Home"))?.click()
        device.waitForIdle()

        // The player, on the first video the device has (skipped on an empty device).
        val id = device.executeShellCommand(
            "content query --uri content://media/external/video/media --projection _id",
        ).lineSequence().mapNotNull { Regex("_id=(\\d+)").find(it)?.groupValues?.get(1) }.firstOrNull()
        if (id != null) {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse("content://media/external/video/media/$id"), "video/*")
                setClassName(pkg, "$pkg.MainActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivityAndWait(intent)
            Thread.sleep(4_000)
            device.pressBack()
        }
    }
}
