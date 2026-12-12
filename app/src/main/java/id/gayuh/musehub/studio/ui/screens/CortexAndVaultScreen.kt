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
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.ProjectCapsule
import id.gayuh.musehub.studio.core.PromptTemplate
import id.gayuh.musehub.studio.core.SharedCortexState
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun CortexAndVaultScreen(
    cortex: SharedCortexState,
    promptTemplates: List<PromptTemplate>,
    activeAccount: MuseAccount?,
    pulledDraftText: String,
    onClearPulledDraft: () -> Unit,
    onSaveGlobalDna: (String) -> Unit,
    onDistillAndSaveCapsule: (String) -> Unit,
    onDeleteCapsule: (String) -> Unit,
    onAddPromptTemplate: (title: String, category: String, body: String) -> Unit,
    onDeletePromptTemplate: (String) -> Unit,
    onCopyCapsule: (ProjectCapsule) -> Unit,
    onCopyAgentsAndStateBundle: () -> Unit
) {
    val palette = LocalMusePalette.current
    var dnaDraft by remember(cortex.globalDna) { mutableStateOf(cortex.globalDna) }
    var rawTranscript by remember(pulledDraftText) { mutableStateOf(pulledDraftText) }
    var tplTitle by remember { mutableStateOf("") }
    var tplBody by remember { mutableStateOf("") }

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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Global DNA & Bundel AGENTS", style = MuseType.Title, color = palette.inkPrimary)
                Text("Salin AGENTS+STATE", style = MuseType.Label, color = palette.accent, modifier = Modifier.clickable { onCopyAgentsAndStateBundle() })
            }
            BasicTextField(
                value = dnaDraft,
                onValueChange = { dnaDraft = it },
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (dnaDraft.isEmpty()) Text("Global DNA untuk ${activeAccount?.containerId ?: "semua akun"}...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(palette.accent).clickable { onSaveGlobalDna(dnaDraft) },
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Global DNA", style = MuseType.Label, color = palette.onAccent)
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Ekstrak Transkrip ke Kapsul", style = MuseType.Title, color = palette.inkPrimary)
            BasicTextField(
                value = rawTranscript,
                onValueChange = { rawTranscript = it },
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (rawTranscript.isEmpty()) Text("Tempel ringkasan/transkrip sesi...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (rawTranscript.isNotBlank()) palette.accent else palette.well)
                    .clickable(enabled = rawTranscript.isNotBlank()) {
                        onDistillAndSaveCapsule(rawTranscript)
                        rawTranscript = ""
                        onClearPulledDraft()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Kapsul Baru", style = MuseType.Label, color = if (rawTranscript.isNotBlank()) palette.onAccent else palette.inkMuted)
            }
        }

        cortex.projectCapsules.forEach { cap ->
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(16.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cap.name, style = MuseType.Title, color = palette.inkPrimary, modifier = Modifier.weight(1f))
                    Icon(MuseIcons.Trash, contentDescription = "Hapus", tint = palette.statusRed, modifier = Modifier.size(17.dp).clickable { onDeleteCapsule(cap.id) })
                }
                Text(cap.summary, style = MuseType.Body, color = palette.inkSecondary)
                Text("Salin Kapsul", style = MuseType.Meta, color = palette.accent, modifier = Modifier.clickable { onCopyCapsule(cap) })
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Prompt Vault (${promptTemplates.size})", style = MuseType.Title, color = palette.inkPrimary)
            BasicTextField(
                value = tplTitle,
                onValueChange = { tplTitle = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (tplTitle.isEmpty()) Text("Judul template...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            BasicTextField(
                value = tplBody,
                onValueChange = { tplBody = it },
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (tplBody.isEmpty()) Text("Isi prompt...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (tplTitle.isNotBlank() && tplBody.isNotBlank()) palette.accent else palette.well)
                    .clickable(enabled = tplTitle.isNotBlank() && tplBody.isNotBlank()) {
                        onAddPromptTemplate(tplTitle, "Custom", tplBody)
                        tplTitle = ""; tplBody = ""
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Tambah Template", style = MuseType.Label, color = if (tplTitle.isNotBlank() && tplBody.isNotBlank()) palette.onAccent else palette.inkMuted)
            }

            promptTemplates.forEach { tpl ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tpl.title, style = MuseType.Label, color = palette.inkPrimary)
                        Text(tpl.category, style = MuseType.Meta, color = palette.inkSecondary)
                    }
                    Icon(MuseIcons.Trash, contentDescription = "Hapus", tint = palette.statusRed, modifier = Modifier.size(16.dp).clickable { onDeletePromptTemplate(tpl.id) })
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}
