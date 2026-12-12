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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.PromptTemplate
import id.gayuh.musehub.studio.core.SharedCortexState
import id.gayuh.musehub.studio.core.WebTabRuntimeState
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface
import id.gayuh.musehub.studio.ui.theme.floatingOpticalGlass
import id.gayuh.musehub.studio.webview.MuseWebProfilePool

@Composable
fun BrowserDeckScreen(
    accounts: List<MuseAccount>,
    activeAccount: MuseAccount?,
    tabState: WebTabRuntimeState?,
    cortex: SharedCortexState,
    promptTemplates: List<PromptTemplate>,
    webPool: MuseWebProfilePool,
    isKeyboardVisible: Boolean,
    onOpenNavigationDrawer: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onRequestAddAccount: () -> Unit,
    onJumpToCloudSync: () -> Unit,
    onInjectContextHandshake: (MuseAccount, String) -> Unit,
    onInjectPromptTemplate: (MuseAccount, PromptTemplate) -> Unit,
    onPullChatToCortex: (MuseAccount) -> Unit,
    onTriggerFailover: (MuseAccount, Int, String) -> Unit,
    onClearProfileCookies: (MuseAccount) -> Unit
) {
    val palette = LocalMusePalette.current
    var headerCollapsed by remember { mutableStateOf(false) }
    var showToolsSheet by remember { mutableStateOf(false) }
    var omniboxText by remember(activeAccount?.id, tabState?.currentUrl) {
        mutableStateOf(tabState?.currentUrl ?: activeAccount?.portalUrl ?: "https://muse.ai/")
    }

    LaunchedEffect(isKeyboardVisible, activeAccount?.containerId) {
        if (isKeyboardVisible && activeAccount != null) {
            webPool.obtainWebView(
                context = webPool.let { return@LaunchedEffect },
                containerId = activeAccount.containerId,
                initialUrl = activeAccount.portalUrl
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.canvas)) {
        if (activeAccount == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmCardSurface(palette, RoundedCornerShape(24.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Belum Ada Kontainer Akun Muse", style = MuseType.Title, color = palette.inkPrimary)
                    Text(
                        text = "Tambahkan akun Muse pertama (CTR-01) atau tarik data dari Cloud Sync untuk mulai membuka muse.ai.",
                        style = MuseType.Body,
                        color = palette.inkSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.accent)
                                .clickable { onRequestAddAccount() }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+ Tambah Akun", style = MuseType.Label, color = palette.onAccent)
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.well)
                                .clickable { onJumpToCloudSync() }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Cloud Sync", style = MuseType.Label, color = palette.inkPrimary)
                        }
                    }
                }
            }
        } else {
            val isCompactTop = headerCollapsed || isKeyboardVisible

            Column(modifier = Modifier.fillMaxSize()) {
                if (isCompactTop) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .floatingOpticalGlass(palette, RoundedCornerShape(20.dp))
                                .clickable { headerCollapsed = false }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                MuseIcons.Menu,
                                contentDescription = "Menu",
                                tint = palette.inkPrimary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onOpenNavigationDrawer() }
                            )
                            Text(
                                text = "${activeAccount.name} · ${activeAccount.containerId} ▾",
                                style = MuseType.Meta,
                                color = palette.inkPrimary
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .floatingOpticalGlass(palette, RoundedCornerShape(20.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(palette.well)
                                    .clickable { onOpenNavigationDrawer() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(MuseIcons.Menu, contentDescription = "Menu", tint = palette.inkPrimary, modifier = Modifier.size(18.dp))
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                accounts.forEach { acc ->
                                    val selected = acc.id == activeAccount.id
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) palette.accentSoft else palette.well)
                                            .border(0.75.dp, if (selected) palette.accent else palette.hairline, RoundedCornerShape(12.dp))
                                            .clickable { onSelectAccount(acc.id) }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(acc.name, style = MuseType.Label, color = palette.inkPrimary)
                                        Text(acc.containerId, style = MuseType.MonoMeta, color = if (selected) palette.accent else palette.inkMuted)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.well)
                                        .clickable { onRequestAddAccount() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(MuseIcons.Plus, contentDescription = "Tambah Akun", tint = palette.inkPrimary, modifier = Modifier.size(17.dp))
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(palette.well)
                                    .clickable { headerCollapsed = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(MuseIcons.ChevronUp, contentDescription = "Lipat", tint = palette.inkPrimary, modifier = Modifier.size(18.dp))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(palette.well)
                                    .clickable { webPool.goBack(activeAccount.containerId) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(MuseIcons.Back, contentDescription = "Kembali", tint = palette.inkPrimary, modifier = Modifier.size(17.dp))
                            }

                            BasicTextField(
                                value = omniboxText,
                                onValueChange = { omniboxText = it },
                                singleLine = true,
                                textStyle = MuseType.Meta.copy(color = palette.inkPrimary),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.well)
                                            .padding(horizontal = 12.dp, vertical = 9.dp)
                                    ) {
                                        inner()
                                    }
                                }
                            )

                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(palette.well)
                                    .clickable { webPool.reload(activeAccount.containerId) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(MuseIcons.Refresh, contentDescription = "Muat Ulang", tint = palette.inkPrimary, modifier = Modifier.size(17.dp))
                            }

                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                                    .clickable { showToolsSheet = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(MuseIcons.Sparkles, contentDescription = "Alat Konteks", tint = palette.onAccent, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }

                if (tabState?.isLoading == true) {
                    LinearProgressIndicator(
                        progress = { (tabState.progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = palette.accent,
                        trackColor = palette.well
                    )
                }

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    key(activeAccount.containerId) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                webPool.obtainWebView(ctx, activeAccount.containerId, activeAccount.portalUrl).apply {
                                    (parent as? ViewGroup)?.removeView(this)
                                }
                            },
                            update = { wv ->
                                if (isKeyboardVisible) {
                                    wv.evaluateJavascript(
                                        "(function(){var a=document.activeElement;if(a&&a.scrollIntoView){a.scrollIntoView({block:'center',behavior:'smooth'});}})();",
                                        null
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }

        if (showToolsSheet && activeAccount != null) {
            BrowserToolsSheet(
                account = activeAccount,
                promptTemplates = promptTemplates,
                onDismiss = { showToolsSheet = false },
                onInjectHandshake = { obj -> showToolsSheet = false; onInjectContextHandshake(activeAccount, obj) },
                onInjectTemplate = { tpl -> showToolsSheet = false; onInjectPromptTemplate(activeAccount, tpl) },
                onPullToCortex = { showToolsSheet = false; onPullChatToCortex(activeAccount) },
                onTriggerFailover = { mins, note -> showToolsSheet = false; onTriggerFailover(activeAccount, mins, note) },
                onClearCookies = { showToolsSheet = false; onClearProfileCookies(activeAccount) }
            )
        }
    }
}
