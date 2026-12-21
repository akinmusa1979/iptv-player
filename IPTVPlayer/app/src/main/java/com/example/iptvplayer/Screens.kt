package com.example.iptvplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

const val GROUP_FAV = "\u2605 Favoriler"
const val GROUP_RECENT = "Son izlenen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelListScreen(
    channels: List<Channel>,
    favs: Set<String>,
    recents: List<String>,
    loading: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    group: String?,
    onGroup: (String?) -> Unit,
    listState: LazyListState,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFav: (Channel) -> Unit,
    onSource: () -> Unit,
    onSettings: () -> Unit
) {
    val groups = remember(channels) { channels.map { it.group }.distinct().sorted() }
    val byUrl = remember(channels) { channels.associateBy { it.url } }
    val filtered = remember(channels, query, group, favs, recents) {
        val base = when (group) {
            null -> channels
            GROUP_FAV -> channels.filter { it.url in favs }
            GROUP_RECENT -> recents.mapNotNull { byUrl[it] }
            else -> channels.filter { it.group == group }
        }
        if (query.isBlank()) base else base.filter { it.name.contains(query, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Kanal / film ara (${filtered.size})") }
            )
            TextButton(onClick = onSource) { Text("Liste") }
            TextButton(onClick = onSettings) { Text("Ayarlar") }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { FilterChip(selected = group == null, onClick = { onGroup(null) }, label = { Text("Tümü") }) }
            item { FilterChip(selected = group == GROUP_FAV, onClick = { onGroup(GROUP_FAV) }, label = { Text(GROUP_FAV) }) }
            item { FilterChip(selected = group == GROUP_RECENT, onClick = { onGroup(GROUP_RECENT) }, label = { Text(GROUP_RECENT) }) }
            items(groups) { g ->
                FilterChip(selected = group == g, onClick = { onGroup(g) }, label = { Text(g) })
            }
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))

        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            items(filtered) { ch ->
                ListItem(
                    leadingContent = {
                        AsyncImage(
                            model = ch.logo,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp)
                        )
                    },
                    headlineContent = { Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(ch.group, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingContent = {
                        IconButton(onClick = { onFav(ch) }) {
                            Text(if (ch.url in favs) "\u2605" else "\u2606", style = MaterialTheme.typography.titleLarge)
                        }
                    },
                    modifier = Modifier.clickable { onPlay(ch, filtered) }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun SourceDialog(
    initialUrl: String,
    canDismiss: Boolean,
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onLoadUrl: (String) -> Unit
) {
    var url by remember { mutableStateOf(initialUrl) }
    AlertDialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        title = { Text("M3U listesi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = url, onValueChange = { url = it },
                    label = { Text("M3U bağlantısı (URL)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = onPickFile, modifier = Modifier.fillMaxWidth()) {
                    Text("Telefondan .m3u dosyası seç")
                }
                Text(
                    "Bağlantı girerseniz liste her açılışta otomatik güncellenir.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onLoadUrl(url.trim()) }, enabled = url.isNotBlank()) { Text("Yükle") }
        },
        dismissButton = { if (canDismiss) TextButton(onClick = onDismiss) { Text("İptal") } }
    )
}

@Composable
fun SettingsDialog(prefs: Prefs, onDismiss: () -> Unit) {
    var apiKey by remember { mutableStateOf(prefs.apiKey) }
    var user by remember { mutableStateOf(prefs.username) }
    var pass by remember { mutableStateOf(prefs.password) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("OpenSubtitles (isteğe bağlı)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "TürkçeAltyazı için ayar gerekmez. Yedek kaynak olarak OpenSubtitles kullanacaksanız " +
                        "opensubtitles.com'da ücretsiz hesap açıp API anahtarı alın.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API anahtarı") }, singleLine = true)
                OutlinedTextField(user, { user = it }, label = { Text("Kullanıcı adı") }, singleLine = true)
                OutlinedTextField(
                    pass, { pass = it }, label = { Text("Şifre") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                prefs.apiKey = apiKey; prefs.username = user; prefs.password = pass
                onDismiss()
            }) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } }
    )
}
