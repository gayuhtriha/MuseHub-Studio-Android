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
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.MuseVectorVaultEngine
import id.gayuh.musehub.studio.core.ObsidianMemoryNode
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun ObsidianVectorVaultScreen(
    accounts: List<MuseAccount>,
    activeAccount: MuseAccount?,
    globalDna: String,
    nodes: List<ObsidianMemoryNode>,
    onSaveGlobalDna: (String) -> Unit,
    onCreateMemoryNode: (
        title: String,
        content: String,
        scope: String,
        tags: List<String>,
        pinned: Boolean
    ) -> Unit,
    onTogglePinNode: (String) -> Unit,
    onDeleteNode: (String) -> Unit,
    onInjectRagPacketToActiveBrowser: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    var subTab by remember { mutableStateOf(0) }
    var semanticQuery by remember { mutableStateOf("") }
    var scopeFilter by remember { mutableStateOf("ALL") }

    var showComposer by remember { mutableStateOf(nodes.isEmpty()) }
    var newTitle by remember { mutableStateOf("") }
    var newBody by remember { mutableStateOf("") }
    var newScope by remember { mutableStateOf("GLOBAL") }
    var newTagsRaw by remember { mutableStateOf("") }

    var dnaDraft by remember(globalDna) { mutableStateOf(globalDna) }
    var selectedGraphNodeId by remember { mutableStateOf<String?>(null) }

    val searchHits = remember(semanticQuery, nodes, scopeFilter, activeAccount?.containerId) {
        MuseVectorVaultEngine.searchSemantic(
            query = semanticQuery,
            nodes = nodes,
            scopeFilter = scopeFilter,
            activeContainerId = activeAccount?.containerId.orEmpty(),
            topK = 20
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.well)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Vektor (${nodes.size})", "Graf Obsidian", "Global Memory").forEachIndexed { idx, lbl ->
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
                    Text(lbl, style = MuseType.Meta, color = if (sel) palette.inkPrimary else palette.inkSecondary)
                }
            }
        }

        if (subTab == 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .calmCardSurface(palette, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Pencarian Vektor Semantik & [[WikiLink]]", style = MuseType.Label, color = palette.inkPrimary)
                    Text(
                        text = if (showComposer) "Tutup Editor" else "+ Memori Baru",
                        style = MuseType.Label,
                        color = palette.accent,
                        modifier = Modifier.clickable { showComposer = !showComposer }
                    )
                }

                BasicTextField(
                    value = semanticQuery,
                    onValueChange = { semanticQuery = it },
                    singleLine = true,
                    textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.well)
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            if (semanticQuery.isEmpty()) {
                                Text("Cari makna vektor, topik, atau [[judul]]...", style = MuseType.Body, color = palette.inkMuted)
                            }
                            inner()
                        }
                    }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "Semua Memori",
                        "GLOBAL" to "Global",
                        "SHARED_MUSE" to "Antar-Muse",
                        "ACCOUNT" to (activeAccount?.containerId ?: "Akun Ini")
                    ).forEach { (k, lbl) ->
                        val sel = scopeFilter == k
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) palette.accent else palette.well)
                                .clickable { scopeFilter = k }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, style = MuseType.Meta, color = if (sel) palette.onAccent else palette.inkSecondary)
                        }
                    }
                }

                if (activeAccount != null && (nodes.isNotEmpty() || globalDna.isNotBlank())) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent)
                            .clickable { onInjectRagPacketToActiveBrowser(semanticQuery) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(MuseIcons.Sparkles, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(17.dp))
                            Text(
                                text = "Suntik Top-K Memori Vektor + Global ke ${activeAccount.containerId}",
                                style = MuseType.Label,
                                color = palette.onAccent
                            )
                        }
                    }
                }
            }

            if (showComposer) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmCardSurface(palette, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Tambah Node Memori Obsidian", style = MuseType.Title, color = palette.inkPrimary)

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "GLOBAL" to "Global Memory",
                            "SHARED_MUSE" to "Antar-Muse",
                            "ACCOUNT" to (activeAccount?.containerId ?: "Khusus Akun")
                        ).forEach { (sc, lbl) ->
                            val sel = newScope == sc
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) palette.accentSoft else palette.well)
                                    .border(0.75.dp, if (sel) palette.accent else palette.hairline, RoundedCornerShape(10.dp))
                                    .clickable { newScope = sc }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, style = MuseType.Meta, color = palette.inkPrimary)
                            }
                        }
                    }

                    BasicTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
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
                                if (newTitle.isEmpty()) Text("Judul node (bisa dirujuk dengan [[Judul]])...", style = MuseType.Body, color = palette.inkMuted)
                                inner()
                            }
                        }
                    )

                    BasicTextField(
                        value = newBody,
                        onValueChange = { newBody = it },
                        textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 96.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.well)
                                    .padding(12.dp)
                            ) {
                                if (newBody.isEmpty()) {
                                    Text(
                                        text = "Tulis fakta, arsitektur, atau keputusan. Gunakan [[Judul Lain]] untuk membuat tautan graf otomatis antar memori...",
                                        style = MuseType.Body,
                                        color = palette.inkMuted
                                    )
                                }
                                inner()
                            }
                        }
                    )

                    BasicTextField(
                        value = newTagsRaw,
                        onValueChange = { newTagsRaw = it },
                        singleLine = true,
                        textStyle = MuseType.MonoMeta.copy(color = palette.inkPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.well)
                                    .padding(12.dp)
                            ) {
                                if (newTagsRaw.isEmpty()) Text("Tag koma (misal: arsitektur, api, riset)...", style = MuseType.Meta, color = palette.inkMuted)
                                inner()
                            }
                        }
                    )

                    val canSave = newTitle.isNotBlank() && newBody.isNotBlank()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (canSave) palette.accent else palette.well)
                            .clickable(enabled = canSave) {
                                onCreateMemoryNode(
                                    newTitle.trim(),
                                    newBody.trim(),
                                    newScope,
                                    MuseCortexEngine.parseTagsInput(newTagsRaw),
                                    newScope == "GLOBAL"
                                )
                                newTitle = ""
                                newBody = ""
                                newTagsRaw = ""
                                showComposer = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Indeks Vektor & Simpan ke Obsidian Vault",
                            style = MuseType.Label,
                            color = if (canSave) palette.onAccent else palette.inkMuted
                        )
                    }
                }
            }

            searchHits.forEach { hit ->
                val n = hit.node
                val backlinks = remember(n.id, nodes) { MuseVectorVaultEngine.findBacklinks(n, nodes) }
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
                            Text(
                                text = if (n.pinned) "📌 [[${n.title}]]" else "[[${n.title}]]",
                                style = MuseType.Title,
                                color = palette.inkPrimary
                            )
                            Text(
                                text = "${n.scope} · Sumber ${n.sourceContainerId} · Skor Vektor ${hit.scorePercent}%",
                                style = MuseType.MonoMeta,
                                color = palette.statusGreen
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.well)
                                    .clickable { onTogglePinNode(n.id) }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (n.pinned) "Unpin" else "Pin", style = MuseType.Meta, color = palette.inkPrimary)
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onDeleteNode(n.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(MuseIcons.Trash, contentDescription = "Hapus", tint = palette.statusRed, modifier = Modifier.size(17.dp))
                            }
                        }
                    }

                    Text(text = n.content, style = MuseType.Body, color = palette.inkPrimary)

                    if (n.wikiLinks.isNotEmpty() || backlinks.isNotEmpty() || n.tags.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (n.tags.isNotEmpty()) {
                                Text(n.tags.joinToString("  ") { "#$it" }, style = MuseType.MonoMeta, color = palette.accent)
                            }
                            if (n.wikiLinks.isNotEmpty()) {
                                Text("Tautan Keluar: ${n.wikiLinks.joinToString(", ") { "[[$it]]" }}", style = MuseType.Meta, color = palette.inkSecondary)
                            }
                            if (backlinks.isNotEmpty()) {
                                Text("Backlinks Masuk: ${backlinks.joinToString(", ") { "[[${it.title}]]" }}", style = MuseType.Meta, color = palette.accent)
                            }
                        }
                    }
                }
            }
        } else if (subTab == 1) {
            ObsidianKnowledgeGraphTab(
                accounts = accounts,
                activeAccount = activeAccount,
                nodes = nodes,
                selectedGraphNodeId = selectedGraphNodeId,
                onSelectGraphNodeId = { selectedGraphNodeId = it },
                onInjectRagPacketToActiveBrowser = onInjectRagPacketToActiveBrowser
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .calmCardSurface(palette, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Global Memory (Inti Pengetahuan Seluruh Muse)", style = MuseType.Title, color = palette.inkPrimary)
                Text(
                    text = "Semua fakta permanen, identitas proyek, aturan teknis, dan preferensi yang tertulis di sini selalu disertakan pada urutan teratas setiap kali menyuntikkan konteks ke akun Muse mana pun.",
                    style = MuseType.Meta,
                    color = palette.inkSecondary
                )
                BasicTextField(
                    value = dnaDraft,
                    onValueChange = { dnaDraft = it },
                    textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.well)
                                .padding(14.dp)
                        ) {
                            if (dnaDraft.isEmpty()) {
                                Text(
                                    text = "Tulis Global Memory utama kamu di sini (stack, gaya kode, arsitektur proyek aktif, aturan tim agen)...",
                                    style = MuseType.Body,
                                    color = palette.inkMuted
                                )
                            }
                            inner()
                        }
                    }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent)
                        .clickable { onSaveGlobalDna(dnaDraft) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Simpan Global Memory", style = MuseType.Label, color = palette.onAccent)
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
