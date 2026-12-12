package com.devbytes.vixplayer.app.ui.settings

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.screenInsets

private data class OssLicense(val name: String, val license: String)

// Third-party libraries actually declared in the build (see gradle/libs.versions.toml).
// FFmpeg: the Media3 audio-decoder extension in app/libs, built LGPL-only
// (scripts/build-ffmpeg-aar.sh records the exact configuration, source and linking).
private val OSS_LICENSES = listOf(
    OssLicense("Jetpack Compose", "Apache License 2.0"),
    OssLicense("FFmpeg (audio decoders)", "LGPL 2.1 or later — source at ffmpeg.org"),
    OssLicense("AndroidX Media3 (ExoPlayer)", "Apache License 2.0"),
    OssLicense("libass (styled subtitles)", "ISC License — source at github.com/libass/libass"),
    OssLicense(
        "FriBidi, HarfBuzz, FreeType, Fontconfig, Expat, libunibreak (inside libass)",
        "LGPL 2.1 (FriBidi) · MIT (HarfBuzz, Expat) · MIT-style (Fontconfig) · FreeType License · zlib (libunibreak)",
    ),
    OssLicense("ass-media / ass-kt", "MIT License"),
    OssLicense("AndroidX Navigation Compose", "Apache License 2.0"),
    OssLicense("AndroidX Room", "Apache License 2.0"),
    OssLicense("AndroidX DataStore", "Apache License 2.0"),
    OssLicense("Dagger Hilt", "Apache License 2.0"),
    OssLicense("Coil", "Apache License 2.0"),
    OssLicense("Tencent MMKV", "BSD 3-Clause License"),
    OssLicense("Kotlin & Coroutines", "Apache License 2.0"),
    OssLicense("Rubik, Kaushan Script, Quicksand and JetBrains Mono (fonts)", "SIL Open Font License 1.1"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutProScreen(
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.vixplay),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (versionName.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.version, versionName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.open_source_licenses),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            items(OSS_LICENSES) { entry ->
                ListItem(
                    headlineContent = { Text(entry.name) },
                    supportingContent = {
                        Text(
                            text = entry.license,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                )
            }
        }
    }
}
