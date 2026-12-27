package com.example.iptvplayer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Ui {
    val accent = Color(0xFFFF2D6F)
    val bg = Color(0xFF0D0D0F)
    val card = Color(0xFF1C1C1F)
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
    val isX = remember { initialUrl.contains("get.php?") && initialUrl.contains("username=") }
    val px = remember {
        if (isX) runCatching { android.net.Uri.parse(initialUrl) }.getOrNull() else null
    }
    var xtream by remember { mutableStateOf(px != null) }
    var host by remember {
        mutableStateOf(px?.let { "${it.scheme}://${it.encodedAuthority}" } ?: "")
    }
    var xUser by remember { mutableStateOf(px?.getQueryParameter("username") ?: "") }
    var xPass by remember { mutableStateOf(px?.getQueryParameter("password") ?: "") }
    AlertDialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        title = { Text("M3U listesi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !xtream, onClick = { xtream = false }, label = { Text("M3U bağlantısı") })
                    FilterChip(selected = xtream, onClick = { xtream = true }, label = { Text("Xtream girişi") })
                }
                if (xtream) {
                    OutlinedTextField(value = host, onValueChange = { host = it },
                        label = { Text("Sunucu (http://adres:port)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = xUser, onValueChange = { xUser = it },
                        label = { Text("Kullanıcı adı") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = xPass, onValueChange = { xPass = it },
                        label = { Text("Şifre") }, modifier = Modifier.fillMaxWidth())
                } else {
                    OutlinedTextField(
                        value = url, onValueChange = { url = it },
                        label = { Text("M3U bağlantısı (URL)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
            TextButton(onClick = {
                if (xtream) {
                    val h = host.trim().trimEnd('/').let { if (it.startsWith("http")) it else "http://$it" }
                    onLoadUrl("$h/get.php?username=${android.net.Uri.encode(xUser.trim())}&password=${android.net.Uri.encode(xPass.trim())}&type=m3u_plus&output=ts")
                } else onLoadUrl(url.trim())
            }, enabled = if (xtream) host.isNotBlank() && xUser.isNotBlank() && xPass.isNotBlank() else url.isNotBlank()) { Text("Yükle") }
        },
        dismissButton = { if (canDismiss) TextButton(onClick = onDismiss) { Text("İptal") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
    prefs: Prefs,
    onChangeList: () -> Unit,
    onRefresh: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onSaved: () -> Unit,
    onDismiss: () -> Unit
) {
    var apiKey by remember { mutableStateOf(prefs.apiKey) }
    var user by remember { mutableStateOf(prefs.username) }
    var pass by remember { mutableStateOf(prefs.password) }
    var epgUrl by remember { mutableStateOf(prefs.epgUrl) }
    var hideAdult by remember { mutableStateOf(prefs.hideAdult) }
    var alpha by remember { mutableStateOf(prefs.groupAlpha) }
    var pin by remember { mutableStateOf(prefs.pin) }
    var unlock by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(prefs.refreshMode) }
    val last = if (prefs.lastUpdate > 0) {
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(prefs.lastUpdate)) +
            " · ${prefs.lastCount} kayıt"
    } else "henüz güncellenmedi"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ayarlar") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Liste", style = MaterialTheme.typography.titleSmall, color = Ui.accent)
                Text("Son güncelleme: $last", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onRefresh(); onDismiss() }) { Text("Şimdi güncelle") }
                    OutlinedButton(onClick = onChangeList) { Text("Listeyi değiştir") }
                }
                Text("Otomatik güncelleme", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Her açılışta") })
                    FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Günde bir") })
                    FilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text("Elle") })
                }
                Text("Kategori sırası", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = alpha, onClick = { alpha = true }, label = { Text("A-Z") })
                    FilterChip(selected = !alpha, onClick = { alpha = false }, label = { Text("Listedeki sıra") })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Yetişkin içerik gruplarını gizle", modifier = Modifier.weight(1f))
                    Switch(checked = hideAdult, onCheckedChange = {
                        if (it || prefs.pin.isEmpty() || unlock == prefs.pin) hideAdult = it
                    })
                }
                if (prefs.pin.isNotEmpty() && hideAdult) {
                    OutlinedTextField(value = unlock, onValueChange = { unlock = it },
                        label = { Text("Gizlemeyi kapatmak için PIN") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                }
                if (prefs.hiddenGroups.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        if (prefs.pin.isEmpty() || unlock == prefs.pin) { prefs.hiddenGroups = emptySet(); unlock = "" }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("Gizlenen ${prefs.hiddenGroups.size} kategoriyi göster" + if (prefs.pin.isNotEmpty()) " (PIN gerekir)" else "")
                    }
                    if (prefs.pin.isNotEmpty() && !hideAdult) {
                        OutlinedTextField(value = unlock, onValueChange = { unlock = it },
                            label = { Text("PIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
                OutlinedTextField(value = pin, onValueChange = { pin = it },
                    label = { Text("Ebeveyn PIN (boş = kapalı)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                HorizontalDivider()
                Text("Yedek", style = MaterialTheme.typography.titleSmall, color = Ui.accent)
                Text(
                    "Uygulamayı silip yeniden kursanız bile favorilerinizi ve listenizi yedek dosyasından geri yükleyebilirsiniz.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onBackup) { Text("Yedekle") }
                    OutlinedButton(onClick = onRestore) { Text("Geri yükle") }
                }
                HorizontalDivider()
                Text("Kanal programı (EPG)", style = MaterialTheme.typography.titleSmall, color = Ui.accent)
                Text(
                    "Listenizin başlığında adres varsa otomatik kullanılır. Yoksa XMLTV adresini yazın.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(epgUrl, { epgUrl = it }, label = { Text("EPG (XMLTV) adresi") }, singleLine = true)
                HorizontalDivider()
                Text("Altyazı (yedek kaynak)", style = MaterialTheme.typography.titleSmall, color = Ui.accent)
                Text(
                    "TürkçeAltyazı ayar gerektirmez. OpenSubtitles için opensubtitles.com'dan API anahtarı alın.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(apiKey, { apiKey = it }, label = { Text("OpenSubtitles API anahtarı") }, singleLine = true)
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
                prefs.epgUrl = epgUrl
                prefs.hideAdult = hideAdult
                prefs.pin = pin
                prefs.groupAlpha = alpha
                prefs.refreshMode = mode
                onSaved()
                onDismiss()
            }) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } }
    )
}
