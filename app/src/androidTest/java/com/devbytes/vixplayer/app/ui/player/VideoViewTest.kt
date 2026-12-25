package com.devbytes.vixplayer.app.ui.player

import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.devbytes.vixplayer.app.player.subtitle.LiftedSubtitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The slimmed-down PlayerView ([newVideoView]) still has what the player relies on: Media3 finds
 * these views by id in our layout, so a Media3 update that renames or needs another one shows here.
 */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class VideoViewTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun view(): PlayerView = newVideoView(instrumentation.targetContext)

    @Test fun hasThePictureAndItsFrame() = onMain {
        val view = view()
        assertTrue(view.videoSurfaceView is SurfaceView)
        assertTrue(view.videoSurfaceView?.parent is AspectRatioFrameLayout)
        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, view.resizeMode)
    }

    @Test fun hasNoneOfTheStockControls() = onMain {
        val view = view()
        assertFalse(view.useController)
        assertNull(view.findViewById<View>(androidx.media3.ui.R.id.exo_controller))
    }

    @Test fun subtitlesAreDrawnByOurOwnView() = onMain {
        val view = view()
        val player = ExoPlayer.Builder(instrumentation.targetContext).build()
        try {
            view.player = player
            val stock = view.subtitleView
            assertNotNull(stock)
            val lifted = LiftedSubtitles(view, player)
            val frame = stock!!.parent as ViewGroup
            // Ours sits right above the stock one, which is hidden.
            assertEquals(View.GONE, stock.visibility)
            assertTrue(frame.getChildAt(frame.indexOfChild(stock) + 1) is SubtitleView)
            (lifted as Player.Listener).onCues(CueGroup(listOf(Cue.Builder().setText("Hello").build()), 0L))
            lifted.release()
            assertEquals(View.VISIBLE, stock.visibility)
        } finally {
            view.player = null
            player.release()
        }
    }
}
