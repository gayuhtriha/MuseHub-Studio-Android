package id.gayuh.musehub.studio.ui.screens

import android.view.ViewGroup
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import id.gayuh.musehub.studio.core.LiveCommsTurn
import id.gayuh.musehub.studio.core.LiveRelayEngineMode
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface
import id.gayuh.musehub.studio.webview.MuseWebProfilePool

@Composable
fun LiveCommsArenaScreen(
    accounts: List<MuseAccount>,
    turns: List<LiveCommsTurn>,
    isRunningRelay: Boolean,
    activeSpeakerContainerId: String?,
    relayLiveStatusText: String?,
    webPool: MuseWebProfilePool,
    onStartRelayDiscussion: (
        topicPrompt: String,
        participantIds: List<String>,
        rounds: Int,
        mode: LiveRelayEngineMode
    ) -> Unit,
    onStopRelay: () -> Unit,
    onRequestAddAccount: () -> Unit,
    onOpenAccountBrowser: (String) -> Unit,
    onCopyTurn: (LiveCommsTurn) -> Unit,
    onSaveTurnToCortex: (LiveCommsTurn) -> Unit,
    onClearTimeline: () -> Unit
) {
    val palette = LocalMusePalette.current
    var topicDraft by remember { mutableStateOf("") }
    var rounds by remember { mutableStateOf(2) }
    var engineMode by remember { mutableStateOf(LiveRelayEngineMode.WEBVIEW_MUSE_LIVE) }
    var showLiveWebPeek by remember { mutableStateOf(true) }
    var selectedIds by remember(accounts.size) {
        mutableStateOf(accounts.map { it.id }.toSet())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .calmCardSurface(palette, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Jaringan Komunikasi Antar-Akun", style = MuseType.Title, color = palette.inkPrimary)
                    Text(
                        text = if (accounts.size < 2) {
                            "Tambahkan minimal 2 akun Muse agar mereka saling berdiskusi bolak-balik."
                        } else {
                            "Ketuk akun untuk mengikutsertakan atau mengecualikan dari putaran diskusi."
                        },
                        style = MuseType.Meta,
                        color = palette.inkSecondary
                    )
                }
                if (accounts.size < 2) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent)
                            .clickable { onRequestAddAccount() }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+ Akun Ke-2", style = MuseType.Label, color = palette.onAccent)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                accounts.forEachIndexed { idx, acc ->
                    val included = acc.id in selectedIds
                    val isSpeakingNow = isRunningRelay && activeSpeakerContainerId == acc.containerId

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    when {
                                        isSpeakingNow -> palette.statusGreenSoft
                                        included -> palette.accentSoft
                                        else -> palette.well
                                    }
                                )
                                .border(
                                    width = if (isSpeakingNow) 1.5.dp else 0.75.dp,
                                    color = when {
                                        isSpeakingNow -> palette.statusGreen
                                        included -> palette.accent
                                        else -> palette.hairline
                                    },
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable(enabled = !isRunningRelay) {
                                    selectedIds = if (included && selectedIds.size > 1) {
                                        selectedIds - acc.id
                                    } else {
                                        selectedIds + acc.id
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (isSpeakingNow) palette.statusGreen else palette.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(MuseCortexEngine.initialLetters(acc.name), style = MuseType.Label, color = palette.onAccent)
                            }
                            Text(text = acc.name, style = MuseType.Label, color = palette.inkPrimary)
                            Text(
                                text = if (isSpeakingNow) "${acc.containerId} · Sedang Aktif" else "${acc.containerId} · ${acc.role}",
                                style = MuseType.MonoMeta,
                                color = if (isSpeakingNow) palette.statusGreen else palette.inkSecondary
                            )
                        }

                        if (idx < accounts.lastIndex) {
                            Icon(
                                imageVector = MuseIcons.BridgeArrows,
                                contentDescription = "Terhubung bolak-balik",
                                tint = if (isRunningRelay) palette.statusGreen else palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (isRunningRelay || !relayLiveStatusText.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.well)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = relayLiveStatusText ?: "Menjalankan estafet diskusi antar-akun...",
                        style = MuseType.Meta,
                        color = palette.statusGreen,
                        modifier = Modifier.weight(1f)
                    )
                    if (isRunningRelay) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surface)
                                    .clickable { showLiveWebPeek = !showLiveWebPeek }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (showLiveWebPeek) "Sembunyikan Layar" else "Intip WebView",
                                    style = MuseType.Meta,
                                    color = palette.inkPrimary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.statusRedSoft)
                                    .clickable { onStopRelay() }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Hentikan", style = MuseType.Meta, color = palette.statusRed)
                            }
                        }
                    }
                }
            }

            val activeSpeakerAcc = accounts.find { it.containerId == activeSpeakerContainerId }
            if (isRunningRelay && showLiveWebPeek && engineMode == LiveRelayEngineMode.WEBVIEW_MUSE_LIVE && activeSpeakerAcc != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(0.75.dp, palette.accent, RoundedCornerShape(14.dp)),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.accentSoft)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Layar Live ${activeSpeakerAcc.name} (${activeSpeakerAcc.containerId})",
                            style = MuseType.MonoMeta,
                            color = palette.inkPrimary
                        )
                        Text(
                            text = "Buka Penuh",
                            style = MuseType.Meta,
                            color = palette.accent,
                            modifier = Modifier.clickable { onOpenAccountBrowser(activeSpeakerAcc.id) }
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(230.dp)) {
                        key(activeSpeakerAcc.containerId) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    webPool.obtainWebView(
                                        ctx,
                                        activeSpeakerAcc.containerId,
                                        activeSpeakerAcc.portalUrl
                                    ).apply {
                                        (parent as? ViewGroup)?.removeView(this)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .calmCardSurface(palette, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Mulai Putaran Diskusi Antar-Akun", style = MuseType.Title, color = palette.inkPrimary)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.well)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    LiveRelayEngineMode.WEBVIEW_MUSE_LIVE to "Live WebView muse.ai",
                    LiveRelayEngineMode.STUDIO_FAST_RELAY to "Estafet Cepat Studio"
                ).forEach { (mode, label) ->
                    val sel = engineMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) palette.surface else palette.well)
                            .clickable(enabled = !isRunningRelay) { engineMode = mode },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, style = MuseType.Meta, color = if (sel) palette.inkPrimary else palette.inkSecondary)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Jumlah Putaran:", style = MuseType.Label, color = palette.inkSecondary)
                listOf(1, 2, 3).forEach { r ->
                    val sel = rounds == r
                    Box(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) palette.accent else palette.well)
                            .clickable(enabled = !isRunningRelay) { rounds = r }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$r Putaran", style = MuseType.Meta, color = if (sel) palette.onAccent else palette.inkPrimary)
                    }
                }
            }

            BasicTextField(
                value = topicDraft,
                onValueChange = { topicDraft = it },
                textStyle = MuseType.Body.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 84.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.well)
                            .padding(14.dp)
                    ) {
                        if (topicDraft.isEmpty()) {
                            Text(
                                text = "Tulis topik atau tugas untuk didiskusikan antar-akun (contoh: Akun 1 rancang arsitektur database, Akun 2 audit celah keamanan & performa)...",
                                style = MuseType.Body,
                                color = palette.inkMuted
                            )
                        }
                        inner()
                    }
                }
            )

            val orderedParticipants = accounts.filter { it.id in selectedIds }.map { it.id }
            val canLaunch = !isRunningRelay && topicDraft.isNotBlank() && orderedParticipants.isNotEmpty()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (canLaunch) palette.accent else palette.well)
                    .clickable(enabled = canLaunch) {
                        val prompt = topicDraft.trim()
                        topicDraft = ""
                        onStartRelayDiscussion(prompt, orderedParticipants, rounds, engineMode)
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = MuseIcons.Play,
                        contentDescription = null,
                        tint = if (canLaunch) palette.onAccent else palette.inkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (orderedParticipants.size >= 2) {
                            "Mulai Diskusi Antar ${orderedParticipants.size} Akun"
                        } else {
                            "Jalankan Sesi (${orderedParticipants.size} Akun)"
                        },
                        style = MuseType.Label,
                        color = if (canLaunch) palette.onAccent else palette.inkMuted
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Linimasa Percakapan Antar-Akun (${turns.size})", style = MuseType.Title, color = palette.inkPrimary)
            if (turns.isNotEmpty() && !isRunningRelay) {
                Text(
                    text = "Bersihkan",
                    style = MuseType.Label,
                    color = palette.statusRed,
                    modifier = Modifier.clickable { onClearTimeline() }
                )
            }
        }

        if (turns.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .calmCardSurface(palette, RoundedCornerShape(16.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Belum ada percakapan antar-akun", style = MuseType.Label, color = palette.inkPrimary)
                Text(
                    text = "Setiap giliran pembicaraan di Arena ini, estafet di Muse Chat Bridge, maupun pesan yang dioper dari Ruang Kerja Sesi akan tampil berurutan di sini lengkap dengan pengirim dan akun tujuannya.",
                    style = MuseType.Meta,
                    color = palette.inkSecondary
                )
            }
        } else {
            turns.forEach { turn ->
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(MuseCortexEngine.initialLetters(turn.fromName), style = MuseType.Meta, color = palette.accent)
                            }
                            Column {
                                Text(
                                    text = "${turn.fromName} (${turn.fromContainerId}) → ${turn.toName} (${turn.toContainerId})",
                                    style = MuseType.Label,
                                    color = palette.inkPrimary
                                )
                                Text(
                                    text = "Putaran ${turn.roundNumber} · ${turn.engineLabel} · ${turn.timestamp}",
                                    style = MuseType.MonoMeta,
                                    color = palette.inkSecondary
                                )
                            }
                        }
                    }

                    Text(text = turn.content, style = MuseType.Body, color = palette.inkPrimary)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.well)
                                .clickable { onCopyTurn(turn) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Salin", style = MuseType.Meta, color = palette.inkPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.well)
                                .clickable { onSaveTurnToCortex(turn) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Simpan ke Cortex", style = MuseType.Meta, color = palette.accent)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
