package id.gayuh.musehub.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import id.gayuh.musehub.studio.core.BridgeChannel
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun MuseChatBridgeScreen(
    accounts: List<MuseAccount>,
    bridges: List<BridgeChannel>,
    selectedBridgeId: String,
    isBusy: Boolean,
    onSelectBridge: (String) -> Unit,
    onCreateBridge: (name: String, topic: String, participantIds: List<String>, autoSync: Boolean) -> Unit,
    onDeleteBridge: (String) -> Unit,
    onSendOperatorBridgePrompt: (BridgeChannel, String, Boolean) -> Unit,
    onTriggerSingleTurn: (BridgeChannel, MuseAccount) -> Unit,
    onDistillBridgeToCortex: (BridgeChannel) -> Unit,
    onRequestAddAccount: () -> Unit,
    onJumpToLiveArena: () -> Unit
) {
    val palette = LocalMusePalette.current
    val active = bridges.find { it.id == selectedBridgeId } ?: bridges.firstOrNull()
    var showCreate by remember { mutableStateOf(bridges.isEmpty()) }
    var newName by remember { mutableStateOf("") }
    var newTopic by remember { mutableStateOf("") }
    var msgDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Muse Chat Bridge (${bridges.size})", style = MuseType.Title, color = palette.inkPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Arena Live", style = MuseType.Label, color = palette.accent, modifier = Modifier.clickable { onJumpToLiveArena() })
                Text(if (showCreate) "Tutup" else "+ Kanal", style = MuseType.Label, color = palette.accent, modifier = Modifier.clickable { showCreate = !showCreate })
            }
        }

        if (showCreate) {
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BasicTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                            if (newName.isEmpty()) Text("Nama kanal bridge...", style = MuseType.Body, color = palette.inkMuted)
                            inner()
                        }
                    }
                )
                BasicTextField(
                    value = newTopic,
                    onValueChange = { newTopic = it },
                    singleLine = true,
                    textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                            if (newTopic.isEmpty()) Text("Topik kolaborasi antar-akun...", style = MuseType.Body, color = palette.inkMuted)
                            inner()
                        }
                    }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (newName.isNotBlank()) palette.accent else palette.well)
                        .clickable(enabled = newName.isNotBlank()) {
                            onCreateBridge(newName.trim(), newTopic.trim(), accounts.map { it.id }, true)
                            newName = ""; newTopic = ""; showCreate = false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Buat Kanal Bridge", style = MuseType.Label, color = if (newName.isNotBlank()) palette.onAccent else palette.inkMuted)
                }
            }
        }

        if (bridges.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                bridges.forEach { b ->
                    val sel = b.id == active?.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) palette.accent else palette.well)
                            .clickable { onSelectBridge(b.id) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(b.name, style = MuseType.Meta, color = if (sel) palette.onAccent else palette.inkPrimary)
                    }
                }
            }
        }

        if (active != null) {
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(active.name, style = MuseType.Title, color = palette.inkPrimary)
                        if (active.topic.isNotBlank()) Text(active.topic, style = MuseType.Meta, color = palette.inkSecondary)
                    }
                    Icon(MuseIcons.Trash, contentDescription = "Hapus", tint = palette.statusRed, modifier = Modifier.size(18.dp).clickable { onDeleteBridge(active.id) })
                }

                BasicTextField(
                    value = msgDraft,
                    onValueChange = { msgDraft = it },
                    textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                            if (msgDraft.isEmpty()) Text("Kirim instruksi ke semua peserta bridge...", style = MuseType.Body, color = palette.inkMuted)
                            inner()
                        }
                    }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (!isBusy && msgDraft.isNotBlank()) palette.accent else palette.well)
                            .clickable(enabled = !isBusy && msgDraft.isNotBlank()) {
                                onSendOperatorBridgePrompt(active, msgDraft.trim(), true)
                                msgDraft = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (isBusy) "Memproses..." else "Estafet Semua", style = MuseType.Label, color = if (!isBusy && msgDraft.isNotBlank()) palette.onAccent else palette.inkMuted)
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.well)
                            .clickable { onDistillBridgeToCortex(active) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Simpan Kapsul", style = MuseType.Meta, color = palette.inkPrimary)
                    }
                }

                if (accounts.isNotEmpty()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { acc ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.accentSoft)
                                    .clickable(enabled = !isBusy) { onTriggerSingleTurn(active, acc) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("Giliran ${acc.containerId}", style = MuseType.Meta, color = palette.accent)
                            }
                        }
                    }
                } else {
                    Text("+ Tambah Akun untuk mulai", style = MuseType.Label, color = palette.accent, modifier = Modifier.clickable { onRequestAddAccount() })
                }
            }

            active.messages.forEach { m ->
                Column(
                    modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("${m.senderName} · ${m.timestamp}", style = MuseType.MonoMeta, color = palette.accent)
                    Text(m.content, style = MuseType.Body, color = palette.inkPrimary)
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}
