package id.lapis.vpn.feature.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisPageHeader
import id.lapis.vpn.designsystem.LapisPill
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisSectionLabel
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.ProfileType
import kotlinx.coroutines.launch

@Composable
fun ProfilScreen(
    deps: LapisDeps,
    onOpenSettings: () -> Unit,
) {
    val profiles by deps.profiles.profiles.collectAsStateWithLifecycle()
    val active by deps.profiles.activeProfile.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 110.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            LapisPageHeader(
                title = "Profil",
                actions = {
                    IconCircleButton(icon = LapisIcon.SLIDERS, onClick = onOpenSettings)
                },
            )
            Spacer(Modifier.height(16.dp))
            Column(Modifier.padding(horizontal = 24.dp)) {
                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 22.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(LapisColors.dark),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("R", style = lapisStyle(18, FontWeight.Bold, LapisColors.lime, lineHeight = 22))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Raka Pratama", style = lapisStyle(15, FontWeight.SemiBold, LapisColors.ink, lineHeight = 19))
                            Text("raka@lapis.id", style = lapisStyle(12, FontWeight.Normal, LapisColors.muted, lineHeight = 16))
                            Spacer(Modifier.height(6.dp))
                            LapisPill(text = "Paket Personal", bg = LapisColors.mint, fg = LapisColors.primaryDark, fontSize = 10)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                LapisSectionLabel("Profil")
                Spacer(Modifier.height(8.dp))

                if (profiles.isEmpty()) {
                    Text(
                        text = "Belum ada profil.",
                        style = lapisStyle(12, FontWeight.Normal, LapisColors.muted, lineHeight = 16),
                    )
                } else {
                    profiles.forEach { profile ->
                        ProfileCard(
                            profile = profile,
                            active = active?.id == profile.id,
                            onClick = {
                                scope.launch { deps.profiles.setActive(profile.id) }
                            },
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }

                Spacer(Modifier.height(4.dp))
                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp, onClick = onOpenSettings) {
                    SettingRow(
                        icon = LapisIcon.SLIDERS,
                        title = "Pengaturan",
                        subtitle = "Proxy, opsi tunnel, UDPGW, dan preferensi",
                        onClick = onOpenSettings,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileCard(
    profile: Profile,
    active: Boolean,
    onClick: () -> Unit,
) {
    val isXray = profile.type == ProfileType.XRAY
    val icon = if (isXray) LapisIcon.LAYERS else LapisIcon.TERMINAL
    val iconTint = if (isXray) LapisColors.violet else LapisColors.blue
    val iconBg = if (isXray) LapisColors.violetSoft else LapisColors.blueSoft
    LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                LapisIcon(icon = icon, tint = iconTint, size = 20.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = ProfileRules.summary(profile),
                    style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            if (active) {
                LapisPill(text = "Aktif", bg = LapisColors.mint, fg = LapisColors.primaryDark, fontSize = 10)
            } else {
                val latency = profile.latencyMs
                if (latency != null) {
                    Text(
                        text = "$latency ms",
                        style = lapisStyle(11, FontWeight.SemiBold, LapisColors.muted, lineHeight = 15),
                    )
                }
            }
        }
    }
}
