package id.gayuh.musehub.studio.ui.screens

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.WebTabRuntimeState
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.floatingOpticalGlass
import id.gayuh.musehub.studio.webview.MuseWebProfilePool

@Composable
fun IntipLayarModal(
    accounts: List<MuseAccount>,
    selectedContainerId: String,
    tabStates: Map<String, WebTabRuntimeState>,
    webPool: MuseWebProfilePool,
    onSelectContainer: (String) -> Unit,
    onClose: () -> Unit,
    onShowBanner: (String) -> Unit
) {
    val palette = LocalMusePalette.current
    val context = LocalContext.current
    val activeAcc = accounts.find { it.containerId == selectedContainerId } ?: accounts.firstOrNull()
    val cid = activeAcc?.containerId ?: "CTR-01"
    val tabState = tabStates[cid] ?: webPool.getTabState(cid, activeAcc?.portalUrl ?: "https://muse.ai/")
    var capsuleExpanded by remember { mutableStateOf(true) }
    var omniboxText by remember(cid, tabState.currentUrl) { mutableStateOf(tabState.currentUrl) }

    Box(modifier = Modifier.fillMaxSize().background(palette.canvas)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Collapsible Top Capsule v1.2.0 + Close button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .floatingOpticalGlass(palette, RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        accounts.forEach { acc ->
                            val active = acc.containerId == cid
                            val hasSentinel = tabStates[acc.containerId]?.sentinelDetected == true
                            Text(
                                text = "${acc.containerId}${if (hasSentinel) " !" else ""}",
                                style = MuseType.Meta,
                                color = if (hasSentinel) palette.statusAmber else if (active) palette.onAccent else palette.inkPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) palette.accent else palette.well)
                                    .clickable { onSelectContainer(acc.containerId) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            MuseIcons.ChevronUp,
                            contentDescription = "Lipat Kapsul",
                            tint = palette.inkSecondary,
                            modifier = Modifier.size(18.dp).clickable { capsuleExpanded = !capsuleExpanded }
                        )
                        Icon(
                            MuseIcons.Close,
                            contentDescription = "Tutup Intip Layar",
                            tint = palette.inkPrimary,
                            modifier = Modifier.size(20.dp).clickable { onClose() }
                        )
                    }
                }

                if (capsuleExpanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(MuseIcons.Back, contentDescription = "Back", tint = palette.inkPrimary, modifier = Modifier.size(18.dp).clickable { webPool.goBack(cid) })
                        Icon(MuseIcons.Refresh, contentDescription = "Reload", tint = palette.inkPrimary, modifier = Modifier.size(18.dp).clickable { webPool.reload(cid) })
                        BasicTextField(
                            value = omniboxText,
                            onValueChange = { omniboxText = it },
                            singleLine = true,
                            textStyle = MuseType.Meta.copy(color = palette.inkPrimary),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.well)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                        Text(
                            "Go",
                            style = MuseType.Meta,
                            color = palette.accent,
                            modifier = Modifier.clickable { webPool.navigate(cid, omniboxText) }
                        )
                    }
                }
            }

            // Banner 1-Tap Setujui for Muse Sentinel / CAPTCHA
            if (tabState.sentinelDetected) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.statusAmberSoft)
                        .border(0.75.dp, palette.statusAmber, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tabState.sentinelLabel.ifBlank { "Persetujuan Muse Sentinel terdeteksi" },
                        style = MuseType.Meta,
                        color = palette.inkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "1-Tap Setujui",
                        style = MuseType.Label,
                        color = palette.statusAmber,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .clickable {
                                webPool.triggerSentinelQuickApprove(cid) { ok ->
                                    onShowBanner(if (ok) "Persetujuan Sentinel diklik." else "Ketuk tombol persetujuan langsung di layar.")
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Live WebView Host
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { container ->
                        val wv = webPool.obtainWebView(context, cid, activeAcc?.portalUrl ?: "https://muse.ai/")
                        if (wv.parent !== container) {
                            container.removeAllViews()
                            (wv.parent as? ViewGroup)?.removeView(wv)
                            wv.layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            container.addView(wv)
                            wv.requestLayout()
                        }
                    }
                )
            }
        }
    }
}
