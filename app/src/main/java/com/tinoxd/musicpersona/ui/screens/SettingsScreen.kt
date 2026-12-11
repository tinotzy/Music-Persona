package com.tinoxd.musicpersona.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinoxd.musicpersona.BuildConfig
import com.tinoxd.musicpersona.data.Prefs
import com.tinoxd.musicpersona.ui.theme.PersonaColors
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    apiBase: String,
    effectiveApiBase: String,
    fadeTransitions: Boolean,
    playlistsCount: Int,
    favoritesCount: Int,
    libraryCount: Int,
    onBack: () -> Unit,
    onApiBaseSave: (String) -> Unit,
    onTestBackend: suspend () -> Pair<Boolean, String>,
    onToggleFade: (Boolean) -> Unit,
    onRescan: () -> Unit
) {
    var field by remember(apiBase) { mutableStateOf(apiBase) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 32.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 40.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = PersonaColors.Ink)
            }
            Text("Pengaturan", color = PersonaColors.Ink, style = MaterialTheme.typography.titleLarge)
        }

        SettingsCard(title = "BACKEND") {
            Text(
                "URL fungsi Vercel yang melayani pencarian & detail katalog. Kosongkan untuk memakai backend bawaan.",
                color = PersonaColors.InkMuted,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("https://proyek.vercel.app", color = PersonaColors.InkMuted, fontSize = 12.sp) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PersonaColors.Accent,
                    unfocusedBorderColor = PersonaColors.Outline,
                    focusedTextColor = PersonaColors.Ink,
                    unfocusedTextColor = PersonaColors.Ink
                )
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Aktif: ${effectiveApiBase.ifBlank { "belum diatur" }}",
                    color = PersonaColors.InkMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Simpan", filled = true) {
                    onApiBaseSave(field)
                    testResult = null
                }
                PillButton(if (testing) "Menguji…" else "Uji koneksi", filled = false) {
                    if (!testing) {
                        scope.launch {
                            testing = true
                            onApiBaseSave(field)
                            testResult = onTestBackend()
                            testing = false
                        }
                    }
                }
            }
            testResult?.let { (ok, message) ->
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        null,
                        tint = if (ok) PersonaColors.Accent else PersonaColors.Coral,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        message,
                        color = if (ok) PersonaColors.Accent else PersonaColors.Coral,
                        fontSize = 11.sp
                    )
                }
            }
        }

        SettingsCard(title = "PEMUTARAN") {
            ToggleRow(
                title = "Transisi lembut",
                subtitle = "Menuangkan mini player dan layar now playing dengan animasi",
                checked = fadeTransitions,
                onCheckedChange = onToggleFade
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Repeat & shuffle dapat diubah dari layar Now Playing. Pengaturan tersimpan otomatis.",
                color = PersonaColors.InkMuted,
                fontSize = 10.sp
            )
        }

        SettingsCard(title = "PUSTAKA") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("$libraryCount lagu • $favoritesCount favorit", color = PersonaColors.Ink, fontSize = 12.sp)
                    Text("$playlistsCount playlist tersimpan lokal", color = PersonaColors.InkMuted, fontSize = 10.sp)
                }
                PillButton("Pindai ulang", filled = false) { onRescan() }
            }
        }

        SettingsCard(title = "TENTANG") {
            Text("Music Persona ${BuildConfig.VERSION_NAME}", color = PersonaColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "Pemutar musik lokal dengan lapisan penemuan katalog. Dibangun dengan Kotlin, Jetpack Compose, dan Media3 ExoPlayer.",
                color = PersonaColors.InkMuted,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Default.Info, null, tint = PersonaColors.Sand, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Music Persona tidak menyimpan kredensial apa pun. Metadata katalog berasal dari YouTube Music, lirik dari lrclib.net, dan audio gratis dari Internet Archive. Audio berhak cipta dibuka di aplikasi resmi YouTube Music.",
                    color = PersonaColors.InkMuted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Refresh, null, tint = PersonaColors.InkMuted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Build: release-build • API: ${Prefs.normalizeBase(effectiveApiBase)}",
                    color = PersonaColors.InkMuted,
                    fontSize = 9.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PersonaColors.Surface)
            .border(1.dp, PersonaColors.Outline, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Text(title, color = PersonaColors.Accent, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = PersonaColors.Ink, fontSize = 13.sp)
            Text(subtitle, color = PersonaColors.InkMuted, fontSize = 10.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PersonaColors.Canvas,
                checkedTrackColor = PersonaColors.Accent,
                uncheckedThumbColor = PersonaColors.InkMuted,
                uncheckedTrackColor = PersonaColors.SurfaceHigh
            )
        )
    }
}

@Composable
private fun PillButton(label: String, filled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (filled) PersonaColors.Canvas else PersonaColors.Accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) PersonaColors.Accent else PersonaColors.Accent.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    )
}
