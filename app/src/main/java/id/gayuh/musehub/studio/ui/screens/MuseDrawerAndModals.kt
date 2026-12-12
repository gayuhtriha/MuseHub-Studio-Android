package id.gayuh.musehub.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import id.gayuh.musehub.studio.core.MainDestination
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.ThemePreference
import id.gayuh.musehub.studio.core.WorkspaceSnapshot
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface
import id.gayuh.musehub.studio.ui.theme.floatingOpticalGlass

@Composable
fun MuseNavigationDrawerOverlay(
    snapshot: WorkspaceSnapshot,
    activeDestination: MainDestination,
    activeAccountId: String,
    isDark: Boolean,
    pinActive: Boolean,
    confirmResetPending: Boolean,
    onDismiss: () -> Unit,
    onSelectDestination: (MainDestination) -> Unit,
    onSelectAccountAndOpenBrowser: (String) -> Unit,
    onOpenCommandPalette: () -> Unit,
    onOpenQuickScratchpad: () -> Unit,
    onRequestAddAccount: () -> Unit,
    onSetTheme: (ThemePreference) -> Unit,
    onRequestWorkspaceReset: () -> Unit
) {
    val palette = LocalMusePalette.current
    val navItems = listOf(
        MainDestination.STUDIO to "Studio Project (${snapshot.projectWorkspaces.size})",
        MainDestination.OTAK_SKILL to "Otak & Skill (${snapshot.obsidianNodes.size} node · ${snapshot.skillVault.size} skill)",
        MainDestination.TIM_CLOUD to "Tim & Cloud (${snapshot.accounts.size} akun)"
    )

    Box(
        modifier = Modifier.fillMaxSize().background(palette.scrim).clickable { onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .width(310.dp)
                .fillMaxHeight()
                .padding(12.dp)
                .floatingOpticalGlass(palette, RoundedCornerShape(26.dp))
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("MuseHub Studio", style = MuseType.Title, color = palette.inkPrimary)
                Icon(
                    MuseIcons.Close,
                    contentDescription = "Tutup",
                    tint = palette.inkSecondary,
                    modifier = Modifier.size(20.dp).clickable { onDismiss() }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.well)
                    .clickable { onDismiss(); onOpenCommandPalette() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(MuseIcons.Search, contentDescription = null, tint = palette.inkMuted, modifier = Modifier.size(16.dp))
                    Text("Cari Perintah...", style = MuseType.Meta, color = palette.inkMuted)
                }
                Text("⌘K", style = MuseType.MonoMeta, color = palette.inkSecondary)
            }

            navItems.forEach { (dest, lbl) ->
                val sel = activeDestination == dest
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) palette.accentSoft else palette.well.copy(alpha = 0f))
                        .clickable { onSelectDestination(dest); onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(lbl, style = MuseType.Label, color = if (sel) palette.accent else palette.inkPrimary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Kontainer Akun (${snapshot.accounts.size})", style = MuseType.Meta, color = palette.inkSecondary)
                Text("+ Baru", style = MuseType.Label, color = palette.accent, modifier = Modifier.clickable { onDismiss(); onRequestAddAccount() })
            }

            snapshot.accounts.forEach { acc ->
                val active = acc.id == activeAccountId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) palette.accentSoft else palette.well)
                        .clickable { onSelectAccountAndOpenBrowser(acc.id); onDismiss() }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier.size(32.dp).clip(CircleShape).background(palette.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(MuseCortexEngine.initialLetters(acc.name), style = MuseType.Meta, color = palette.onAccent)
                    }
                    Column {
                        Text(acc.name, style = MuseType.Label, color = palette.inkPrimary)
                        Text("${acc.containerId} · ${acc.handle}", style = MuseType.MonoMeta, color = palette.inkSecondary)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.well)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(ThemePreference.LIGHT to "Light", ThemePreference.DARK to "Dark").forEach { (pref, lbl) ->
                    val sel = (pref == ThemePreference.DARK) == isDark
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) palette.surface else palette.well)
                            .clickable { onSetTheme(pref) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, style = MuseType.Meta, color = palette.inkPrimary)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.well)
                    .clickable { onSelectDestination(MainDestination.TIM_CLOUD); onDismiss() }
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (pinActive) "Pengaturan & PIN (Aktif)" else "Pengaturan & PIN",
                    style = MuseType.Label,
                    color = palette.inkPrimary
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.well)
                    .clickable { onDismiss(); onOpenQuickScratchpad() }
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Catatan Cepat (${snapshot.operatorNotes.size})", style = MuseType.Label, color = palette.inkPrimary)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onRequestWorkspaceReset() }
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (confirmResetPending) "Ketuk Sekali Lagi untuk Kosongkan" else "Kosongkan Ruang Kerja",
                    style = MuseType.Meta,
                    color = palette.statusRed
                )
            }
        }
    }
}

@Composable
fun CommandPaletteSheet(
    snapshot: WorkspaceSnapshot,
    onDismiss: () -> Unit,
    onJumpDestination: (MainDestination) -> Unit,
    onJumpAccount: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    var query by remember { mutableStateOf("") }
    val allTargets = listOf(
        MainDestination.STUDIO to "Studio Project",
        MainDestination.OTAK_SKILL to "Otak & Skill",
        MainDestination.TIM_CLOUD to "Tim & Cloud"
    ).filter { query.isBlank() || it.second.contains(query, ignoreCase = true) }

    Box(
        modifier = Modifier.fillMaxSize().background(palette.scrim).clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .calmCardSurface(palette, RoundedCornerShape(22.dp))
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Palet Perintah (⌘K)", style = MuseType.Title, color = palette.inkPrimary)
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (query.isEmpty()) Text("Ketik nama menu atau akun...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            allTargets.take(6).forEach { (dest, title) ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.well)
                        .clickable { onJumpDestination(dest); onDismiss() }
                        .padding(12.dp)
                ) {
                    Text(title, style = MuseType.Label, color = palette.inkPrimary)
                }
            }
            snapshot.accounts.filter { query.isBlank() || it.name.contains(query, true) || it.containerId.contains(query, true) }
                .take(4)
                .forEach { acc ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft)
                            .clickable { onJumpAccount(acc.id); onDismiss() }
                            .padding(12.dp)
                    ) {
                        Text("Buka Browser ${acc.name} (${acc.containerId})", style = MuseType.Label, color = palette.accent)
                    }
                }
        }
    }
}

@Composable
fun QuickScratchpadSheet(
    notes: List<id.gayuh.musehub.studio.core.OperatorNote>,
    onDismiss: () -> Unit,
    onQuickSaveNote: (String, String) -> Unit,
    onOpenFullNotes: () -> Unit
) {
    val palette = LocalMusePalette.current
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    Box(
        modifier = Modifier.fillMaxSize().background(palette.scrim).clickable { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(palette.surface)
                .clickable(enabled = false) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Catatan Cepat (${notes.size})", style = MuseType.Title, color = palette.inkPrimary)
                Text("Buka Semua", style = MuseType.Label, color = palette.accent, modifier = Modifier.clickable { onDismiss(); onOpenFullNotes() })
            }
            BasicTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (title.isEmpty()) Text("Judul singkat...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            BasicTextField(
                value = body,
                onValueChange = { body = it },
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (body.isEmpty()) Text("Tulis ide atau pengingat cepat...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (body.isNotBlank()) palette.accent else palette.well)
                    .clickable(enabled = body.isNotBlank()) {
                        onQuickSaveNote(title.ifBlank { "Catatan Cepat" }, body.trim())
                        onDismiss()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Catatan", style = MuseType.Label, color = if (body.isNotBlank()) palette.onAccent else palette.inkMuted)
            }
        }
    }
}

@Composable
fun AddAccountBottomSheet(
    suggestedContainerId: String,
    onDismiss: () -> Unit,
    onConfirmAdd: (name: String, role: String, persona: String) -> Unit
) {
    val palette = LocalMusePalette.current
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("Engineering Agent") }
    var persona by remember { mutableStateOf("") }

    Box(
        modifier = Modifier.fillMaxSize().background(palette.scrim).clickable { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(palette.surface)
                .clickable(enabled = false) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Tambah Kontainer Akun ($suggestedContainerId)", style = MuseType.Title, color = palette.inkPrimary)
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (name.isEmpty()) Text("Nama akun (misal: Main Gayuh, R&D)...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            BasicTextField(
                value = role,
                onValueChange = { role = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        inner()
                    }
                }
            )
            BasicTextField(
                value = persona,
                onValueChange = { persona = it },
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (persona.isEmpty()) Text("Instruksi persona/spesialisasi (opsional)...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (name.isNotBlank()) palette.accent else palette.well)
                    .clickable(enabled = name.isNotBlank()) { onConfirmAdd(name, role, persona) },
                contentAlignment = Alignment.Center
            ) {
                Text("Buat Kontainer $suggestedContainerId", style = MuseType.Label, color = if (name.isNotBlank()) palette.onAccent else palette.inkMuted)
            }
        }
    }
}
