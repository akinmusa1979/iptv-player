package com.example.iptvplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

var groupAlpha: Boolean = true
var onHideGroup: ((String) -> Unit)? = null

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
        if (selected != null && onHideGroup != null) {
            item {
                AssistChip(onClick = { val g = selected; onSelect(null); onHideGroup?.invoke(g) },
                    label = { Text("\uD83D\uDE48 Bu kategoriyi gizle") })
            }
        }
    }
}

@Composable
fun FolderRow(f: Folder, subtitle: String, onClick: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            AsyncImage(
                model = f.logo,
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
            )
        },
        headlineContent = {
            Text("\uD83D\uDCC1 ${f.title}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        },
        supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Text("\u203A", style = MaterialTheme.typography.titleLarge) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

/** Klasörün içindeki kaynakları/sürümleri listeler. */
@Composable
fun FolderDialog(folder: Folder, onDismiss: () -> Unit, onPick: (Channel) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("\uD83D\uDCC1 ${folder.title}") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                folder.items.forEachIndexed { i, ch ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("Kaynak ${i + 1} · ${ch.group}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.clickable { onPick(ch) }
                    )
                    HorizontalDivider()
                }
            }
        }
    )
}

@Composable
fun LiveScreen(
    live: List<Channel>,
    epg: Map<String, List<Prog>>,
    favs: Set<String>,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFolder: (Folder, List<Channel>) -> Unit,
    onFav: (Channel) -> Unit
) {
    var group by remember { mutableStateOf<String?>(null) }
    val groups = remember(live) { live.map { it.group }.distinct().let { if (groupAlpha) it.sorted() else it } }
    val shown = remember(live, group) { if (group == null) live else live.filter { it.group == group } }
    val folders = remember(shown) { Grouping.fold(shown) }
    val queue = remember(folders) { folders.map { it.items[0] } }
    Column(Modifier.fillMaxSize()) {
        GroupChips(groups, group) { group = it }
        LazyColumn(Modifier.fillMaxSize()) {
            items(folders) { f ->
                val first = f.items[0]
                val epgLine = Epg.line(epg, first.tvgId)
                if (f.items.size == 1) {
                    ChannelRow(first, epgLine ?: first.group, first.url in favs, { onPlay(first, queue) }, { onFav(first) })
                } else {
                    FolderRow(f, "${f.items.size} kaynak" + (epgLine?.let { " · $it" } ?: "")) { onFolder(f, queue) }
                }
            }
        }
    }
}

@Composable
fun MoviesScreen(movies: List<Channel>, onFolder: (Folder, List<Channel>) -> Unit) {
    var group by remember { mutableStateOf<String?>(null) }
    val groups = remember(movies) { movies.map { it.group }.distinct().let { if (groupAlpha) it.sorted() else it } }
    val shown = remember(movies, group) { if (group == null) movies else movies.filter { it.group == group } }
    val folders = remember(shown) { Grouping.fold(shown) }
    val queue = remember(folders) { folders.map { it.items[0] } }
    Column(Modifier.fillMaxSize()) {
        if (movies.isNotEmpty()) {
            OutlinedButton(
                onClick = { val f = folders.randomOrNull(); if (f != null) onFolder(f, queue) },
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
            items(folders) { f ->
                PosterCard(
                    f.title, f.logo,
                    badge = if (f.items.size > 1) "${f.items.size}" else null
                ) { onFolder(f, queue) }
            }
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
            items(shows) { s ->
                PosterCard(
                    s.name, s.poster,
                    badge = if (s.seasons.size > 1) "${s.seasons.size} sezon" else null
                ) { onOpen(s) }
            }
        }
    }
}

/** Dizi klasörü: önce sezon klasörleri, sezona girince bölümler. Aynı bölümün birden çok kaynağı varsa alt klasör açılır. */
@Composable
fun ShowScreen(
    show: Show,
    season: Int?,
    onSeason: (Int?) -> Unit,
    onBack: () -> Unit,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFolder: (Folder, List<Channel>) -> Unit
) {
    val seasons = remember(show) { show.seasons }
    val current = season ?: if (seasons.size == 1) seasons[0] else null
    val seasonLabel = { n: Int -> if (n > 0) "Sezon $n" else "Bölümler" }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (current != null && seasons.size > 1) onSeason(null) else onBack() }) {
                Text("\u2190 Geri")
            }
            Text(
                if (current != null && seasons.size > 1) "${show.name} · ${seasonLabel(current)}" else show.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (current == null) {
            LazyColumn(Modifier.fillMaxSize()) {
                items(seasons) { n ->
                    val count = remember(show, n) {
                        show.unique.count { it.season == n }
                    }
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text("\uD83D\uDCC1 ${seasonLabel(n)}", fontWeight = FontWeight.SemiBold)
                        },
                        supportingContent = { Text("$count bölüm") },
                        trailingContent = { Text("\u203A", style = MaterialTheme.typography.titleLarge) },
                        modifier = Modifier.clickable { onSeason(n) }
                    )
                    HorizontalDivider()
                }
            }
        } else {
            val groups = remember(show, current) {
                val m = LinkedHashMap<String, MutableList<Channel>>()
                for (e in show.episodes) {
                    if (e.season == current) {
                        m.getOrPut(if (e.episode > 0) "e${e.episode}" else e.url) { mutableListOf() }.add(e)
                    }
                }
                m.values.toList()
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(groups) { versions ->
                    val ep = versions[0]
                    val title = if (ep.episode > 0) "Bölüm ${ep.episode}" else ep.name
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(title, maxLines = 1) },
                        supportingContent = {
                            Text(
                                ep.name + if (versions.size > 1) "  \uD83D\uDCC1 ${versions.size} kaynak" else "",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.clickable {
                            if (versions.size == 1) onPlay(ep, show.unique)
                            else onFolder(Folder(title, versions), show.unique)
                        }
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
