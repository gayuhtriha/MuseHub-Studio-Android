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
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.OperatorNote
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun OperatorNotesScreen(
    notes: List<OperatorNote>,
    onCreateNote: (title: String, content: String, category: String, tags: List<String>) -> Unit,
    onTogglePinNote: (String) -> Unit,
    onAddChecklistItem: (noteId: String, text: String) -> Unit,
    onToggleChecklistItem: (noteId: String, chkId: String) -> Unit,
    onPromoteNoteToCapsule: (OperatorNote) -> Unit,
    onDeleteNote: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("ide") }
    var tagsRaw by remember { mutableStateOf("") }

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
            Text("Catatan & Ide Operator", style = MuseType.Title, color = palette.inkPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ide", "arsitektur", "bug", "pribadi").forEach { c ->
                    val sel = category == c
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) palette.accent else palette.well)
                            .clickable { category = c }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(c, style = MuseType.Meta, color = if (sel) palette.onAccent else palette.inkPrimary)
                    }
                }
            }
            BasicTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (title.isEmpty()) Text("Judul catatan...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            BasicTextField(
                value = content,
                onValueChange = { content = it },
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (content.isEmpty()) Text("Tulis catatan, ide fitur, atau daftar tugas...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            BasicTextField(
                value = tagsRaw,
                onValueChange = { tagsRaw = it },
                singleLine = true,
                textStyle = MuseType.MonoMeta.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.well).padding(12.dp)) {
                        if (tagsRaw.isEmpty()) Text("Tag koma (opsional)...", style = MuseType.Meta, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (title.isNotBlank() || content.isNotBlank()) palette.accent else palette.well)
                    .clickable(enabled = title.isNotBlank() || content.isNotBlank()) {
                        onCreateNote(title.ifBlank { "Catatan" }, content, category, MuseCortexEngine.parseTagsInput(tagsRaw))
                        title = ""; content = ""; tagsRaw = ""
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Catatan", style = MuseType.Label, color = if (title.isNotBlank() || content.isNotBlank()) palette.onAccent else palette.inkMuted)
            }
        }

        notes.sortedByDescending { it.pinned }.forEach { note ->
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(18.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(if (note.pinned) "📌 ${note.title}" else note.title, style = MuseType.Title, color = palette.inkPrimary)
                        Text("${note.category} · ${note.updatedAt}", style = MuseType.MonoMeta, color = palette.inkSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (note.pinned) "Unpin" else "Pin", style = MuseType.Meta, color = palette.accent, modifier = Modifier.clickable { onTogglePinNote(note.id) })
                        Icon(MuseIcons.Trash, contentDescription = "Hapus", tint = palette.statusRed, modifier = Modifier.size(17.dp).clickable { onDeleteNote(note.id) })
                    }
                }
                if (note.content.isNotBlank()) Text(note.content, style = MuseType.Body, color = palette.inkPrimary)
                note.checklist.forEach { chk ->
                    Text(
                        text = "${if (chk.done) "[x]" else "[ ]"} ${chk.text}",
                        style = MuseType.Meta,
                        color = if (chk.done) palette.statusGreen else palette.inkPrimary,
                        modifier = Modifier.clickable { onToggleChecklistItem(note.id, chk.id) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("+ Checklist", style = MuseType.Meta, color = palette.inkSecondary, modifier = Modifier.clickable { onAddChecklistItem(note.id, "Item tindak lanjut") })
                    Text("Promosikan ke Kapsul", style = MuseType.Meta, color = palette.accent, modifier = Modifier.clickable { onPromoteNoteToCapsule(note) })
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}
