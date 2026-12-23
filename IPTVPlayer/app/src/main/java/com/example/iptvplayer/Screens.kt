package com.example.iptvplayer

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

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
fun SettingsDialog(prefs: Prefs, onChangeList: () -> Unit, onSaved: () -> Unit, onDismiss: () -> Unit) {
    var apiKey by remember { mutableStateOf(prefs.apiKey) }
    var user by remember { mutableStateOf(prefs.username) }
    var pass by remember { mutableStateOf(prefs.password) }
    var epgUrl by remember { mutableStateOf(prefs.epgUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ayarlar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onChangeList, modifier = Modifier.fillMaxWidth()) {
                    Text("M3U listesini değiştir")
                }
                HorizontalDivider()
                Text(
                    "Kanal programı (EPG): listenizin başlığında adres varsa otomatik kullanılır. " +
                        "Yoksa XMLTV adresini buraya yazın.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(epgUrl, { epgUrl = it }, label = { Text("EPG (XMLTV) adresi") }, singleLine = true)
                HorizontalDivider()
                Text(
                    "Altyazı için TürkçeAltyazı ayar gerektirmez. Yedek kaynak olarak OpenSubtitles " +
                        "kullanacaksanız opensubtitles.com'dan API anahtarı alıp girin.",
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
                onSaved()
                onDismiss()
            }) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } }
    )
}
