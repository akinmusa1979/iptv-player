package com.example.iptvplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Film/dizi adından HD, dublaj, [..] gibi eklentileri temizler (bölüm bilgisi kalır). */
private fun cleanTitle(name: String): String =
    name.replace(Regex("""[\[(].*?[\])]"""), " ")
        .replace(Regex("""(?i)\b(hd|fhd|uhd|4k|tr|dublaj|altyazılı|vod)\b"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleDialog(
    channel: Channel,
    prefs: Prefs,
    active: Boolean,
    offsetMs: Long,
    scale: Double,
    onScale: (Double) -> Unit,
    onAlign: () -> Unit,
    textSize: Float,
    onDismiss: () -> Unit,
    onPicked: (File) -> Unit,
    onOffset: (Long) -> Unit,
    onSize: (Float) -> Unit,
    onRemove: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sources = remember {
        mapOf(
            "ta" to TurkceAltyaziClient(ctx.cacheDir) as SubtitleSource,
            "os" to OpenSubtitlesSource(OpenSubtitlesClient(prefs.apiKey, prefs.username, prefs.password)) as SubtitleSource
        )
    }
    val episode = remember(channel) { SubtitleUtil.parseEpisode(channel.name) }

    var sourceKey by remember { mutableStateOf(if (prefs.subSource == "os") "os" else "ta") }
    var query by remember { mutableStateOf(cleanTitle(channel.name)) }
    var lang by remember { mutableStateOf("tr") }
    var results by remember { mutableStateOf<List<SubItem>>(emptyList()) }
    var previous by remember { mutableStateOf<List<SubItem>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun source() = sources.getValue(sourceKey)

    fun search() {
        scope.launch {
            busy = true; message = null; previous = null
            try {
                val src = source()
                results = withContext(Dispatchers.IO) { src.search(query, lang) }
                if (results.isEmpty()) message = "Sonuç bulunamadı. Başlığı sadeleştirip tekrar deneyin."
            } catch (e: Exception) {
                message = e.message
            }
            busy = false
        }
    }

    fun download(item: SubItem) {
        scope.launch {
            busy = true; message = null
            try {
                val src = source()
                val file = withContext(Dispatchers.IO) {
                    src.download(item, File(ctx.cacheDir, "sub_${item.ref.hashCode()}.srt"), episode)
                }
                onPicked(file)
            } catch (e: Exception) {
                message = e.message
            }
            busy = false
        }
    }

    fun open(item: SubItem) {
        if (!item.isMovie) {
            download(item)
            return
        }
        scope.launch {
            busy = true; message = null
            try {
                val src = source()
                val subs = withContext(Dispatchers.IO) { src.expand(item, lang, episode) }
                if (subs.isEmpty()) {
                    message = "Bu başlıkta altyazı yok."
                } else {
                    previous = results
                    results = subs
                }
            } catch (e: Exception) {
                message = e.message
            }
            busy = false
        }
    }

    // İlk sonucu açıp en uygun altyazıyı doğrudan uygular.
    fun auto() {
        scope.launch {
            busy = true; message = null
            try {
                val src = source()
                val file = withContext(Dispatchers.IO) {
                    val found = src.search(query, lang)
                    val first = found.firstOrNull() ?: error("Sonuç bulunamadı. Başlığı sadeleştirip tekrar deneyin.")
                    val best = src.expand(first, lang, episode).firstOrNull() ?: error("Bu başlıkta altyazı yok.")
                    src.download(best, File(ctx.cacheDir, "sub_${best.ref.hashCode()}.srt"), episode)
                }
                onPicked(file)
            } catch (e: Exception) {
                message = e.message
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Altyazı") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (active) {
                    Text("Senkron: " + String.format(Locale.US, "%+.1f", offsetMs / 1000.0) + " sn  (+ geç, - erken gösterir)")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onOffset(-1000) }, contentPadding = PaddingValues(8.dp)) { Text("-1") }
                        OutlinedButton(onClick = { onOffset(-500) }, contentPadding = PaddingValues(8.dp)) { Text("-0.5") }
                        OutlinedButton(onClick = { onOffset(500) }, contentPadding = PaddingValues(8.dp)) { Text("+0.5") }
                        OutlinedButton(onClick = { onOffset(1000) }, contentPadding = PaddingValues(8.dp)) { Text("+1") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onOffset(-10000) }, contentPadding = PaddingValues(8.dp)) { Text("-10") }
                        OutlinedButton(onClick = { onOffset(-5000) }, contentPadding = PaddingValues(8.dp)) { Text("-5") }
                        OutlinedButton(onClick = { onOffset(5000) }, contentPadding = PaddingValues(8.dp)) { Text("+5") }
                        OutlinedButton(onClick = { onOffset(10000) }, contentPadding = PaddingValues(8.dp)) { Text("+10") }
                    }
                    Button(onClick = onAlign, modifier = Modifier.fillMaxWidth()) { Text("İlk konuşmada hizala") }
                    Text(
                        "İntro/jenerik varsa: videoyu ilk konuşmanın başladığı ana getirip bu düğmeye basın; altyazının ilk satırı o ana çekilir.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Zamanla kayıyorsa (başta uyuyor, sonda kayıyor) kare hızı düzeltmesi:", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = scale == 1.0, onClick = { onScale(1.0) }, label = { Text("Kapalı") })
                        FilterChip(selected = scale > 1.0, onClick = { onScale(25.0 / 23.976) }, label = { Text("23.976→25") })
                        FilterChip(selected = scale < 1.0, onClick = { onScale(23.976 / 25.0) }, label = { Text("25→23.976") })
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Yazı boyutu")
                        OutlinedButton(onClick = { onSize(-0.01f) }, contentPadding = PaddingValues(8.dp)) { Text("A-") }
                        OutlinedButton(onClick = { onSize(0.01f) }, contentPadding = PaddingValues(8.dp)) { Text("A+") }
                        TextButton(onClick = onRemove) { Text("Kaldır") }
                    }
                    HorizontalDivider()
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sourceKey == "ta",
                        onClick = { sourceKey = "ta"; prefs.subSource = "ta"; results = emptyList(); previous = null },
                        label = { Text("TürkçeAltyazı") }
                    )
                    FilterChip(
                        selected = sourceKey == "os",
                        onClick = { sourceKey = "os"; prefs.subSource = "os"; results = emptyList(); previous = null },
                        label = { Text("OpenSubtitles") }
                    )
                }

                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text("Film / dizi adı") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (episode != null) {
                    Text(
                        "Bölüm algılandı: S${episode.first} E${episode.second}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("tr", "en").forEach { code ->
                        FilterChip(selected = lang == code, onClick = { lang = code }, label = { Text(code.uppercase()) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { auto() }, enabled = !busy && query.isNotBlank()) { Text("Otomatik bul") }
                    OutlinedButton(onClick = { search() }, enabled = !busy && query.isNotBlank()) { Text("Ara") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                previous?.let { prev ->
                    TextButton(onClick = { results = prev; previous = null }) { Text("\u2190 Arama sonuçları") }
                }
                results.take(25).forEach { r ->
                    ListItem(
                        headlineContent = { Text(r.title, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { if (r.detail.isNotBlank()) Text(r.detail, maxLines = 2) },
                        trailingContent = {
                            if (r.isMovie) Text("\u203A", style = MaterialTheme.typography.titleLarge)
                        },
                        modifier = Modifier.clickable(enabled = !busy) { open(r) }
                    )
                    HorizontalDivider()
                }
            }
        }
    )
}
