package id.gayuh.musehub.studio.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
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
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.ThemePreference
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

private val QUICK_ROLE_CHIPS = listOf(
    "Orchestrator",
    "Teknis & Spaces",
    "Kreatif & Konten",
    "Validator & QA",
    "Booster & Riset"
)

@Composable
fun TimAndCloudScreen(
    accounts: List<MuseAccount>,
    cloudUrl: String,
    cloudConnected: Boolean,
    cloudBusy: Boolean,
    themePref: ThemePreference,
    localPinEnabled: Boolean,
    onAddQuickAccount: (String, String) -> Unit,
    onSetOrchestrator: (String) -> Unit,
    onOpenIntipLayar: (String) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onChangeCloudUrl: (String) -> Unit,
    onVerifyCloudPin: (String) -> Unit,
    onPullCloud: () -> Unit,
    onPushCloud: () -> Unit,
    onChangeTheme: (ThemePreference) -> Unit,
    onToggleLocalPin: (String?) -> Unit
) {
    val palette = LocalMusePalette.current
    var newName by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(QUICK_ROLE_CHIPS[1]) }
    var pinInput by remember { mutableStateOf("") }
    var localPinInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Tambah Akun Sederhana (Nama Bebas + RoleChip cepat)
        item {
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Tambah Akun Kontainer", style = MuseType.Title, color = palette.inkPrimary)
                BasicTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp),
                    decorationBox = { inner ->
                        if (newName.isEmpty()) Text("Nama bebas (mis. Utama, Teknis, Kreatif...)", style = MuseType.Label, color = palette.inkMuted)
                        inner()
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_ROLE_CHIPS.forEach { role ->
                        val active = selectedRole == role
                        Text(
                            text = role,
                            style = MuseType.Meta,
                            color = if (active) palette.onAccent else palette.inkPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) palette.accent else palette.well)
                                .clickable { selectedRole = role }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent)
                        .clickable {
                            if (newName.isNotBlank()) {
                                onAddQuickAccount(newName.trim(), selectedRole)
                                newName = ""
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Tambah Kontainer (Auto CTR-XX)", style = MuseType.Label, color = palette.onAccent)
                }
            }
        }

        // 2. Daftar Kontainer + Tombol Mahkota Orchestrator
        items(accounts, key = { it.id }) { acc ->
            val inCooldown = acc.status == "cooldown" && acc.cooldownUntilMs > System.currentTimeMillis()
            Row(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(18.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(if (inCooldown) palette.statusAmber else palette.statusGreen))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${acc.containerId} · ${acc.name} ${if (acc.isOrchestrator) "👑" else ""}", style = MuseType.Label, color = palette.inkPrimary)
                    Text("${acc.handle} · ${acc.role}", style = MuseType.Meta, color = palette.inkSecondary)
                }
                Text(
                    text = if (acc.isOrchestrator) "Lead" else "Jadikan 👑",
                    style = MuseType.Meta,
                    color = if (acc.isOrchestrator) palette.statusGreen else palette.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (acc.isOrchestrator) palette.statusGreenSoft else palette.accentSoft)
                        .clickable { onSetOrchestrator(acc.containerId) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
                Icon(
                    MuseIcons.Globe,
                    contentDescription = "Intip Layar",
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp).clickable { onOpenIntipLayar(acc.containerId) }
                )
                Icon(
                    MuseIcons.Trash,
                    contentDescription = "Hapus",
                    tint = palette.statusRed,
                    modifier = Modifier.size(18.dp).clickable { onDeleteAccount(acc.id) }
                )
            }
        }

        // 3. Cloud KV Sync v5.4.0
        item {
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Cloud KV Sync v5.4.0", style = MuseType.Title, color = palette.inkPrimary)
                    Text(
                        text = if (cloudConnected) "Terhubung" else "Belum Auth",
                        style = MuseType.Meta,
                        color = if (cloudConnected) palette.statusGreen else palette.statusAmber
                    )
                }
                BasicTextField(
                    value = cloudUrl,
                    onValueChange = onChangeCloudUrl,
                    singleLine = true,
                    textStyle = MuseType.Meta.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(10.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it },
                        singleLine = true,
                        textStyle = MuseType.Meta.copy(color = palette.inkPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(10.dp),
                        decorationBox = { inner ->
                            if (pinInput.isEmpty()) Text("PIN Cloud...", style = MuseType.Meta, color = palette.inkMuted)
                            inner()
                        }
                    )
                    Text(
                        "Verifikasi",
                        style = MuseType.Meta,
                        color = palette.onAccent,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(palette.accent).clickable {
                            if (pinInput.isNotBlank() && !cloudBusy) onVerifyCloudPin(pinInput)
                        }.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(palette.well).clickable { if (!cloudBusy) onPullCloud() }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (cloudBusy) "Proses..." else "Tarik & Re-Index", style = MuseType.Label, color = palette.inkPrimary)
                    }
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(palette.accentSoft).border(0.75.dp, palette.accent, RoundedCornerShape(12.dp)).clickable { if (!cloudBusy) onPushCloud() }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Kirim (<650 KB)", style = MuseType.Label, color = palette.accent)
                    }
                }
            }
        }

        // 3b. Penjaga Kesehatan Baterai & WakeLock
        item {
            val ctx = LocalContext.current
            val pm = remember(ctx) { ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager }
            val isIgnoringBattery = remember(ctx) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true
                } else true
            }
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Optimasi Baterai Android", style = MuseType.Title, color = palette.inkPrimary)
                    Text(
                        text = if (isIgnoringBattery) "Bebas Pembatasan" else "Terbatas",
                        style = MuseType.Meta,
                        color = if (isIgnoringBattery) palette.statusGreen else palette.statusAmber
                    )
                }
                Text(
                    text = if (isIgnoringBattery) "Swarm dapat berjalan stabil di background saat layar terkunci."
                    else "Aktifkan pengecualian baterai agar WebView tidak ditidurkan Android saat tugas panjang.",
                    style = MuseType.Meta,
                    color = palette.inkSecondary
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isIgnoringBattery) palette.well else palette.accentSoft)
                        .clickable {
                            runCatching {
                                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !isIgnoringBattery) {
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                                } else {
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                }
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                ctx.startActivity(intent)
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Buka Pengaturan Baterai", style = MuseType.Label, color = palette.accent)
                }
            }
        }

        // 4. Tema & PIN Lokal
        item {
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Tampilan & Keamanan Lokal", style = MuseType.Title, color = palette.inkPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { pref ->
                        val active = themePref == pref
                        Text(
                            text = pref.name,
                            style = MuseType.Meta,
                            color = if (active) palette.onAccent else palette.inkPrimary,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (active) palette.accent else palette.well).clickable { onChangeTheme(pref) }.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = localPinInput,
                        onValueChange = { localPinInput = it },
                        singleLine = true,
                        textStyle = MuseType.Meta.copy(color = palette.inkPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(10.dp),
                        decorationBox = { inner ->
                            if (localPinInput.isEmpty()) Text(if (localPinEnabled) "PIN baru untuk ubah..." else "Atur PIN lokal (4-64 kar)...", style = MuseType.Meta, color = palette.inkMuted)
                            inner()
                        }
                    )
                    Text(
                        "Simpan PIN",
                        style = MuseType.Meta,
                        color = palette.accent,
                        modifier = Modifier.clickable {
                            if (localPinInput.length >= 4) {
                                onToggleLocalPin(localPinInput)
                                localPinInput = ""
                            }
                        }
                    )
                    if (localPinEnabled) {
                        Text("Hapus", style = MuseType.Meta, color = palette.statusRed, modifier = Modifier.clickable { onToggleLocalPin(null) })
                    }
                }
            }
        }
    }
}
