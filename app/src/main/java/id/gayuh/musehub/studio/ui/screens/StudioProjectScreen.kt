package id.gayuh.musehub.studio.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import id.gayuh.musehub.studio.core.ArtifactKind
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.ProjectArtifact
import id.gayuh.musehub.studio.core.ProjectChatMessage
import id.gayuh.musehub.studio.core.ProjectWorkspace
import id.gayuh.musehub.studio.core.SeatHealthInfo
import id.gayuh.musehub.studio.core.WebTabRuntimeState
import id.gayuh.musehub.studio.data.MuseRepository
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface
import id.gayuh.musehub.studio.webview.MuseWebProfilePool
import java.io.File

private val QUICK_PROMPT_CHIPS = listOf(
    "Riset + Audit" to "Lakukan riset mendalam, verifikasi sumber, lalu buat audit terstruktur dalam bentuk tabel & ringkasan eksekutif untuk: ",
    "Review Kode" to "Audit arsitektur, potensi bug/race condition, dan usulkan perbaikan konkret untuk kode berikut:\n",
    "Ringkas Dokumen" to "Ringkas poin utama, keputusan penting, dan action items secara ringkas dengan format Markdown dari materi berikut:\n"
)

@Composable
fun StudioProjectScreen(
    projects: List<ProjectWorkspace>,
    activeProject: ProjectWorkspace?,
    accounts: List<MuseAccount>,
    tabStates: Map<String, WebTabRuntimeState>,
    unhealthySeats: List<SeatHealthInfo>,
    isProjectRunning: (String) -> Boolean,
    pendingAttachmentLabels: List<String>,
    repository: MuseRepository,
    readerFontScale: Float,
    onChangeReaderFontScale: (Float) -> Unit,
    onExportMarkdown: (String, String) -> Unit,
    onSelectProject: (String) -> Unit,
    onCreateProject: (String) -> Unit,
    onSendBrief: (String, String) -> Unit,
    onStopProject: (String) -> Unit,
    onOpenIntipLayar: (String) -> Unit,
    onRequestVoiceInput: () -> Unit,
    onRequestAttachFiles: () -> Unit,
    onClearAttachments: () -> Unit,
    onFeedbackArtifact: (String, ProjectArtifact, Boolean) -> Unit,
    onShowBanner: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    val context = LocalContext.current
    val proj = activeProject ?: projects.firstOrNull()

    var showNewProjectDialog by remember { mutableStateOf(false) }
    var newProjectTitle by remember { mutableStateOf("") }
    var briefInput by remember(proj?.id) {
        mutableStateOf(if (proj != null) repository.loadBriefDraft(proj.id) else "")
    }
    var showArtifactShelf by remember { mutableStateOf(false) }
    var readerMessage by remember { mutableStateOf<ProjectChatMessage?>(null) }

    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    var hasClipboardText by remember { mutableStateOf(false) }
    LaunchedEffect(proj?.id, briefInput) {
        hasClipboardText = runCatching {
            clipboardManager?.hasPrimaryClip() == true &&
                !clipboardManager.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().isNullOrBlank()
        }.getOrDefault(false)
    }

    val sentinelCount = tabStates.values.count { it.sentinelDetected }

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. Top Project Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            projects.forEach { p ->
                val selected = p.id == proj?.id
                val running = isProjectRunning(p.id)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) palette.accentSoft else palette.surface)
                        .border(0.75.dp, if (selected) palette.accent else palette.hairline, RoundedCornerShape(16.dp))
                        .clickable { onSelectProject(p.id) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (running) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(palette.statusGreen))
                    }
                    Text(
                        text = p.title,
                        style = MuseType.Label,
                        color = if (selected) palette.accent else palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.well)
                    .clickable { showNewProjectDialog = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(MuseIcons.Plus, contentDescription = "Project Baru", tint = palette.accent, modifier = Modifier.size(16.dp))
                Text("Project", style = MuseType.Label, color = palette.accent)
            }
        }

        if (showNewProjectDialog) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .calmCardSurface(palette, RoundedCornerShape(16.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasicTextField(
                    value = newProjectTitle,
                    onValueChange = { newProjectTitle = it },
                    textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    decorationBox = { inner ->
                        if (newProjectTitle.isEmpty()) Text("Nama project baru...", style = MuseType.Label, color = palette.inkMuted)
                        inner()
                    }
                )
                Text(
                    "Buat",
                    style = MuseType.Label,
                    color = palette.accent,
                    modifier = Modifier.clickable {
                        if (newProjectTitle.isNotBlank()) {
                            onCreateProject(newProjectTitle.trim())
                            newProjectTitle = ""
                            showNewProjectDialog = false
                        }
                    }.padding(horizontal = 8.dp, vertical = 4.dp)
                )
                Icon(MuseIcons.Close, contentDescription = "Tutup", tint = palette.inkMuted, modifier = Modifier.size(18.dp).clickable { showNewProjectDialog = false })
            }
        }

        if (proj == null) return

        // Banner Seat Bermasalah
        if (unhealthySeats.isNotEmpty()) {
            val firstBad = unhealthySeats.first()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.statusAmberSoft)
                    .border(0.75.dp, palette.statusAmber, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${firstBad.seatId}: ${firstBad.reason}",
                    style = MuseType.Meta,
                    color = palette.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Buka Seat Bermasalah",
                    style = MuseType.Meta,
                    fontWeight = FontWeight.Bold,
                    color = palette.statusAmber,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .clickable { onOpenIntipLayar(firstBad.seatId) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // 2. Header Strip Tim Project
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .calmCardSurface(palette, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (accounts.isEmpty()) "Belum ada akun Muse" else "Tim Project (${accounts.size} akun)",
                    style = MuseType.Label,
                    color = palette.inkPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Artefak (${proj.projectArtifacts.size})",
                        style = MuseType.Meta,
                        color = if (showArtifactShelf) palette.accent else palette.inkSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (showArtifactShelf) palette.accentSoft else palette.well)
                            .clickable { showArtifactShelf = !showArtifactShelf }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sentinelCount > 0) palette.statusAmberSoft else palette.accentSoft)
                            .clickable { onOpenIntipLayar(accounts.firstOrNull()?.containerId ?: "CTR-01") }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(MuseIcons.Globe, contentDescription = "Intip Layar", tint = if (sentinelCount > 0) palette.statusAmber else palette.accent, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (sentinelCount > 0) "Intip ($sentinelCount!)" else "Intip Layar",
                            style = MuseType.Meta,
                            color = if (sentinelCount > 0) palette.statusAmber else palette.accent
                        )
                    }
                }
            }

            if (accounts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    accounts.forEach { acc ->
                        val isOrch = acc.containerId == proj.orchestratorContainerId || (proj.orchestratorContainerId.isBlank() && acc.isOrchestrator)
                        val effRole = proj.projectRoleOverrides[acc.containerId]?.takeIf { it.isNotBlank() } ?: acc.role
                        val inCooldown = acc.status == "cooldown" && acc.cooldownUntilMs > System.currentTimeMillis()
                        val isUnhealthy = unhealthySeats.any { it.seatId == acc.containerId }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.well)
                                .clickable { onOpenIntipLayar(acc.containerId) }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(7.dp).clip(CircleShape)
                                    .background(
                                        when {
                                            isUnhealthy -> palette.statusRed
                                            inCooldown -> palette.statusAmber
                                            else -> palette.statusGreen
                                        }
                                    )
                            )
                            Text(
                                text = (if (isOrch) "👑 " else "") + "${acc.containerId} · ${acc.name}",
                                style = MuseType.Meta,
                                fontWeight = if (isOrch) FontWeight.Bold else FontWeight.Medium,
                                color = palette.inkPrimary
                            )
                            Text(
                                text = effRole.take(14),
                                style = MuseType.Meta,
                                color = palette.inkMuted
                            )
                        }
                    }
                }
            }
        }

        // 3. Rak Artefak OR Rich Chat Orchestrator
        if (showArtifactShelf) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (proj.projectArtifacts.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().calmCardSurface(palette).padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Belum ada Spaces, Artifacts, atau VM Tools di project ini.", style = MuseType.Label, color = palette.inkMuted)
                        }
                    }
                } else {
                    items(proj.projectArtifacts, key = { it.id }) { art ->
                        ArtifactShelfCard(
                            artifact = art,
                            onOpenSpace = { url -> MuseWebProfilePool.openInSystemExternalBrowser(context, url) },
                            onCopy = {
                                MuseWebProfilePool.copyToClipboard(context, art.title, art.spaceUrl.ifBlank { art.content })
                                onShowBanner("${art.title} disalin.")
                            },
                            onShare = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, art.title)
                                    putExtra(Intent.EXTRA_TEXT, art.spaceUrl.ifBlank { art.content })
                                }
                                context.startActivity(Intent.createChooser(intent, "Bagikan ${art.title}"))
                            },
                            onExportMd = {
                                runCatching {
                                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                    val safeName = art.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(32)
                                    val file = File(dir, "${safeName}_${art.versionLabel}.md")
                                    file.writeText("# ${art.title} (${art.versionLabel})\n\n${art.spaceUrl.ifBlank { art.content }}", Charsets.UTF_8)
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/markdown"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Export ${file.name}"))
                                }.onFailure { onShowBanner("Gagal ekspor .md: ${it.message}") }
                            },
                            onThumbUp = { onFeedbackArtifact(proj.id, art, true) },
                            onThumbDown = { onFeedbackArtifact(proj.id, art, false) }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (proj.chatMessages.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().calmCardSurface(palette).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("1 Pintu Chat Orchestrator", style = MuseType.Title, color = palette.inkPrimary)
                            Text(
                                "Kirim brief atau tugas di bawah. Orchestrator otomatis menilai Tier 1–3, membagi peran tim, menjalankan Spaces/Artifacts di VM, dan menyimpan hasil ke Rak Artefak.",
                                style = MuseType.Label,
                                color = palette.inkSecondary
                            )
                        }
                    }
                } else {
                    items(proj.chatMessages, key = { it.id }) { msg ->
                        RichChatMessageCard(
                            senderName = msg.senderName,
                            senderRole = msg.senderRole,
                            containerId = msg.senderContainerId,
                            timestamp = msg.timestamp,
                            displayContent = msg.displayContent,
                            rawContent = msg.rawContent,
                            fontScale = readerFontScale,
                            onOpenReaderMode = { readerMessage = msg },
                            onShowBanner = onShowBanner
                        )
                    }
                }
            }
        }

        // Live Parallel Execution Progress Pill
        if (proj.activeStepLabel.isNotBlank() || isProjectRunning(proj.id)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.statusGreenSoft)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = proj.activeStepLabel.ifBlank { "Swarm berjalan..." },
                    style = MuseType.Meta,
                    color = palette.statusGreen,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Stop",
                    style = MuseType.Meta,
                    color = palette.statusRed,
                    modifier = Modifier.clickable { onStopProject(proj.id) }.padding(start = 8.dp)
                )
            }
        }

        // Attachment pills if any
        if (pendingAttachmentLabels.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lampiran: ${pendingAttachmentLabels.joinToString(", ")}", style = MuseType.Meta, color = palette.accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("Hapus", style = MuseType.Meta, color = palette.statusRed, modifier = Modifier.clickable { onClearAttachments() })
            }
        }

        // Quick Template Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QUICK_PROMPT_CHIPS.forEach { (label, template) ->
                Text(
                    text = label,
                    style = MuseType.Meta,
                    color = palette.inkSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.well)
                        .clickable {
                            val next = if (briefInput.isBlank()) template else "$briefInput\n$template"
                            briefInput = next
                            repository.saveBriefDraft(proj.id, next)
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Chat Input Bar (Text + Tempel + Voice + File + Send) — tanpa bottom padding berlebih
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)
                .calmCardSurface(palette, RoundedCornerShape(22.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                MuseIcons.Plus,
                contentDescription = "Lampirkan File",
                tint = palette.inkSecondary,
                modifier = Modifier.size(20.dp).clickable { onRequestAttachFiles() }
            )
            BasicTextField(
                value = briefInput,
                onValueChange = {
                    briefInput = it
                    repository.saveBriefDraft(proj.id, it)
                },
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                maxLines = 4,
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (briefInput.isEmpty()) Text("Kirim brief ke Orchestrator...", style = MuseType.Label, color = palette.inkMuted)
                    inner()
                }
            )
            if (hasClipboardText) {
                Text(
                    text = "Tempel",
                    style = MuseType.Meta,
                    color = palette.inkPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.well)
                        .clickable {
                            val clip = runCatching {
                                clipboardManager?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            }.getOrDefault("")
                            if (clip.isNotBlank()) {
                                val next = if (briefInput.isBlank()) clip else "$briefInput\n$clip"
                                briefInput = next
                                repository.saveBriefDraft(proj.id, next)
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
            Text(
                text = "Mic",
                style = MuseType.Meta,
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accentSoft)
                    .clickable { onRequestVoiceInput() }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent)
                    .clickable {
                        if (briefInput.isNotBlank() || pendingAttachmentLabels.isNotEmpty()) {
                            onSendBrief(proj.id, briefInput)
                            briefInput = ""
                            repository.clearBriefDraft(proj.id)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("Kirim", style = MuseType.Label, color = palette.onAccent)
            }
        }
    }

    readerMessage?.let { msg ->
        ModeBacaBottomSheet(
            title = "${msg.senderName}${if (msg.senderContainerId.isNotBlank()) " · ${msg.senderContainerId}" else ""}",
            markdownContent = msg.displayContent,
            fontScale = readerFontScale,
            onChangeFontScale = onChangeReaderFontScale,
            onExportMarkdown = onExportMarkdown,
            onDismiss = { readerMessage = null },
            onShowBanner = onShowBanner
        )
    }
}

@Composable
private fun ArtifactShelfCard(
    artifact: ProjectArtifact,
    onOpenSpace: (String) -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onExportMd: () -> Unit,
    onThumbUp: () -> Unit,
    onThumbDown: () -> Unit
) {
    val palette = LocalMusePalette.current
    Column(
        modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text(artifact.kind.name, style = MuseType.Meta, color = palette.accent, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(palette.accentSoft).padding(horizontal = 6.dp, vertical = 2.dp))
                Text("${artifact.title} · ${artifact.versionLabel}", style = MuseType.Label, color = palette.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("${artifact.sourceContainerId}", style = MuseType.Meta, color = palette.inkMuted)
        }
        val preview = artifact.spaceUrl.ifBlank { artifact.content.take(240) }
        if (preview.isNotBlank()) {
            Text(preview, style = MuseType.Meta, color = palette.inkSecondary, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (artifact.kind == ArtifactKind.SPACE && artifact.spaceUrl.isNotBlank()) {
                Text("Buka Space", style = MuseType.Meta, color = palette.accent, modifier = Modifier.clickable { onOpenSpace(artifact.spaceUrl) })
            }
            Text("Copy", style = MuseType.Meta, color = palette.inkPrimary, modifier = Modifier.clickable { onCopy() })
            Text("Share", style = MuseType.Meta, color = palette.inkPrimary, modifier = Modifier.clickable { onShare() })
            Text("Export .md", style = MuseType.Meta, color = palette.inkPrimary, modifier = Modifier.clickable { onExportMd() })
            Spacer(modifier = Modifier.weight(1f))
            Text(
                "👍",
                style = MuseType.Label,
                color = if (artifact.feedbackScore > 0) palette.statusGreen else palette.inkMuted,
                modifier = Modifier.clickable { onThumbUp() }.padding(horizontal = 4.dp)
            )
            Text(
                "👎",
                style = MuseType.Label,
                color = if (artifact.feedbackScore < 0) palette.statusRed else palette.inkMuted,
                modifier = Modifier.clickable { onThumbDown() }.padding(horizontal = 4.dp)
            )
        }
    }
}
