package com.devbytes.vixplayer.app.ui.splash

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.ui.common.AccessBenefits
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.devbytes.vixplayer.app.ui.common.MediaAccess
import com.devbytes.vixplayer.app.ui.common.MediaKind
import com.devbytes.vixplayer.app.ui.common.rememberMediaAccessRequest
import com.devbytes.vixplayer.app.ui.theme.DarkContentPrimary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.VixPlayWordmark
import com.devbytes.vixplayer.app.ui.theme.BrandStart
import com.devbytes.vixplayer.app.ui.theme.DarkAccent
import com.devbytes.vixplayer.app.ui.theme.DarkBackground
import com.devbytes.vixplayer.app.ui.theme.DarkContentSecondary
import com.devbytes.vixplayer.app.ui.theme.OnAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Half the height of the splash's logo block (120 dp mark + gap + wordmark). */
private val LOGO_HALF_HEIGHT: Dp = 100.dp

@Composable
fun SplashScreen(
    onNavigateToLibrary: () -> Unit,
    autoRequest: Boolean = true,
    viewModel: SplashViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val permissionGranted by viewModel.permissionGranted.collectAsStateWithLifecycle()
    // First launch without video access: a short "Find your videos" screen, then the system dialog
    // for video only. Every other launch goes straight in, with or without access: Home, the Video
    // tab and the Audio tab each say what's missing and offer to ask. (Asking for video, music and
    // notifications at once before anything showed, with no way past a refusal, lost about a
    // quarter of new users at this screen.)
    var showIntro by remember { mutableStateOf(false) }
    var showProgress by remember { mutableStateOf(false) }
    var navigated by remember { mutableStateOf(false) }
    val enter = {
        if (!navigated) {
            navigated = true
            onNavigateToLibrary()
        }
    }

    val requestVideo = rememberMediaAccessRequest(MediaKind.VIDEO, from = "splash") {
        viewModel.checkPermission()
        enter()
    }

    // Suppressed during an external open: the graph routes straight to the player and the
    // intent already granted read access, so no storage permission is needed.
    LaunchedEffect(autoRequest, permissionGranted) {
        if (!autoRequest || showIntro) return@LaunchedEffect
        if (permissionGranted || MediaAccess.introDone(context)) {
            enter()
        } else {
            showIntro = true
            Analytics.log(context, Analytics.FIRST_RUN_INTRO, "action" to "shown")
        }
    }

    // PRD: no progress indicator unless init takes longer than 400ms.
    LaunchedEffect(Unit) {
        delay(400)
        showProgress = true
    }

    // Brand entrance motion — logo settles with a soft spring, content fades in.
    val logoScale = remember { Animatable(0.82f) }
    val contentAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { contentAlpha.animateTo(1f, tween(durationMillis = 450)) }
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow,
            ),
        )
    }

    val isTv = LocalIsTv.current
    val density = LocalDensity.current
    // Height of the first-run intro at the bottom, so the logo can move up clear of it.
    var introHeight by remember { mutableStateOf(0.dp) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground),
        contentAlignment = Alignment.Center,
    ) {
        // The benefit list needs room: not on TV (a TV screen is only ~540 dp tall) or short phones.
        val showBenefits = !isTv && maxHeight >= 640.dp
        // Ambient brand backglow behind the mark.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(BrandStart.copy(alpha = 0.22f), Color.Transparent),
                    ),
                ),
        )

        // Lifts the logo while the first-run intro sits under it, so the two never overlap. The
        // logo block is ~200 dp tall and centred; padding it by `lift` moves it up by lift / 2.
        val neededLift = (introHeight + LOGO_HALF_HEIGHT + 16.dp) * 2 - maxHeight
        val maxLift = (maxHeight - LOGO_HALF_HEIGHT * 2 - 32.dp).coerceAtLeast(0.dp)
        val targetLift = if (showIntro) neededLift.coerceIn(220.dp.coerceAtMost(maxLift), maxLift) else 0.dp
        val logoLift by animateDpAsState(targetLift, label = "logoLift")
        Column(
            modifier = Modifier
                .padding(bottom = logoLift)
                .graphicsLayer { alpha = contentAlpha.value },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier
                    .size(120.dp)
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                    },
            )
            Spacer(Modifier.height(16.dp))
            VixPlayWordmark(fontSize = 44.sp, wave = false)
        }

        // Delayed init indicator — only while waiting, never under the first-run intro.
        AnimatedVisibility(
            visible = showProgress && !permissionGranted && !showIntro,
            enter = fadeIn(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 64.dp),
        ) {
            CircularProgressIndicator(
                color = DarkAccent,
                strokeWidth = 3.dp,
                modifier = Modifier.size(28.dp),
            )
        }

        if (showIntro) {
            FirstRunIntro(
                onAllow = {
                    MediaAccess.markIntroDone(context)
                    Analytics.log(context, Analytics.FIRST_RUN_INTRO, "action" to "allow")
                    requestVideo()
                },
                onNotNow = {
                    MediaAccess.markIntroDone(context)
                    Analytics.log(context, Analytics.FIRST_RUN_INTRO, "action" to "not_now")
                    enter()
                },
                showBenefits = showBenefits,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { introHeight = with(density) { it.height.toDp() } },
            )
        }
    }
}

/**
 * Says why VixPlay wants video access before Android asks. Sits on the splash's dark brand
 * background (the splash is dark in every theme), so it uses the splash's own colours.
 */
@Composable
private fun FirstRunIntro(
    onAllow: () -> Unit,
    onNotNow: () -> Unit,
    showBenefits: Boolean,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    val allowFocus = remember { FocusRequester() }
    LaunchedEffect(isTv) { if (isTv) runCatching { allowFocus.requestFocus() } }
    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.first_run_title),
            style = MaterialTheme.typography.titleLarge,
            color = DarkContentPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.first_run_body),
            style = MaterialTheme.typography.bodyMedium,
            color = DarkContentSecondary,
            textAlign = TextAlign.Center,
        )
        if (showBenefits) {
            Spacer(Modifier.height(20.dp))
            AccessBenefits(
                textColor = DarkContentPrimary,
                mutedColor = DarkContentSecondary,
                accentColor = DarkAccent,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onAllow,
            colors = ButtonDefaults.buttonColors(containerColor = DarkAccent, contentColor = OnAccent),
            modifier = Modifier.fillMaxWidth().focusRequester(allowFocus),
        ) {
            Text(stringResource(R.string.allow_access))
        }
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onNotNow, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.not_now), color = DarkContentSecondary)
        }
    }
}
