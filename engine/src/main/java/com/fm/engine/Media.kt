package com.fm.engine

import android.net.Uri
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import java.io.File

@Composable
private fun Zoomable(path: String, onTap: () -> Unit) {
    var sc by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val ev = awaitPointerEvent()
                        if (ev.changes.size > 1 || sc > 1f) {
                            sc = (sc * ev.calculateZoom()).coerceIn(1f, 8f)
                            off = if (sc <= 1f) Offset.Zero else off + ev.calculatePan()
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }, onDoubleTap = { if (sc > 1f) { sc = 1f; off = Offset.Zero } else sc = 2.5f }) }
    ) {
        AsyncImage(File(path), null, Modifier.fillMaxSize().graphicsLayer { scaleX = sc; scaleY = sc; translationX = off.x; translationY = off.y }, contentScale = ContentScale.Fit)
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageScreen(s: Screen.Images, nav: Nav) {
    val ctx = LocalContext.current
    val pager = rememberPagerState(s.index) { s.list.size }
    var bars by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { Zoomable(s.list[it]) { bars = !bars } }
        if (bars) TopAppBar(
            title = { Text(File(s.list[pager.currentPage]).name, maxLines = 1) },
            navigationIcon = { IconButton({ nav.pop() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } },
            actions = { IconButton({ Fs.openExternal(ctx, s.list[pager.currentPage]) }) { Icon(Icons.Rounded.Share, null) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0x99000000), titleContentColor = Color.White, navigationIconContentColor = Color.White, actionIconContentColor = Color.White))
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(s: Screen.Video, nav: Nav) {
    val ctx = LocalContext.current
    val player = remember {
        // FFmpeg software audio decoders as fallback/preferred; hardware MediaCodec for video
        val rf = DefaultRenderersFactory(ctx).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER).setEnableDecoderFallback(true)
        ExoPlayer.Builder(ctx, rf).build().apply {
            val u = if (s.uri.startsWith("/")) Uri.fromFile(File(s.uri)) else Uri.parse(s.uri)
            setMediaItem(MediaItem.fromUri(u)); prepare(); playWhenReady = true
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }
    Box(Modifier.fillMaxSize()) {
        AndroidView({ c -> PlayerView(c).apply { this.player = player; keepScreenOn = true; setShowSubtitleButton(true); setBackgroundColor(android.graphics.Color.BLACK) } }, Modifier.fillMaxSize())
        IconButton({ nav.pop() }, Modifier.statusBarsPadding().padding(4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
    }
}
