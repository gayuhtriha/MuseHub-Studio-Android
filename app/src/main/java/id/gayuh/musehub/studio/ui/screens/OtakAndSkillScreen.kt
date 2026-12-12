package id.gayuh.musehub.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.gayuh.musehub.studio.core.CapabilityEntry
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.ObsidianMemoryNode
import id.gayuh.musehub.studio.core.SkillVaultItem
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun OtakAndSkillScreen(
    accounts: List<MuseAccount>,
    activeAccount: MuseAccount?,
    globalDna: String,
    nodes: List<ObsidianMemoryNode>,
    skills: List<SkillVaultItem>,
    capabilities: List<CapabilityEntry>,
    onSaveGlobalDna: (String) -> Unit,
    onCreateMemoryNode: (String, String, String, List<String>, Boolean) -> Unit,
    onTogglePinNode: (String) -> Unit,
    onDeleteNode: (String) -> Unit,
    onInjectRagPacketToActiveBrowser: (String) -> Unit,
    onToggleArchiveSkill: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    var subTab by remember { mutableStateOf("OBSIDIAN") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "OBSIDIAN" to "Obsidian 128-dim",
                "SKILLS" to "SkillVault (${skills.count { !it.archived }})",
                "CAPABILITIES" to "Capability (${capabilities.size})"
            ).forEach { (key, label) ->
                val selected = subTab == key
                Text(
                    text = label,
                    style = MuseType.Meta,
                    color = if (selected) palette.onAccent else palette.inkPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) palette.accent else palette.well)
                        .clickable { subTab = key }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        when (subTab) {
            "OBSIDIAN" -> Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                ObsidianVectorVaultScreen(
                    accounts = accounts,
                    activeAccount = activeAccount,
                    globalDna = globalDna,
                    nodes = nodes,
                    onSaveGlobalDna = onSaveGlobalDna,
                    onCreateMemoryNode = onCreateMemoryNode,
                    onTogglePinNode = onTogglePinNode,
                    onDeleteNode = onDeleteNode,
                    onInjectRagPacketToActiveBrowser = onInjectRagPacketToActiveBrowser
                )
            }

            "SKILLS" -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (skills.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().calmCardSurface(palette).padding(20.dp), contentAlignment = Alignment.Center) {
                            Text("SkillVault masih kosong. Skill otomatis terdistilasi saat project selesai.", style = MuseType.Label, color = palette.inkMuted)
                        }
                    }
                } else {
                    items(skills, key = { it.id }) { sk ->
                        Column(
                            modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(18.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("[${sk.category}] ${sk.title} · v${sk.version}", style = MuseType.Label, color = palette.inkPrimary, modifier = Modifier.weight(1f))
                                Text(
                                    text = "${(sk.confidenceScore * 100).toInt()}%",
                                    style = MuseType.Meta,
                                    color = if (sk.archived) palette.statusRed else palette.statusGreen
                                )
                            }
                            Text(sk.summary, style = MuseType.Meta, color = palette.inkSecondary)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Sumber: ${sk.sourceContainerId.ifBlank { "Swarm" }}", style = MuseType.Meta, color = palette.inkMuted)
                                Text(
                                    text = if (sk.archived) "Aktifkan" else "Arsipkan",
                                    style = MuseType.Meta,
                                    color = palette.accent,
                                    modifier = Modifier.clickable { onToggleArchiveSkill(sk.id) }
                                )
                            }
                        }
                    }
                }
            }

            else -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (capabilities.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().calmCardSurface(palette).padding(20.dp), contentAlignment = Alignment.Center) {
                            Text("Belum ada MCP, CLI, atau Space persisten tercatat.", style = MuseType.Label, color = palette.inkMuted)
                        }
                    }
                } else {
                    items(capabilities, key = { it.id }) { cap ->
                        Column(
                            modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(18.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("[${cap.kind}] ${cap.name}", style = MuseType.Label, color = palette.inkPrimary)
                                Text(cap.containerId, style = MuseType.Meta, color = palette.accent)
                            }
                            if (cap.usageNote.isNotBlank()) {
                                Text(cap.usageNote, style = MuseType.Meta, color = palette.inkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
