package id.gayuh.musehub.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.gayuh.musehub.studio.core.MainDestination
import id.gayuh.musehub.studio.ui.icons.MuseIcons
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.ui.theme.calmCardSurface
import id.gayuh.musehub.studio.ui.theme.floatingOpticalGlass

@Composable
fun TopStudioFloatingHeader(
    destination: MainDestination,
    isDark: Boolean,
    onOpenDrawer: () -> Unit,
    onToggleLightDark: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onRequestAddAccount: () -> Unit
) {
    val palette = LocalMusePalette.current
    val title = when (destination) {
        MainDestination.STUDIO -> "MuseHub Studio"
        MainDestination.ALUR -> "Alur Delegasi"
        MainDestination.OTAK_SKILL -> "Otak & Skill"
        MainDestination.TIM_CLOUD -> "Tim & Cloud"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .floatingOpticalGlass(palette, RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.well)
                    .clickable { onOpenDrawer() },
                contentAlignment = Alignment.Center
            ) {
                Icon(MuseIcons.Menu, contentDescription = "Menu", tint = palette.inkPrimary, modifier = Modifier.size(18.dp))
            }
            Text(title, style = MuseType.Title, color = palette.inkPrimary)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.well)
                    .clickable { onToggleLightDark() }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (isDark) "Dark" else "Light", style = MuseType.Meta, color = palette.inkPrimary)
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.well)
                    .clickable { onOpenSecuritySettings() },
                contentAlignment = Alignment.Center
            ) {
                Icon(MuseIcons.Lock, contentDescription = "PIN", tint = palette.inkPrimary, modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable { onRequestAddAccount() },
                contentAlignment = Alignment.Center
            ) {
                Icon(MuseIcons.Plus, contentDescription = "Tambah", tint = palette.onAccent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun FloatingBottomNavBar(
    destination: MainDestination,
    onSelectDestination: (MainDestination) -> Unit
) {
    val palette = LocalMusePalette.current
    val items: List<Triple<MainDestination, String, ImageVector>> = listOf(
        Triple(MainDestination.STUDIO, "Studio", MuseIcons.Sparkles),
        Triple(MainDestination.ALUR, "Alur", MuseIcons.BridgeArrows),
        Triple(MainDestination.OTAK_SKILL, "Otak & Skill", MuseIcons.BrainGraph),
        Triple(MainDestination.TIM_CLOUD, "Tim & Cloud", MuseIcons.Users)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.75.dp)
                .background(palette.hairline)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            items.forEach { (dest, lbl, icon) ->
                val active = destination == dest
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) palette.accentSoft else palette.surface)
                        .border(
                            width = if (active) 0.75.dp else 0.dp,
                            color = if (active) palette.accent.copy(alpha = 0.35f) else palette.surface,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectDestination(dest) }
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        icon,
                        contentDescription = lbl,
                        tint = if (active) palette.accent else palette.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        lbl,
                        style = MuseType.Meta,
                        color = if (active) palette.accent else palette.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun PinUnlockGateScreen(onVerifyPin: (String) -> Boolean) {
    val palette = LocalMusePalette.current
    var pinDraft by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier.fillMaxSize().background(palette.canvas).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .calmCardSurface(palette, RoundedCornerShape(24.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(MuseIcons.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.size(32.dp))
            Text("MuseHub Studio Terkunci", style = MuseType.Title, color = palette.inkPrimary)
            BasicTextField(
                value = pinDraft,
                onValueChange = { pinDraft = it; errorMsg = null },
                singleLine = true,
                textStyle = MuseType.Title.copy(color = palette.inkPrimary),
                cursorBrush = SolidColor(palette.accent),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.well)
                            .padding(14.dp)
                    ) {
                        if (pinDraft.isEmpty()) Text("Masukkan PIN Lokal...", style = MuseType.Body, color = palette.inkMuted)
                        inner()
                    }
                }
            )
            if (errorMsg != null) {
                Text(errorMsg.orEmpty(), style = MuseType.Meta, color = palette.statusRed)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent)
                    .clickable {
                        if (!onVerifyPin(pinDraft)) errorMsg = "PIN tidak cocok."
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Buka Studio", style = MuseType.Label, color = palette.onAccent)
            }
        }
    }
}
