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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.gayuh.musehub.studio.core.BridgeChannel
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface

@Composable
fun AccountManagerScreen(
    accounts: List<MuseAccount>,
    bridges: List<BridgeChannel>,
    onOpenAccountInBrowser: (String) -> Unit,
    onOpenAccountInWorkspace: (String) -> Unit,
    onRequestAddAccount: () -> Unit,
    onUpdateAccount: (MuseAccount) -> Unit,
    onTogglePauseAccount: (String) -> Unit,
    onClearCooldown: (String) -> Unit,
    onClearContainerCookies: (MuseAccount) -> Unit,
    onDeleteAccount: (String) -> Unit
) {
    val palette = LocalMusePalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Manajer Kontainer Akun (${accounts.size})", style = MuseType.Title, color = palette.inkPrimary)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accent)
                    .clickable { onRequestAddAccount() }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("+ Akun Baru", style = MuseType.Label, color = palette.onAccent)
            }
        }

        accounts.forEach { acc ->
            val cd = MuseCortexEngine.formatCooldownRemaining(acc.cooldownUntilMs)
            val bridgeCount = bridges.count { acc.id in it.participantIds }
            Column(
                modifier = Modifier.fillMaxWidth().calmCardSurface(palette, RoundedCornerShape(18.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${acc.name} (${acc.containerId})", style = MuseType.Title, color = palette.inkPrimary)
                        Text("${acc.handle} · ${acc.role} · $bridgeCount bridge", style = MuseType.MonoMeta, color = palette.inkSecondary)
                    }
                    Icon(MuseIcons.Trash, contentDescription = "Hapus", tint = palette.statusRed, modifier = Modifier.size(18.dp).clickable { onDeleteAccount(acc.id) })
                }

                if (cd != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Cooldown $cd (${acc.cooldownReason})", style = MuseType.Meta, color = palette.statusAmber)
                        Text("Pulihkan", style = MuseType.Meta, color = palette.accent, modifier = Modifier.clickable { onClearCooldown(acc.id) })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(palette.accent).clickable { onOpenAccountInBrowser(acc.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Browser", style = MuseType.Meta, color = palette.onAccent)
                    }
                    Box(
                        modifier = Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).clickable { onOpenAccountInWorkspace(acc.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Workspace", style = MuseType.Meta, color = palette.inkPrimary)
                    }
                    Box(
                        modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(palette.well).clickable { onTogglePauseAccount(acc.id) }.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (acc.status == "paused") "Aktifkan" else "Jeda", style = MuseType.Meta, color = palette.inkPrimary)
                    }
                    Box(
                        modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(palette.statusRedSoft).clickable { onClearContainerCookies(acc) }.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Reset Cookie", style = MuseType.Meta, color = palette.statusRed)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}
