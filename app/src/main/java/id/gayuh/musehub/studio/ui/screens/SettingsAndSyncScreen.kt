package id.gayuh.musehub.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import id.gayuh.musehub.studio.core.ThemePreference
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun SettingsAndSyncScreen(
    themePreference: ThemePreference,
    onChangeTheme: (ThemePreference) -> Unit,
    cloudBaseUrl: String,
    cloudConnected: Boolean,
    cloudBusy: Boolean,
    syncNotesToCloud: Boolean,
    onToggleSyncNotesToCloud: () -> Unit,
    localPinEnabled: Boolean,
    onConnectAndPullCloud: (baseUrl: String, pin: String) -> Unit,
    onPullCloudNow: () -> Unit,
    onPushCloudNow: () -> Unit,
    onSetLocalPin: (String) -> Unit,
    onRemoveLocalPin: () -> Unit,
    onCopyJsonBackup: () -> Unit,
    onImportJsonBackup: (rawJson: String, mergeSafely: Boolean) -> Unit
) {
    val palette = LocalMusePalette.current
    var urlDraft by remember(cloudBaseUrl) { mutableStateOf(cloudBaseUrl) }
    var cloudPinDraft by remember { mutableStateOf("") }
    var localPinDraft by remember { mutableStateOf("") }
    var jsonDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Tampilan & Tema", style = MuseType.Title, color = palette.inkPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ThemePreference.SYSTEM to "Sistem", ThemePreference.LIGHT to "Light", ThemePreference.DARK to "Dark").forEach { (pref, lbl) ->
                    val sel = themePreference == pref
                    Box(
                        modifier = Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) palette.accent else palette.well).clickable { onChangeTheme(pref) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, style = MuseType.Meta, color = if (sel) palette.onAccent else palette.inkPrimary)
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Sinkronisasi Cloud KV (${if (cloudConnected) "Terhubung" else "Belum Terhubung"})", style = MuseType.Title, color = palette.inkPrimary)
            BasicTextField(
                value = urlDraft,
                onValueChange = { urlDraft = it },
                singleLine = true,
                textStyle = MuseType.MonoMeta.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) { inner() }
                }
            )
            BasicTextField(
                value = cloudPinDraft,
                onValueChange = { cloudPinDraft = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (cloudPinDraft.isEmpty()) Text("Masukkan PIN Cloud MuseHub...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (!cloudBusy && cloudPinDraft.isNotBlank()) palette.accent else palette.well)
                    .clickable(enabled = !cloudBusy && cloudPinDraft.isNotBlank()) {
                        onConnectAndPullCloud(urlDraft, cloudPinDraft)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (cloudBusy) "Menghubungkan..." else "Verifikasi PIN & Tarik Cloud", style = MuseType.Label, color = if (!cloudBusy && cloudPinDraft.isNotBlank()) palette.onAccent else palette.inkMuted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).clickable(enabled = !cloudBusy) { onPullCloudNow() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Tarik Sekarang", style = MuseType.Meta, color = palette.inkPrimary)
                }
                Box(
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(palette.accentSoft).clickable(enabled = !cloudBusy) { onPushCloudNow() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Kirim ke Cloud", style = MuseType.Meta, color = palette.accent)
                }
            }
            Text(
                text = if (syncNotesToCloud) "Sinkronisasi Catatan ke Cloud: AKTIF" else "Sinkronisasi Catatan ke Cloud: NONAKTIF",
                style = MuseType.Meta,
                color = palette.inkSecondary,
                modifier = Modifier.clickable { onToggleSyncNotesToCloud() }
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Kunci PIN Aplikasi Lokal (${if (localPinEnabled) "Aktif" else "Nonaktif"})", style = MuseType.Title, color = palette.inkPrimary)
            BasicTextField(
                value = localPinDraft,
                onValueChange = { localPinDraft = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (localPinDraft.isEmpty()) Text("PIN baru (min. 4 karakter)...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.weight(1f).heightIn(min = 42.dp).clip(RoundedCornerShape(12.dp)).background(palette.accent).clickable {
                        if (localPinDraft.length >= 4) { onSetLocalPin(localPinDraft); localPinDraft = "" }
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Pasang / Ubah PIN", style = MuseType.Meta, color = palette.onAccent)
                }
                if (localPinEnabled) {
                    Box(
                        modifier = Modifier.heightIn(min = 42.dp).clip(RoundedCornerShape(12.dp)).background(palette.statusRedSoft).clickable { onRemoveLocalPin() }.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Hapus PIN", style = MuseType.Meta, color = palette.statusRed)
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Cadangan & Pulihkan JSON", style = MuseType.Title, color = palette.inkPrimary)
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).clickable { onCopyJsonBackup() },
                contentAlignment = Alignment.Center
            ) {
                Text("Salin JSON Workspace", style = MuseType.Meta, color = palette.inkPrimary)
            }
            BasicTextField(
                value = jsonDraft,
                onValueChange = { jsonDraft = it },
                textStyle = MuseType.MonoMeta.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (jsonDraft.isEmpty()) Text("Tempel JSON cadangan di sini...", style = MuseType.Meta, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp).clip(RoundedCornerShape(12.dp)).background(palette.accentSoft).clickable(enabled = jsonDraft.isNotBlank()) {
                    onImportJsonBackup(jsonDraft, true); jsonDraft = ""
                },
                contentAlignment = Alignment.Center
            ) {
                Text("Gabungkan JSON dengan Aman", style = MuseType.Meta, color = palette.accent)
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}
