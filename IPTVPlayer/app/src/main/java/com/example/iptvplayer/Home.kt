package com.example.iptvplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
fun TopBar(onRefresh: () -> Unit, onFav: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("IPTV ", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        Text("Oynatıcı", color = Ui.accent, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onRefresh) { Text("\u27F3", fontSize = 26.sp, color = Color.White) }
        IconButton(onClick = onFav) { Text("\u2661", fontSize = 26.sp, color = Color.White) }
        IconButton(onClick = onSettings) { Text("\u2699", fontSize = 24.sp, color = Color.White) }
    }
}

@Composable
fun SectionHeader(emoji: String, title: String, onAll: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(emoji, fontSize = 20.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        if (onAll != null) {
            Text("Tümü", color = Ui.accent, modifier = Modifier.clickable(onClick = onAll))
        }
    }
}

@Composable
fun PosterCard(
    title: String,
    logo: String?,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onClick: () -> Unit
) {
    Column(modifier.clickable(onClick = onClick)) {
        Box {
            AsyncImage(
                model = logo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Ui.card)
            )
            if (badge != null) {
                Text(
                    "\uD83D\uDCC1 $badge",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
fun ChannelCard(ch: Channel, onClick: () -> Unit) {
    Column(
        Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Ui.card)
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = ch.logo,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(72.dp).fillMaxWidth()
        )
        Text(
            ch.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
fun HomeScreen(
    lib: Library,
    prefs: Prefs,
    tick: Int,
    newItems: List<Channel>,
    recents: List<String>,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFolder: (Folder, List<Channel>) -> Unit,
    onOpenShow: (Show) -> Unit,
    onTab: (Int) -> Unit
) {
    val recentLive = remember(lib, recents) {
        recents.mapNotNull { lib.byUrl[it] }.filter { it.type == ContentType.LIVE }.take(15)
    }
    val resume = remember(lib, recents, tick) {
        recents.mapNotNull { lib.byUrl[it] }
            .filter { it.type != ContentType.LIVE }
            .filter { prefs.position(it.url) > 30_000L && prefs.duration(it.url) > 0L }
            .take(15)
    }
    val latestMovies = remember(lib) { lib.movieFolders.takeLast(20).reversed() }
    val latestShows = remember(lib) { lib.shows.takeLast(20).reversed() }
    val fallback = remember(lib) { lib.live.take(15) }
    val channelRow = if (recentLive.isNotEmpty()) recentLive else fallback
    val goLive = { onTab(1) }.takeIf { recentLive.isEmpty() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (newItems.isNotEmpty()) {
            item { SectionHeader("\uD83C\uDD95", "Yeni eklenenler (${newItems.size})") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(newItems) { m ->
                        PosterCard(
                            if (m.type == ContentType.SERIES) m.show else m.name,
                            m.logo,
                            Modifier.width(120.dp)
                        ) { onPlay(m, if (m.type == ContentType.SERIES) lib.episodesOf(m) else newItems) }
                    }
                }
            }
        }
        if (resume.isNotEmpty()) {
            item { SectionHeader("\u25B6", "İzlemeye devam et") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(resume) { m ->
                        val frac = (prefs.position(m.url).toFloat() / prefs.duration(m.url).toFloat()).coerceIn(0f, 1f)
                        Column(Modifier.width(120.dp)) {
                            PosterCard(
                                if (m.type == ContentType.SERIES) m.show else m.name,
                                m.logo
                            ) { onPlay(m, if (m.type == ContentType.SERIES) lib.episodesOf(m) else resume) }
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        if (channelRow.isNotEmpty()) {
            item {
                SectionHeader(
                    "\uD83D\uDD58",
                    if (recentLive.isNotEmpty()) "Son izlenen kanallar" else "Canlı kanallar",
                    goLive
                )
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(channelRow) { ch -> ChannelCard(ch) { onPlay(ch, channelRow) } }
                }
            }
        }
        if (latestMovies.isNotEmpty()) {
            item { SectionHeader("\uD83C\uDFAC", "Son eklenen filmler") { onTab(2) } }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(latestMovies) { f ->
                        PosterCard(
                            f.title, f.logo, Modifier.width(120.dp),
                            badge = if (f.items.size > 1) "${f.items.size}" else null
                        ) { onFolder(f, latestMovies.map { it.items[0] }) }
                    }
                }
            }
        }
        if (latestShows.isNotEmpty()) {
            item { SectionHeader("\uD83C\uDF9E", "Son eklenen diziler") { onTab(3) } }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(latestShows) { s ->
                        PosterCard(
                            s.name, s.poster, Modifier.width(120.dp),
                            badge = if (s.seasons.size > 1) "${s.seasons.size} sezon" else null
                        ) { onOpenShow(s) }
                    }
                }
            }
        }
    }
}
