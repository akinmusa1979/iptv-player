package com.example.iptvplayer

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AColor
import android.os.Build
import android.util.Rational
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    ) { Text(text, maxLines = 1) }
}

@Composable
fun PlayerScreen(
    channel: Channel,
    subtitle: android.net.Uri?,
    subtitleSize: Float,
    prefs: Prefs,
    isFav: Boolean,
    inPip: Boolean,
    onBack: () -> Unit,
    onSubtitle: () -> Unit,
    onFav: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val exo = remember { ExoPlayer.Builder(ctx).build() }

    var overlay by remember { mutableStateOf(true) }
    var isLive by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var speedIdx by remember { mutableStateOf(1) }
    var sleepIdx by remember { mutableStateOf(0) }
    val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
    val sleepSteps = listOf(0, 15, 30, 60, 90)

    // VOD içeriklerde kaldığı yeri kaydeder.
    fun saveProgress() {
        val uri = exo.currentMediaItem?.localConfiguration?.uri?.toString() ?: return
        if (exo.isCurrentMediaItemLive) return
        val duration = exo.duration
        val pos = exo.currentPosition
        prefs.savePosition(uri, if (duration != C.TIME_UNSET && pos > duration - 15_000) 0L else pos)
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = e.message ?: "Yayın açılamadı"
            }

            override fun onEvents(p: Player, events: Player.Events) {
                isLive = p.isCurrentMediaItemLive
                if (p.playbackState == Player.STATE_READY) error = null
            }
        }
        exo.addListener(listener)
        onDispose {
            saveProgress()
            exo.removeListener(listener)
            exo.release()
        }
    }

    // Tam ekran: durum çubuğunu gizle, çıkınca yönü serbest bırak.
    DisposableEffect(Unit) {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Kanal veya altyazı değişince yeniden hazırla; altyazı eklenince konumu koru.
    LaunchedEffect(channel.url, subtitle) {
        val currentUri = exo.currentMediaItem?.localConfiguration?.uri?.toString()
        val sameStream = currentUri == channel.url
        if (!sameStream && currentUri != null) saveProgress()
        val position: Long = if (sameStream) {
            exo.currentPosition
        } else {
            prefs.position(channel.url).takeIf { it > 10_000 } ?: 0L
        }

        val item = MediaItem.Builder().setUri(channel.url).apply {
            if (subtitle != null) {
                setSubtitleConfigurations(
                    listOf(
                        MediaItem.SubtitleConfiguration.Builder(subtitle)
                            .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    )
                )
            }
        }.build()
        error = null
        exo.setMediaItem(item, position)
        exo.setPlaybackSpeed(speeds[speedIdx])
        exo.prepare()
        exo.playWhenReady = true
    }

    // Uyku zamanlayıcısı
    LaunchedEffect(sleepIdx) {
        val minutes = sleepSteps[sleepIdx]
        if (minutes > 0) {
            delay(minutes * 60_000L)
            exo.pause()
            sleepIdx = 0
        }
    }

    fun enterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                activity.enterPictureInPictureMode(
                    PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                )
            } catch (_: Exception) {
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                PlayerView(c).apply {
                    player = exo
                    keepScreenOn = true
                    subtitleView?.setStyle(
                        CaptionStyleCompat(
                            AColor.WHITE, AColor.TRANSPARENT, AColor.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_OUTLINE, AColor.BLACK, null
                        )
                    )
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { v -> overlay = (v == View.VISIBLE) }
                    )
                }
            },
            update = {
                it.subtitleView?.setFractionalTextSize(subtitleSize)
                it.useController = !inPip
            }
        )

        if (overlay && !inPip) {
            Column(
                Modifier.fillMaxWidth().background(Color(0x88000000)).statusBarsPadding().padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("\u2190 Geri", onBack)
                    Text(
                        channel.name,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Pill(if (isFav) "\u2605" else "\u2606", onFav)
                    Pill(if (subtitle == null) "Altyazı" else "Altyazı \u2713", onSubtitle)
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Pill("\u23EE Önceki", onPrev)
                    Pill("Sonraki \u23ED", onNext)
                    if (!isLive) {
                        Pill(speeds[speedIdx].toString().removeSuffix(".0") + "x") {
                            speedIdx = (speedIdx + 1) % speeds.size
                            exo.setPlaybackSpeed(speeds[speedIdx])
                        }
                    }
                    val sleepMin = sleepSteps[sleepIdx]
                    Pill(if (sleepMin == 0) "Uyku" else "Uyku $sleepMin dk") {
                        sleepIdx = (sleepIdx + 1) % sleepSteps.size
                    }
                    Pill("Döndür") {
                        val portrait = activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
                        activity.requestedOrientation = if (portrait) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        }
                    }
                    Pill("Küçük pencere") { enterPip() }
                }
            }
        }

        error?.let { msg ->
            Column(
                Modifier.align(Alignment.Center).background(Color(0xCC000000)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Yayın oynatılamadı", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text(msg, color = Color.LightGray, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Yeniden dene") { error = null; exo.prepare(); exo.playWhenReady = true }
                    Pill("Sonraki kanal", onNext)
                }
            }
        }
    }
}
