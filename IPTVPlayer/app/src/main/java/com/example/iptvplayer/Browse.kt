package com.example.iptvplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun ChannelRow(ch: Channel, subtitle: String, fav: Boolean, onClick: () -> Unit, onFav: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            AsyncImage(
                model = ch.logo,
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
            )
        },
        headlineContent = { Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            IconButton(onClick = onFav) {
                Text(if (fav) "\u2665" else "\u2661", color = Ui.accent, style = MaterialTheme.typography.titleLarge)
            }
        },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
fun GroupChips(groups: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("Tümü") }) }
        items(groups) { g ->
            FilterChip(selected = selected == g, onClick = { onSelect(g) }, label = { Text(g) })
        }
    }
}

@Composable
fun LiveScreen(
    live: List<Channel>,
    epg: Map<String, List<Prog>>,
    favs: Set<String>,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFav: (Channel) -> Unit
) {
    var group by remember { mutableStateOf<String?>(null) }
    val groups = remember(live) { live.map { it.group }.distinct().sorted() }
    val shown = remember(live, group) { if (group == null) live else live.filter { it.group == group } }
    Column(Modifier.fillMaxSize()) {
        GroupChips(groups, group) { group = it }
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown) { ch ->
                ChannelRow(ch, Epg.line(epg, ch.tvgId) ?: ch.group, ch.url in favs, { onPlay(ch, shown) }, { onFav(ch) })
            }
        }
    }
}

@Composable
fun MoviesScreen(movies: List<Channel>, onPlay: (Channel, List<Channel>) -> Unit) {
    var group by remember { mutableStateOf<String?>(null) }
    val groups = remember(movies) { movies.map { it.group }.distinct().sorted() }
    val shown = remember(movies, group) { if (group == null) movies else movies.filter { it.group == group } }
    Column(Modifier.fillMaxSize()) {
        if (movies.isNotEmpty()) {
            OutlinedButton(
                onClick = { val m = shown.randomOrNull(); if (m != null) onPlay(m, shown) },
                modifier = Modifier.padding(start = 16.dp, top = 8.dp)
            ) { Text("\uD83C\uDFB2 Bana bir film seç") }
        }
        GroupChips(groups, group) { group = it }
        if (movies.isEmpty()) {
            Text("Listede film bulunamadı.", modifier = Modifier.padding(16.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(shown) { m -> PosterCard(m.name, m.logo) { onPlay(m, shown) } }
        }
    }
}

@Composable
fun SeriesScreen(shows: List<Show>, onOpen: (Show) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        if (shows.isEmpty()) {
            Text("Listede dizi bulunamadı.", modifier = Modifier.padding(16.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(shows) { s -> PosterCard(s.name, s.poster) { onOpen(s) } }
        }
    }
}

@Composable
fun ShowScreen(show: Show, onBack: () -> Unit, onPlay: (Channel, List<Channel>) -> Unit) {
    val bySeason = remember(show) { show.episodes.groupBy { it.season }.toSortedMap() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("\u2190 Geri") }
            Text(
                show.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            bySeason.forEach { (season, eps) ->
                item {
                    Text(
                        if (season > 0) "Sezon $season" else "Bölümler",
                        color = Ui.accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                items(eps) { ep ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text(if (ep.episode > 0) "Bölüm ${ep.episode}" else ep.name, maxLines = 1)
                        },
                        supportingContent = { Text(ep.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.clickable { onPlay(ep, show.episodes) }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

private fun typeLabel(c: Channel): String = when (c.type) {
    ContentType.LIVE -> "Canlı · ${c.group}"
    ContentType.MOVIE -> "Film · ${c.group}"
    ContentType.SERIES -> "Dizi · ${c.show}" +
        (if (c.season > 0) " S${c.season}" else "") + (if (c.episode > 0) " E${c.episode}" else "")
}

@Composable
fun SearchScreen(
    lib: Library,
    query: String,
    onQuery: (String) -> Unit,
    favs: Set<String>,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFav: (Channel) -> Unit
) {
    val results = remember(lib, query) {
        if (query.trim().length < 2) emptyList()
        else lib.all.filter { it.name.contains(query.trim(), ignoreCase = true) }.take(300)
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            label = { Text("Kanal, film veya dizi ara") },
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(results) { ch ->
                ChannelRow(
                    ch, typeLabel(ch), ch.url in favs,
                    { onPlay(ch, if (ch.type == ContentType.SERIES) lib.episodesOf(ch) else results) },
                    { onFav(ch) }
                )
            }
        }
    }
}

@Composable
fun FavoritesScreen(
    lib: Library,
    favs: Set<String>,
    onBack: () -> Unit,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFav: (Channel) -> Unit
) {
    val list = remember(lib, favs) { lib.all.filter { it.url in favs } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("\u2190 Geri") }
            Text("Favoriler", style = MaterialTheme.typography.titleLarge)
        }
        if (list.isEmpty()) {
            Text("Henüz favori yok. Kanalların yanındaki \u2661 işaretine dokunun.", modifier = Modifier.padding(16.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list) { ch ->
                ChannelRow(ch, typeLabel(ch), true, { onPlay(ch, list) }, { onFav(ch) })
            }
        }
    }
}
