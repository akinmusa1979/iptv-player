package com.example.iptvplayer

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color as AColor
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    ) { Text(text, maxLines = 1) }
}

@Composable
private fun TrackDialog(player: ExoPlayer, tracks: Tracks, type: Int, onDismiss: () -> Unit) {
    val groups = tracks.groups.filter { it.type == type }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (type == C.TRACK_TYPE_AUDIO) "Ses kanalı" else "Altyazı kanalı") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (type == C.TRACK_TYPE_TEXT) {
                    Text(
                        "Kapalı" + if (groups.none { it.isSelected }) "  \u2713" else "",
                        modifier = Modifier.fillMaxWidth().clickable {
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                            onDismiss()
                        }.padding(vertical = 12.dp)
                    )
                }
                if (groups.isEmpty()) Text("Kullanılabilir kanal yok", modifier = Modifier.padding(vertical = 12.dp))
                groups.forEach { g ->
                    for (i in 0 until g.length) {
                        val f = g.getTrackFormat(i)
                        val label = f.label
                            ?: f.language?.let { Locale(it).displayLanguage }
                            ?: "Kanal ${i + 1}"
                        Text(
                            label + if (g.isTrackSelected(i)) "  \u2713" else "",
                            modifier = Modifier.fillMaxWidth().clickable {
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(type, false)
                                    .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                                    .build()
                                onDismiss()
                            }.padding(vertical = 12.dp)
                        )
                    }
                }
            }
        }
    )
}

/** Altyazı hizalaması için oynatıcının anlık konumu. */
var playerPositionMs: () -> Long = { 0L }

@Composable
fun PlayerScreen(
    channel: Channel,
    subtitle: android.net.Uri?,
    subtitleSize: Float,
    prefs: Prefs,
    isFav: Boolean,
    inPip: Boolean,
    epgLine: String?,
    onBack: () -> Unit,
    onSubtitle: () -> Unit,
    onFav: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val exo = remember {
        val http = androidx.media3.datasource.DefaultHttpDataSource.Factory()
            .setUserAgent("VLC/3.0.20 LibVLC/3.0.20")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        val load = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 60_000, 2_500, 5_000)
            .build()
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(http))
            .setLoadControl(load)
            .build()
    }
    SideEffect { playerPositionMs = { exo.currentPosition } }
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var overlay by remember { mutableStateOf(true) }
    var isLive by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var speedIdx by remember { mutableStateOf(1) }
    var sleepIdx by remember { mutableStateOf(0) }
    var landscape by remember { mutableStateOf(true) }
    var resizeIdx by remember { mutableStateOf(0) }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var trackDialog by remember { mutableStateOf<Int?>(null) }
    var hud by remember { mutableStateOf<String?>(null) }
    var pv by remember { mutableStateOf<PlayerView?>(null) }

    val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f, 2.5f, 3f)
    val sleepSteps = listOf(0, 15, 30, 60, 90)
    val resizeModes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "Sığdır",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Yakınlaştır",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "Uzat"
    )

    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol) }
    var brightness by remember {
        val b = activity.window.attributes.screenBrightness
        mutableStateOf(if (b in 0f..1f) b else 0.5f)
    }

    // VOD içeriklerde kaldığı yeri kaydeder.
    fun saveProgress() {
        val uri = exo.currentMediaItem?.localConfiguration?.uri?.toString() ?: return
        if (exo.isCurrentMediaItemLive) return
        val duration = exo.duration
        val pos = exo.currentPosition
        if (duration != C.TIME_UNSET && duration > 0) prefs.saveDuration(uri, duration)
        prefs.savePosition(uri, if (duration != C.TIME_UNSET && pos > duration - 15_000) 0L else pos)
    }

    var endedHandled = false
    DisposableEffect(Unit) {
        var retries = 0
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                if (retries < 3) {
                    // Kısa kopmalarda otomatik yeniden bağlan.
                    retries++
                    exo.prepare()
                    exo.playWhenReady = true
                } else {
                    error = e.message ?: "Yayın açılamadı"
                }
            }

            override fun onTracksChanged(t: Tracks) {
                tracks = t
            }

            override fun onEvents(p: Player, events: Player.Events) {
                isLive = p.isCurrentMediaItemLive
                if (p.playbackState == Player.STATE_READY) { error = null; retries = 0 }
                if (p.playbackState == Player.STATE_ENDED && !p.isCurrentMediaItemLive && !endedHandled) {
                    endedHandled = true
                    onNext()
                } else if (p.playbackState != Player.STATE_ENDED) endedHandled = false
            }
        }
        exo.addListener(listener)
        onDispose {
            saveProgress()
            exo.removeListener(listener)
            exo.release()
        }
    }

    // Yatay tam ekran: sistem çubuklarını gizle, çentik alanına kadar uzat; çıkınca eski haline döndür.
    DisposableEffect(Unit) {
        val window = activity.window
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val lp = window.attributes
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            }
            window.attributes = lp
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

    // Ekrandaki geçici bilgi (ses, parlaklık, ileri/geri)
    LaunchedEffect(hud) {
        if (hud != null) {
            delay(900)
            hud = null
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

    fun seekBy(deltaMs: Long) {
        if (exo.isCurrentMediaItemLive) return
        exo.seekTo((exo.currentPosition + deltaMs).coerceAtLeast(0L))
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
                    pv = this
                }
            },
            update = {
                it.subtitleView?.setFractionalTextSize(subtitleSize)
                it.useController = !inPip
                it.resizeMode = resizeModes[resizeIdx].first
            }
        )

        // Orta bölge: dokun = kontrolleri aç/kapat, çift dokun = 10 sn ileri/geri,
        // sol yarıda kaydır = parlaklık, sağ yarıda kaydır = ses.
        // Üst ve alt bölge oynatıcının kendi düğmeleri için boş bırakılır.
        if (!inPip) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = 110.dp, bottom = 100.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                pv?.let { v ->
                                    if (v.isControllerFullyVisible) v.hideController() else v.showController()
                                }
                            },
                            onDoubleTap = { off ->
                                val back = off.x < size.width / 2
                                if (!exo.isCurrentMediaItemLive) {
                                    seekBy(if (back) -10_000L else 10_000L)
                                    hud = if (back) "\u23EA 10 sn" else "10 sn \u23E9"
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        var startX = 0f
                        detectVerticalDragGestures(
                            onDragStart = { startX = it.x },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                val frac = -dragAmount / size.height * 1.5f
                                if (startX < size.width / 2) {
                                    brightness = (brightness + frac).coerceIn(0.02f, 1f)
                                    val lp = activity.window.attributes
                                    lp.screenBrightness = brightness
                                    activity.window.attributes = lp
                                    hud = "\u2600 " + (brightness * 100).roundToInt() + "%"
                                } else {
                                    volume = (volume + frac).coerceIn(0f, 1f)
                                    audio.setStreamVolume(
                                        AudioManager.STREAM_MUSIC, (volume * maxVol).roundToInt(), 0
                                    )
                                    hud = "\uD83D\uDD0A " + (volume * 100).roundToInt() + "%"
                                }
                            }
                        )
                    }
            )
        }

        hud?.let {
            Text(
                it,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }

        if (overlay && !inPip) {
            Column(
                Modifier.fillMaxWidth().background(Color(0x88000000)).statusBarsPadding().padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("\u2190 Geri", onBack)
                    Column(Modifier.weight(1f)) {
                        Text(
                            channel.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (epgLine != null) {
                            Text(
                                epgLine,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = Color.LightGray,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Pill(if (isFav) "\u2665" else "\u2661", onFav)
                    Pill(if (subtitle == null) "Altyazı ara" else "Altyazı \u2713", onSubtitle)
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Pill("\u23EE Önceki", onPrev)
                    Pill("Sonraki \u23ED", onNext)
                    if (!isLive) {
                        Pill("\u23EA 10") { seekBy(-10_000L) }
                        Pill("10 \u23E9") { seekBy(10_000L) }
                        Pill("30 \u23E9") { seekBy(30_000L) }
                        Pill(speeds[speedIdx].toString().removeSuffix(".0") + "x") {
                            speedIdx = (speedIdx + 1) % speeds.size
                            exo.setPlaybackSpeed(speeds[speedIdx])
                        }
                    }
                    Pill("Ses") { trackDialog = C.TRACK_TYPE_AUDIO }
                    Pill("Altyazı kanalı") { trackDialog = C.TRACK_TYPE_TEXT }
                    Pill(resizeModes[resizeIdx].second) {
                        resizeIdx = (resizeIdx + 1) % resizeModes.size
                        hud = resizeModes[resizeIdx].second
                    }
                    val sleepMin = sleepSteps[sleepIdx]
                    Pill(if (sleepMin == 0) "Uyku" else "Uyku $sleepMin dk") {
                        sleepIdx = (sleepIdx + 1) % sleepSteps.size
                    }
                    Pill(if (landscape) "Dikey" else "Yatay") {
                        landscape = !landscape
                        activity.requestedOrientation = if (landscape) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        }
                    }
                    Pill("Küçük pencere") { enterPip() }
                    Pill("Harici oynatıcı") {
                        try {
                            val i = android.content.Intent(android.content.Intent.ACTION_VIEW)
                                .setDataAndType(android.net.Uri.parse(channel.url), "video/*")
                            ctx.startActivity(android.content.Intent.createChooser(i, "Oynatıcı seç"))
                        } catch (e: Throwable) {
                            android.widget.Toast.makeText(ctx, "Uygun oynatıcı bulunamadı", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    Pill("Yayın bilgisi") {
                        val v = exo.videoFormat
                        val a = exo.audioFormat
                        val info = buildString {
                            if (v != null) {
                                append("Video: ${v.width}x${v.height}")
                                if (v.frameRate > 0) append(" ${v.frameRate.toInt()}fps")
                                if (v.bitrate > 0) append(" ${v.bitrate / 1000} kbps")
                                v.codecs?.let { append(" $it") }
                            } else append("Video bilgisi yok")
                            if (a != null) {
                                append("\nSes: ${a.sampleMimeType?.substringAfter('/') ?: "?"}")
                                if (a.channelCount > 0) append(" ${a.channelCount}k")
                                if (a.sampleRate > 0) append(" ${a.sampleRate} Hz")
                            }
                        }
                        android.widget.Toast.makeText(ctx, info, android.widget.Toast.LENGTH_LONG).show()
                    }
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

    trackDialog?.let { type ->
        TrackDialog(exo, tracks, type) { trackDialog = null }
    }
}
