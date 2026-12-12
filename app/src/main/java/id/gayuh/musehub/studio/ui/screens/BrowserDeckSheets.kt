package id.gayuh.musehub.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import id.gayuh.musehub.studio.core.PromptTemplate
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun BrowserToolsSheet(
    account: MuseAccount,
    promptTemplates: List<PromptTemplate>,
    onDismiss: () -> Unit,
    onInjectHandshake: (String) -> Unit,
    onInjectTemplate: (PromptTemplate) -> Unit,
    onPullToCortex: () -> Unit,
    onTriggerFailover: (Int, String) -> Unit,
    onClearCookies: () -> Unit
) {
    val palette = LocalMusePalette.current
    var objectiveDraft by remember { mutableStateOf("") }
    var failoverReason by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.scrim)
            .clickable { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(palette.surface)
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Alat Konteks · ${account.name} (${account.containerId})", style = MuseType.Title, color = palette.inkPrimary)
                Text("Tutup", style = MuseType.Label, color = palette.accent, modifier = Modifier.clickable { onDismiss() })
            }

            BasicTextField(
                value = objectiveDraft,
                onValueChange = { objectiveDraft = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.well)
                            .padding(12.dp)
                    ) {
                        if (objectiveDraft.isEmpty()) Text("Topik/tujuan sesi untuk RAG & Handshake...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent)
                    .clickable { onInjectHandshake(objectiveDraft.trim()) },
                contentAlignment = Alignment.Center
            ) {
                Text("Suntik Memori Vektor + Handshake ke Chat", style = MuseType.Label, color = palette.onAccent)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accentSoft)
                    .clickable { onPullToCortex() },
                contentAlignment = Alignment.Center
            ) {
                Text("Tarik Jawaban Terakhir ke Memori Obsidian", style = MuseType.Label, color = palette.accent)
            }

            if (promptTemplates.isNotEmpty()) {
                Text("Template Prompt Cepat", style = MuseType.Label, color = palette.inkSecondary)
                promptTemplates.take(4).forEach { tpl ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .calmCardSurface(palette, RoundedCornerShape(14.dp))
                            .clickable { onInjectTemplate(tpl) }
                            .padding(12.dp)
                    ) {
                        Text(tpl.title, style = MuseType.Label, color = palette.inkPrimary)
                        Text(tpl.category, style = MuseType.Meta, color = palette.inkSecondary)
                    }
                }
            }

            Text("Failover Kuota & Reset Sesi", style = MuseType.Label, color = palette.inkSecondary)
            BasicTextField(
                value = failoverReason,
                onValueChange = { failoverReason = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.well)
                            .padding(12.dp)
                    ) {
                        if (failoverReason.isEmpty()) Text("Alasan cooldown (opsional)...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.statusAmberSoft)
                        .clickable { onTriggerFailover(30, failoverReason) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Failover 30m", style = MuseType.Meta, color = palette.statusAmber)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.statusRedSoft)
                        .clickable { onClearCookies() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Reset Cookie Profil", style = MuseType.Meta, color = palette.statusRed)
                }
            }
        }
    }
}
