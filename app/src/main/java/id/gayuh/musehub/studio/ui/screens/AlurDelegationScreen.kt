package id.gayuh.musehub.studio.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.gayuh.musehub.studio.core.MuseRustRuntime
import id.gayuh.musehub.studio.core.ProjectWorkspace
import id.gayuh.musehub.studio.core.SeatHealthInfo
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface
import uniffi.musehub_core.DelegationEdge
import uniffi.musehub_core.DelegationNode
import uniffi.musehub_core.ProjectDelegationGraph
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlurDelegationScreen(
    projects: List<ProjectWorkspace>,
    activeProject: ProjectWorkspace?,
    rustRuntime: MuseRustRuntime,
    unhealthySeats: List<SeatHealthInfo>,
    onExportMarkdown: (String, String) -> Unit
) {
    val palette = LocalMusePalette.current
    val context = LocalContext.current
    val rustProjects = remember(projects) { rustRuntime.listProjects() }
    var selectedProjId by remember(activeProject?.id, rustProjects) {
        mutableStateOf(
            activeProject?.id
                ?: rustProjects.firstOrNull()?.projectId
                ?: projects.firstOrNull()?.id.orEmpty()
        )
    }

    val graph: ProjectDelegationGraph? = remember(selectedProjId, projects) {
        if (selectedProjId.isNotBlank()) rustRuntime.getProjectDelegationGraph(selectedProjId) else null
    }
    val selectedWorkspace = projects.find { it.id == selectedProjId } ?: activeProject

    var inspectedNode by remember { mutableStateOf<DelegationNode?>(null) }
    var inspectedEdge by remember { mutableStateOf<DelegationEdge?>(null) }

    val reportMarkdown = remember(graph, selectedWorkspace) {
        buildAlurMarkdownReport(selectedWorkspace, graph)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Project Selector & Export Actions
        item {
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(18.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Topologi Delegasi Swarm", style = MuseType.Title, color = palette.inkPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Bagikan",
                            style = MuseType.Meta,
                            color = palette.inkPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.well)
                                .clickable {
                                    val title = selectedWorkspace?.title ?: "Laporan Alur"
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Laporan Alur $title")
                                        putExtra(Intent.EXTRA_TEXT, reportMarkdown)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Bagikan Laporan"))
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "Simpan .md",
                            style = MuseType.Meta,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accentSoft)
                                .clickable {
                                    val title = (selectedWorkspace?.title ?: "Laporan_Alur").replace(" ", "_")
                                    onExportMarkdown(title, reportMarkdown)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val selectorItems = if (rustProjects.isNotEmpty()) {
                        rustProjects.map { it.projectId to it.projectTitle }
                    } else {
                        projects.map { it.id to it.title }
                    }
                    selectorItems.forEach { (pid, title) ->
                        val active = pid == selectedProjId
                        Text(
                            text = title,
                            style = MuseType.Meta,
                            color = if (active) palette.onAccent else palette.inkPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) palette.accent else palette.well)
                                .clickable { selectedProjId = pid }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 2. Summary Metrics
        item {
            val totalSteps = graph?.steps?.size ?: 0
            val activeNodes = graph?.nodes?.count { it.seatId != "USER" } ?: 0
            val avgMs = if (graph != null && graph.steps.isNotEmpty()) {
                graph.steps.map { it.durationMs.toLong() }.average().toLong()
            } else 0L

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricMiniCard("Total Handoff", "$totalSteps", palette.accent, Modifier.weight(1f))
                MetricMiniCard("Seat Terlibat", "$activeNodes", palette.statusGreen, Modifier.weight(1f))
                MetricMiniCard("Rata-rata", if (avgMs > 0) "${avgMs / 1000}s" else "-", palette.inkPrimary, Modifier.weight(1f))
            }
        }

        // 3. Pure Compose Canvas Interactive Topology Graph
        item {
            val nodes = graph?.nodes.orEmpty().ifEmpty {
                listOf(
                    DelegationNode("CTR-01", "Orchestrator", 0u, "idle"),
                    DelegationNode("CTR-02", "Worker", 0u, "idle"),
                    DelegationNode("CTR-03", "Worker", 0u, "idle"),
                    DelegationNode("CTR-04", "Worker", 0u, "idle"),
                    DelegationNode("CTR-05", "Worker", 0u, "idle")
                )
            }
            val edges = graph?.edges.orEmpty()

            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(20.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Grafik Interaktif (Ketuk node/panah untuk detail)", style = MuseType.Meta, color = palette.inkMuted)
                DelegationTopologyCanvas(
                    nodes = nodes,
                    edges = edges,
                    unhealthySeats = unhealthySeats,
                    onTapNode = { inspectedNode = it; inspectedEdge = null },
                    onTapEdge = { inspectedEdge = it; inspectedNode = null }
                )
            }
        }

        // 4. Chronological Timeline
        item {
            Text("Linimasa Delegasi", style = MuseType.Label, color = palette.inkPrimary)
        }
        val steps = graph?.steps.orEmpty()
        if (steps.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(16.dp)).padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Belum ada delegasi tercatat pada project ini. Kirim brief di tab Studio untuk melihat alur live.",
                        style = MuseType.Meta,
                        color = palette.inkMuted
                    )
                }
            }
        } else {
            items(steps) { step ->
                val statusColor = when (step.status.lowercase()) {
                    "done" -> palette.statusGreen
                    "error", "unhealthy" -> palette.statusRed
                    else -> palette.statusAmber
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmCardSurface(palette, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "#${step.stepIndex} · ${step.fromSeat} → ${step.toSeat}",
                            style = MuseType.Label,
                            color = palette.inkPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                            Text(
                                text = "${step.status} · ${step.durationMs.toLong() / 1000}s",
                                style = MuseType.Meta,
                                color = statusColor
                            )
                        }
                    }
                    if (step.briefPreview.isNotBlank()) {
                        Text(step.briefPreview, style = MuseType.Meta, color = palette.inkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (inspectedNode != null || inspectedEdge != null) {
        ModalBottomSheet(
            onDismissRequest = { inspectedNode = null; inspectedEdge = null },
            containerColor = palette.surface
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                inspectedNode?.let { node ->
                    Text("Detail Node · ${node.seatId}", style = MuseType.Title, color = palette.inkPrimary)
                    Text("Peran: ${node.roleLabel.ifBlank { "Agent" }}", style = MuseType.Body, color = palette.inkSecondary)
                    Text("Total Tugas: ${node.taskCount} · Status: ${node.activeStatus}", style = MuseType.Meta, color = palette.accent)
                }
                inspectedEdge?.let { edge ->
                    Text("Detail Alur · ${edge.fromSeat} → ${edge.toSeat}", style = MuseType.Title, color = palette.inkPrimary)
                    Text(
                        "Total Handoff: ${edge.handoffCount} · Sukses: ${edge.successCount} · Gagal: ${edge.failedCount}",
                        style = MuseType.Body,
                        color = palette.inkSecondary
                    )
                    Text("Rata-rata Durasi: ${edge.avgDurationMs.toLong() / 1000} detik", style = MuseType.Meta, color = palette.accent)
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun MetricMiniCard(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val palette = LocalMusePalette.current
    Column(
        modifier = modifier
            .calmCardSurface(palette, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MuseType.Meta, color = palette.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MuseType.Title, color = valueColor)
    }
}

@Composable
private fun DelegationTopologyCanvas(
    nodes: List<DelegationNode>,
    edges: List<DelegationEdge>,
    unhealthySeats: List<SeatHealthInfo>,
    onTapNode: (DelegationNode) -> Unit,
    onTapEdge: (DelegationEdge) -> Unit
) {
    val palette = LocalMusePalette.current
    val textMeasurer = rememberTextMeasurer()
    val filteredNodes = remember(nodes) {
        nodes.filter { it.seatId != "USER" }.distinctBy { it.seatId }.take(6)
    }

    var nodePositions by remember { mutableStateOf<Map<String, Offset>>(emptyMap()) }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.well)
            .pointerInput(filteredNodes, edges, nodePositions) {
                detectTapGestures { tap ->
                    val hitNode = filteredNodes.firstOrNull { n ->
                        val pos = nodePositions[n.seatId] ?: return@firstOrNull false
                        hypot(tap.x - pos.x, tap.y - pos.y) <= 44f
                    }
                    if (hitNode != null) {
                        onTapNode(hitNode)
                        return@detectTapGestures
                    }
                    val hitEdge = edges.firstOrNull { e ->
                        val p1 = nodePositions[e.fromSeat] ?: return@firstOrNull false
                        val p2 = nodePositions[e.toSeat] ?: return@firstOrNull false
                        val mid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                        hypot(tap.x - mid.x, tap.y - mid.y) <= 36f
                    }
                    if (hitEdge != null) onTapEdge(hitEdge)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val positions = mutableMapOf<String, Offset>()
        val apex = filteredNodes.find { it.seatId == "CTR-01" } ?: filteredNodes.firstOrNull()
        val workers = filteredNodes.filter { it.seatId != apex?.seatId }

        if (apex != null) {
            positions[apex.seatId] = Offset(w * 0.5f, h * 0.23f)
        }
        val count = workers.size.coerceAtLeast(1)
        workers.forEachIndexed { idx, worker ->
            val x = w * ((idx + 1f) / (count + 1f))
            val y = h * 0.74f
            positions[worker.seatId] = Offset(x, y)
        }
        nodePositions = positions

        // Draw directed edges
        edges.forEach { edge ->
            val start = positions[edge.fromSeat] ?: return@forEach
            val end = positions[edge.toSeat] ?: return@forEach
            val edgeColor = when {
                edge.failedCount > 0u -> palette.statusRed
                edge.successCount > 0u -> palette.statusGreen
                else -> palette.accent
            }
            val angle = atan2(end.y - start.y, end.x - start.x)
            val r = 34f
            val p1 = Offset(start.x + r * cos(angle), start.y + r * sin(angle))
            val p2 = Offset(end.x - r * cos(angle), end.y - r * sin(angle))
            drawLine(color = edgeColor, start = p1, end = p2, strokeWidth = 3.5f)

            val arrowLen = 14f
            val path = Path().apply {
                moveTo(p2.x, p2.y)
                lineTo(p2.x - arrowLen * cos(angle - 0.45f), p2.y - arrowLen * sin(angle - 0.45f))
                lineTo(p2.x - arrowLen * cos(angle + 0.45f), p2.y - arrowLen * sin(angle + 0.45f))
                close()
            }
            drawPath(path, color = edgeColor)

            val mid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
            drawCircle(color = palette.surface, radius = 14f, center = mid)
            val countLayout = textMeasurer.measure(
                text = "${edge.handoffCount}x",
                style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = edgeColor)
            )
            drawText(
                textLayoutResult = countLayout,
                topLeft = Offset(mid.x - countLayout.size.width / 2f, mid.y - countLayout.size.height / 2f)
            )
        }

        // Draw nodes
        filteredNodes.forEach { node ->
            val center = positions[node.seatId] ?: return@forEach
            val bad = unhealthySeats.any { it.seatId == node.seatId }
            val nodeColor = when {
                bad || node.activeStatus == "error" -> palette.statusRed
                node.activeStatus == "done" -> palette.statusGreen
                node.taskCount > 0u -> palette.accent
                else -> palette.inkMuted
            }
            drawCircle(color = palette.surface, radius = 32f, center = center)
            drawCircle(color = nodeColor, radius = 32f, center = center, style = Stroke(width = 4f))

            val labelLayout = textMeasurer.measure(
                text = node.seatId,
                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.inkPrimary)
            )
            drawText(
                textLayoutResult = labelLayout,
                topLeft = Offset(center.x - labelLayout.size.width / 2f, center.y - labelLayout.size.height / 2f)
            )
        }
    }
}

private fun buildAlurMarkdownReport(
    project: ProjectWorkspace?,
    graph: ProjectDelegationGraph?
): String = buildString {
    val title = project?.title ?: graph?.projectTitle ?: "MuseHub Project"
    appendLine("# Laporan Alur & Percakapan: $title")
    appendLine()
    if (graph != null && graph.steps.isNotEmpty()) {
        appendLine("## Ringkasan Delegasi")
        graph.steps.forEach { s ->
            appendLine("- **#${s.stepIndex}** `${s.fromSeat} → ${s.toSeat}` (${s.status}, ${s.durationMs.toLong() / 1000}s): ${s.briefPreview}")
        }
        appendLine()
    }
    if (project != null && project.chatMessages.isNotEmpty()) {
        appendLine("## Transkrip Percakapan")
        project.chatMessages.forEach { msg ->
            appendLine("### ${msg.senderName} (${msg.senderContainerId.ifBlank { msg.senderRole }}) · ${msg.timestamp}")
            appendLine(msg.displayContent)
            appendLine()
        }
    }
}
