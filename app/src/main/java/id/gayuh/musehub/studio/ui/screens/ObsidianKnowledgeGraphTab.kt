package id.gayuh.musehub.studio.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseVectorVaultEngine
import id.gayuh.musehub.studio.core.ObsidianMemoryNode
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface
import kotlin.math.hypot

@Composable
fun ObsidianKnowledgeGraphTab(
    accounts: List<MuseAccount>,
    activeAccount: MuseAccount?,
    nodes: List<ObsidianMemoryNode>,
    selectedGraphNodeId: String?,
    onSelectGraphNodeId: (String) -> Unit,
    onInjectRagPacketToActiveBrowser: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    val (gNodes, gEdges) = remember(accounts, nodes) {
        MuseVectorVaultEngine.buildKnowledgeGraph(accounts, nodes)
    }
    val selectedNote = nodes.find { it.id == selectedGraphNodeId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .calmCardSurface(palette, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Graf Pengetahuan Obsidian Antar-Muse", style = MuseType.Title, color = palette.inkPrimary)
        Text(
            text = "Pusat biru = Global Memory · Lingkaran hijau = Akun CTR-XX · Titik = Node Memori & [[WikiLink]]. Ketuk titik mana pun untuk melihat detail.",
            style = MuseType.Meta,
            color = palette.inkSecondary
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.well)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(gNodes) {
                        detectTapGestures { tapOffset ->
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val nearest = gNodes
                                .filter { it.refNodeId != null }
                                .minByOrNull { gn ->
                                    hypot(gn.normX * w - tapOffset.x, gn.normY * h - tapOffset.y)
                                }
                            if (nearest != null && nearest.refNodeId != null) {
                                val dist = hypot(nearest.normX * w - tapOffset.x, nearest.normY * h - tapOffset.y)
                                if (dist <= 72f) {
                                    onSelectGraphNodeId(nearest.refNodeId)
                                }
                            }
                        }
                    }
            ) {
                val posById = gNodes.associate { it.id to Offset(it.normX * size.width, it.normY * size.height) }

                gEdges.forEach { edge ->
                    val p1 = posById[edge.fromId]
                    val p2 = posById[edge.toId]
                    if (p1 != null && p2 != null) {
                        drawLine(
                            color = if (edge.isWikiLink) palette.accent else palette.inkMuted.copy(alpha = 0.45f),
                            start = p1,
                            end = p2,
                            strokeWidth = if (edge.isWikiLink) 3.5f else 2f
                        )
                    }
                }

                gNodes.forEach { gn ->
                    val center = posById[gn.id] ?: return@forEach
                    val (nodeColor, radius) = when (gn.kind) {
                        "GLOBAL_HUB" -> palette.accent to 22f
                        "ACCOUNT" -> palette.statusGreen to 16f
                        else -> {
                            val isSel = gn.refNodeId != null && gn.refNodeId == selectedGraphNodeId
                            (if (isSel) palette.statusAmber else palette.inkPrimary) to (if (isSel) 15f else 11f)
                        }
                    }
                    drawCircle(color = nodeColor.copy(alpha = 0.22f), radius = radius + 8f, center = center)
                    drawCircle(color = nodeColor, radius = radius, center = center)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            nodes.forEach { n ->
                val sel = n.id == selectedGraphNodeId
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) palette.accent else palette.well)
                        .clickable { onSelectGraphNodeId(n.id) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("[[${n.title}]]", style = MuseType.Meta, color = if (sel) palette.onAccent else palette.inkPrimary)
                }
            }
        }

        if (selectedNote != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.well)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("[[${selectedNote.title}]] (${selectedNote.scope})", style = MuseType.Title, color = palette.inkPrimary)
                Text(selectedNote.content, style = MuseType.Body, color = palette.inkSecondary)
                if (activeAccount != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent)
                            .clickable { onInjectRagPacketToActiveBrowser(selectedNote.title) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Suntik Node & Graf Terkait ke ${activeAccount.containerId}", style = MuseType.Label, color = palette.onAccent)
                    }
                }
            }
        }
    }
}
