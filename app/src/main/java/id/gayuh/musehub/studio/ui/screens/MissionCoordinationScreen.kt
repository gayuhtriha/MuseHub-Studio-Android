package id.gayuh.musehub.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import id.gayuh.musehub.studio.core.CoordinationTask
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.SharedArtifactItem
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun MissionCoordinationScreen(
    accounts: List<MuseAccount>,
    tasks: List<CoordinationTask>,
    artifacts: List<SharedArtifactItem>,
    onCreateTask: (
        title: String,
        brief: String,
        assignedCid: String,
        reviewerCid: String,
        priority: String
    ) -> Unit,
    onAdvanceTaskStatus: (CoordinationTask, String) -> Unit,
    onDispatchTaskToAccountWebView: (CoordinationTask, Boolean) -> Unit,
    onDeleteTask: (String) -> Unit,
    onCreateArtifact: (title: String, kind: String, sourceCid: String, content: String) -> Unit,
    onCopyOrInjectArtifact: (SharedArtifactItem, Boolean) -> Unit,
    onDeleteArtifact: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    var subTab by remember { mutableStateOf(0) }
    var stageFilter by remember { mutableStateOf("all") }
    var showTaskForm by remember { mutableStateOf(tasks.isEmpty()) }

    var taskTitle by remember { mutableStateOf("") }
    var taskBrief by remember { mutableStateOf("") }
    var assignedCid by remember(accounts.size) {
        mutableStateOf(accounts.firstOrNull()?.containerId ?: "CTR-01")
    }
    var reviewerCid by remember(accounts.size) {
        mutableStateOf(accounts.getOrNull(1)?.containerId ?: accounts.firstOrNull()?.containerId.orEmpty())
    }
    var priority by remember { mutableStateOf("normal") }

    var artTitle by remember { mutableStateOf("") }
    var artKind by remember { mutableStateOf("Keputusan") }
    var artContent by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (accounts.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .calmCardSurface(palette, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Radar Beban Kerja & Kuota Akun", style = MuseType.Label, color = palette.inkPrimary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accounts.forEach { acc ->
                        val cd = MuseCortexEngine.formatCooldownRemaining(acc.cooldownUntilMs)
                        val activeLoad = tasks.count {
                            it.assignedContainerId == acc.containerId && it.status != "done"
                        }
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.well)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("${acc.name} (${acc.containerId})", style = MuseType.Label, color = palette.inkPrimary)
                            Text(
                                text = when {
                                    cd != null -> "Cooldown $cd · $activeLoad tugas"
                                    acc.status == "paused" -> "Dijeda · $activeLoad tugas"
                                    else -> "Siap · $activeLoad tugas aktif"
                                },
                                style = MuseType.MonoMeta,
                                color = if (cd != null) palette.statusAmber else palette.statusGreen
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.well)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Papan Tugas (${tasks.size})", "Artefak Bersama (${artifacts.size})").forEachIndexed { idx, lbl ->
                val sel = subTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) palette.surface else palette.well)
                        .clickable { subTab = idx },
                    contentAlignment = Alignment.Center
                ) {
                    Text(lbl, style = MuseType.Label, color = if (sel) palette.inkPrimary else palette.inkSecondary)
                }
            }
        }

        if (subTab == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "all" to "Semua",
                        "todo" to "Antrean",
                        "doing" to "Dikerjakan",
                        "review" to "Review Silang",
                        "done" to "Selesai"
                    ).forEach { (k, lbl) ->
                        val sel = stageFilter == k
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) palette.accent else palette.well)
                                .clickable { stageFilter = k }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, style = MuseType.Meta, color = if (sel) palette.onAccent else palette.inkSecondary)
                        }
                    }
                }
                Text(
                    text = if (showTaskForm) "Tutup" else "+ Tugas",
                    style = MuseType.Label,
                    color = palette.accent,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clickable { showTaskForm = !showTaskForm }
                )
            }

            if (showTaskForm) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmCardSurface(palette, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Delegasikan Tugas Baru Antar-Akun", style = MuseType.Title, color = palette.inkPrimary)

                    BasicTextField(
                        value = taskTitle,
                        onValueChange = { taskTitle = it },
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
                                if (taskTitle.isEmpty()) Text("Judul tugas (misal: Rancang Skema API v2)...", style = MuseType.Body, color = palette.inkMuted)
                                inner()
                            }
                        }
                    )

                    BasicTextField(
                        value = taskBrief,
                        onValueChange = { taskBrief = it },
                        textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 76.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.well)
                                    .padding(12.dp)
                            ) {
                                if (taskBrief.isEmpty()) Text("Spesifikasi tugas & kriteria selesai...", style = MuseType.Body, color = palette.inkMuted)
                                inner()
                            }
                        }
                    )

                    if (accounts.isNotEmpty()) {
                        Text("Pelaksana Utama (Eksekutor):", style = MuseType.Meta, color = palette.inkSecondary)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            accounts.forEach { acc ->
                                val sel = assignedCid == acc.containerId
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) palette.accentSoft else palette.well)
                                        .border(0.75.dp, if (sel) palette.accent else palette.hairline, RoundedCornerShape(10.dp))
                                        .clickable { assignedCid = acc.containerId }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${acc.containerId} · ${acc.name}", style = MuseType.Meta, color = palette.inkPrimary)
                                }
                            }
                        }

                        if (accounts.size >= 2) {
                            Text("Pemeriksa Silang (Reviewer):", style = MuseType.Meta, color = palette.inkSecondary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                accounts.forEach { acc ->
                                    val sel = reviewerCid == acc.containerId
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (sel) palette.accentSoft else palette.well)
                                            .border(0.75.dp, if (sel) palette.accent else palette.hairline, RoundedCornerShape(10.dp))
                                            .clickable { reviewerCid = acc.containerId }
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("${acc.containerId} · ${acc.name}", style = MuseType.Meta, color = palette.inkPrimary)
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("normal" to "Prioritas Normal", "high" to "Prioritas Tinggi").forEach { (p, lbl) ->
                            val sel = priority == p
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) palette.statusAmberSoft else palette.well)
                                    .clickable { priority = p }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, style = MuseType.Meta, color = if (sel) palette.statusAmber else palette.inkSecondary)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (taskTitle.isNotBlank()) palette.accent else palette.well)
                            .clickable(enabled = taskTitle.isNotBlank()) {
                                onCreateTask(taskTitle.trim(), taskBrief.trim(), assignedCid, reviewerCid, priority)
                                taskTitle = ""
                                taskBrief = ""
                                showTaskForm = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tambahkan ke Papan Koordinasi",
                            style = MuseType.Label,
                            color = if (taskTitle.isNotBlank()) palette.onAccent else palette.inkMuted
                        )
                    }
                }
            }

            val visibleTasks = tasks.filter { stageFilter == "all" || it.status == stageFilter }
            visibleTasks.forEach { t ->
                val stageLabel = when (t.status) {
                    "doing" -> "Dikerjakan"
                    "review" -> "Review Silang"
                    "done" -> "Selesai"
                    else -> "Antrean"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmCardSurface(palette, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.title, style = MuseType.Title, color = palette.inkPrimary)
                            Text(
                                text = "$stageLabel · Pelaksana ${t.assignedContainerId}" +
                                    (if (t.reviewerContainerId.isNotBlank()) " → Reviewer ${t.reviewerContainerId}" else ""),
                                style = MuseType.MonoMeta,
                                color = if (t.priority == "high") palette.statusAmber else palette.accent
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onDeleteTask(t.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(MuseIcons.Trash, contentDescription = "Hapus", tint = palette.statusRed, modifier = Modifier.size(17.dp))
                        }
                    }

                    if (t.brief.isNotBlank()) {
                        Text(t.brief, style = MuseType.Body, color = palette.inkSecondary)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.accent)
                                .clickable { onDispatchTaskToAccountWebView(t, false) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Utus → ${t.assignedContainerId}", style = MuseType.Meta, color = palette.onAccent)
                        }

                        if (t.reviewerContainerId.isNotBlank() && t.reviewerContainerId != t.assignedContainerId) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.well)
                                    .clickable { onDispatchTaskToAccountWebView(t, true) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Review → ${t.reviewerContainerId}", style = MuseType.Meta, color = palette.accent)
                            }
                        }

                        val nextStage = when (t.status) {
                            "todo" -> "doing" to "Mulai"
                            "doing" -> "review" to "Ke Review"
                            "review" -> "done" to "Selesai"
                            else -> "todo" to "Buka Lagi"
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.well)
                                .clickable { onAdvanceTaskStatus(t, nextStage.first) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(nextStage.second, style = MuseType.Meta, color = palette.inkPrimary)
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .calmCardSurface(palette, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Simpan Artefak / Keputusan Final", style = MuseType.Title, color = palette.inkPrimary)

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Keputusan", "Arsitektur", "Kode", "Prompt").forEach { k ->
                        val sel = artKind == k
                        Box(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) palette.accent else palette.well)
                                .clickable { artKind = k }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(k, style = MuseType.Meta, color = if (sel) palette.onAccent else palette.inkSecondary)
                        }
                    }
                }

                BasicTextField(
                    value = artTitle,
                    onValueChange = { artTitle = it },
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
                            if (artTitle.isEmpty()) Text("Judul artefak / kontrak API...", style = MuseType.Body, color = palette.inkMuted)
                            inner()
                        }
                    }
                )

                BasicTextField(
                    value = artContent,
                    onValueChange = { artContent = it },
                    textStyle = MuseType.MonoMeta.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 88.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.well)
                                .padding(12.dp)
                        ) {
                            if (artContent.isEmpty()) Text("Tempel potongan kode, endpoint, atau kesepakatan final...", style = MuseType.Meta, color = palette.inkMuted)
                            inner()
                        }
                    }
                )

                val canSaveArt = artTitle.isNotBlank() && artContent.isNotBlank()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (canSaveArt) palette.accent else palette.well)
                        .clickable(enabled = canSaveArt) {
                            onCreateArtifact(
                                artTitle.trim(),
                                artKind,
                                accounts.firstOrNull()?.containerId ?: "CTR-01",
                                artContent.trim()
                            )
                            artTitle = ""
                            artContent = ""
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sematkan ke Rak Artefak Bersama",
                        style = MuseType.Label,
                        color = if (canSaveArt) palette.onAccent else palette.inkMuted
                    )
                }
            }

            artifacts.forEach { art ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmCardSurface(palette, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(art.title, style = MuseType.Title, color = palette.inkPrimary)
                            Text("${art.kind} · ${art.sourceContainerId} · ${art.updatedAt}", style = MuseType.MonoMeta, color = palette.accent)
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onDeleteArtifact(art.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(MuseIcons.Trash, contentDescription = "Hapus", tint = palette.statusRed, modifier = Modifier.size(17.dp))
                        }
                    }
                    Text(art.content, style = MuseType.MonoMeta, color = palette.inkPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.well)
                                .clickable { onCopyOrInjectArtifact(art, false) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Salin", style = MuseType.Meta, color = palette.inkPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accentSoft)
                                .clickable { onCopyOrInjectArtifact(art, true) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Suntik ke Tab Browser Aktif", style = MuseType.Meta, color = palette.accent)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
