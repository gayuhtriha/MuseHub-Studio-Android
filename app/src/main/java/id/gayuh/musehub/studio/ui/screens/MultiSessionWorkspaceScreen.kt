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
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.SessionMessage
import id.gayuh.musehub.studio.core.SharedCortexState
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun MultiSessionWorkspaceScreen(
    accounts: List<MuseAccount>,
    cortex: SharedCortexState,
    layoutMode: Int,
    onChangeLayoutMode: (Int) -> Unit,
    onRequestAddAccount: () -> Unit,
    onSendSessionPrompt: (MuseAccount, String) -> Unit,
    onForwardMessageToAccount: (MuseAccount, MuseAccount, SessionMessage) -> Unit,
    onUpdateAccountPersonaAndMemory: (MuseAccount, String, String, Boolean) -> Unit,
    onDistillSessionToCortex: (MuseAccount) -> Unit,
    onClearAccountSession: (MuseAccount) -> Unit,
    onOpenInWebView: (MuseAccount) -> Unit
) {
    val palette = LocalMusePalette.current
    var selectedAccId by remember(accounts.size) { mutableStateOf(accounts.firstOrNull()?.id.orEmpty()) }
    var promptText by remember { mutableStateOf("") }
    val active = accounts.find { it.id == selectedAccId } ?: accounts.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "1 Panel", 2 to "2 Panel").forEach { (m, lbl) ->
                    val sel = layoutMode == m
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) palette.accent else palette.well)
                            .clickable { onChangeLayoutMode(m) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(lbl, style = MuseType.Meta, color = if (sel) palette.onAccent else palette.inkPrimary)
                    }
                }
            }
            Text("+ Akun", style = MuseType.Label, color = palette.accent, modifier = Modifier.clickable { onRequestAddAccount() })
        }

        if (active != null) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                accounts.forEach { acc ->
                    val sel = acc.id == active.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) palette.accentSoft else palette.well)
                            .clickable { selectedAccId = acc.id }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("${acc.containerId} · ${acc.name}", style = MuseType.Label, color = if (sel) palette.accent else palette.inkPrimary)
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${active.name} (${active.containerId})", style = MuseType.Title, color = palette.inkPrimary)
                    Text("Buka WebView", style = MuseType.Label, color = palette.accent, modifier = Modifier.clickable { onOpenInWebView(active) })
                }

                BasicTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                            if (promptText.isEmpty()) Text("Kirim pesan sesi untuk ${active.containerId}...", style = MuseType.Body, color = palette.inkMuted)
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
                            .background(if (promptText.isNotBlank()) palette.accent else palette.well)
                            .clickable(enabled = promptText.isNotBlank()) {
                                onSendSessionPrompt(active, promptText.trim())
                                promptText = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Kirim", style = MuseType.Label, color = if (promptText.isNotBlank()) palette.onAccent else palette.inkMuted)
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.well)
                            .clickable { onDistillSessionToCortex(active) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Ekstrak Kapsul", style = MuseType.Meta, color = palette.inkPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.statusRedSoft)
                            .clickable { onClearAccountSession(active) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Bersihkan", style = MuseType.Meta, color = palette.statusRed)
                    }
                }
            }

            active.messages.forEach { msg ->
                Column(
                    modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("${msg.senderLabel} · ${msg.timestamp}", style = MuseType.MonoMeta, color = palette.accent)
                    Text(msg.content, style = MuseType.Body, color = palette.inkPrimary)
                    val partner = accounts.firstOrNull { it.id != active.id }
                    if (partner != null) {
                        Text(
                            text = "Oper ke ${partner.containerId} →",
                            style = MuseType.Meta,
                            color = palette.accent,
                            modifier = Modifier.clickable { onForwardMessageToAccount(active, partner, msg) }
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}
