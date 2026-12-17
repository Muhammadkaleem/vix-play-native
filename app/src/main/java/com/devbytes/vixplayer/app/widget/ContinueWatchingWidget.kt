package com.devbytes.vixplayer.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.devbytes.vixplayer.app.MainActivity
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.shortcuts.AppShortcuts
import com.devbytes.vixplayer.app.ui.dashboard.remainingLabel
import com.devbytes.vixplayer.app.ui.theme.DarkAccent
import com.devbytes.vixplayer.app.ui.theme.DarkContentPrimary
import com.devbytes.vixplayer.app.ui.theme.DarkContentSecondary
import com.devbytes.vixplayer.app.ui.theme.DarkSheet
import com.devbytes.vixplayer.app.ui.theme.LightAccent
import com.devbytes.vixplayer.app.ui.theme.LightContentPrimary
import com.devbytes.vixplayer.app.ui.theme.LightContentSecondary
import com.devbytes.vixplayer.app.ui.theme.LightSheet
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun continueWatchingSource(): ContinueWatchingSource
}

/**
 * "Continue watching" home-screen widget: the video Home would continue, at the frame where it
 * was left, with the time left and a progress bar. A tap resumes it in the player with Home
 * beneath. Two layouts: a row for short widgets, a card with a large picture once it's tall.
 *
 * Follows the system's light/dark setting (a widget can't see the app's theme choice); colours
 * come from the app's theme tokens. Text uses the launcher's system font: home-screen widgets
 * can't load the app's Rubik.
 */
class ContinueWatchingWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(ROW, CARD))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val source = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            .continueWatchingSource()
        val item = runCatching { source.current() }.getOrNull()
        val frame = item?.let { withContext(Dispatchers.IO) { frameAt(context, it) } }
        provideContent { WidgetContent(item, frame) }
    }

    companion object {
        private val ROW = DpSize(180.dp, 64.dp)
        private val CARD = DpSize(200.dp, 150.dp)

        suspend fun updateAll(context: Context) = ContinueWatchingWidget().updateAll(context)

        /** The frame at the saved position, 16:9 with rounded corners (rounded here, since
         *  Glance only rounds images itself on Android 12+). Null if the file can't be read. */
        internal fun frameAt(context: Context, item: ContinueItem): Bitmap? = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(item.uri))
                val us = item.positionMs * 1000
                val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 480)
                } else {
                    retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } ?: return@runCatching null
                roundedCrop(raw, 480, 270, 22f)
            } finally {
                retriever.release()
            }
        }.getOrNull()

        private fun roundedCrop(src: Bitmap, w: Int, h: Int, radius: Float): Bitmap {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
            val matrix = android.graphics.Matrix().apply {
                setScale(scale, scale)
                postTranslate((w - src.width * scale) / 2f, (h - src.height * scale) / 2f)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(matrix) }
            }
            Canvas(out).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, paint)
            if (src !== out) src.recycle()
            return out
        }
    }
}

class ContinueWatchingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ContinueWatchingWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Analytics.log(context, "widget_added", "widget" to "continue_watching")
    }
}

private val textPrimary = ColorProvider(day = LightContentPrimary, night = DarkContentPrimary)
private val textSecondary = ColorProvider(day = LightContentSecondary, night = DarkContentSecondary)
private val trackColor = ColorProvider(day = LightSheet, night = DarkSheet)
private val accent = ColorProvider(day = LightAccent, night = DarkAccent)

@Composable
private fun WidgetContent(item: ContinueItem?, frame: Bitmap?) {
    val context = LocalContext.current
    val tall = LocalSize.current.height >= 150.dp
    val open = if (item != null) {
        AppShortcuts.resumeIntent(context, item.uri, AppShortcuts.SOURCE_WIDGET)
    } else {
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_background))
            .clickable(actionStartActivity(open))
            .padding(12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        when {
            item == null -> Empty()
            tall -> Card(item, frame)
            else -> CompactRow(item, frame)
        }
    }
}

@Composable
private fun Empty() {
    val context = LocalContext.current
    Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            context.getString(R.string.widget_nothing_title),
            style = TextStyle(color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(2.dp))
        Text(
            context.getString(R.string.widget_nothing_body),
            style = TextStyle(color = textSecondary, fontSize = 12.sp),
            maxLines = 2,
        )
    }
}

@Composable
private fun CompactRow(item: ContinueItem, frame: Bitmap?) {
    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Thumbnail(frame, GlanceModifier.width(96.dp).height(54.dp))
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Details(item)
        }
        Spacer(GlanceModifier.width(8.dp))
        PlayDisc(36)
    }
}

@Composable
private fun Card(item: ContinueItem, frame: Bitmap?) {
    val context = LocalContext.current
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Text(
            context.getString(R.string.continue_watching_2),
            style = TextStyle(color = textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(6.dp))
        Box(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            contentAlignment = Alignment.Center,
        ) {
            Thumbnail(frame, GlanceModifier.fillMaxSize())
            PlayDisc(44)
        }
        Spacer(GlanceModifier.height(8.dp))
        Details(item)
    }
}

@Composable
private fun Details(item: ContinueItem) {
    Text(
        item.title,
        style = TextStyle(color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium),
        maxLines = 1,
    )
    Spacer(GlanceModifier.height(4.dp))
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(
            progress = item.progress,
            modifier = GlanceModifier.defaultWeight().height(4.dp),
            color = accent,
            backgroundColor = trackColor,
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            remainingLabel(item.positionMs, item.durationMs),
            style = TextStyle(color = textSecondary, fontSize = 11.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun Thumbnail(frame: Bitmap?, modifier: GlanceModifier) {
    if (frame != null) {
        Image(
            provider = ImageProvider(frame),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // Android 12+ rounds the picture whatever its crop; older versions show the frame's own
            // rounded corners where the crop keeps them (the 16:9 row), square ones otherwise.
            modifier = modifier.cornerRadius(10.dp),
        )
    } else {
        Box(modifier = modifier.background(ImageProvider(R.drawable.widget_thumb_placeholder))) {}
    }
}

@Composable
private fun PlayDisc(sizeDp: Int) {
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier
            .size(sizeDp.dp)
            .background(ImageProvider(R.drawable.widget_play_disc))
            .semantics { contentDescription = context.getString(R.string.shortcut_resume_short) },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_play),
            contentDescription = null,
            modifier = GlanceModifier.size((sizeDp * 0.5f).dp),
        )
    }
}

