package id.lapis.vpn.feature.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisFlag
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisPill
import id.lapis.vpn.designsystem.LapisPowerButton
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisSectionLabel
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.Routes
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(navController: NavHostController, deps: LapisDeps) {
    val state by deps.connection.state.collectAsStateWithLifecycle()
    val active by deps.profiles.activeProfile.collectAsStateWithLifecycle()
    val status = remember(state) { XrayFormLogic.homeStatus(state) }
    val scope = rememberCoroutineScope()
    var pendingConnect by remember { mutableStateOf(false) }

    LaunchedEffect(state, pendingConnect) {
        if (pendingConnect) {
            when (state) {
                is ConnectionState.Connected -> {
                    pendingConnect = false
                    navController.navigate(Routes.TERHUBUNG)
                }
                is ConnectionState.Failed, ConnectionState.Disconnected -> pendingConnect = false
                else -> Unit
            }
        }
    }

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 110.dp),
        ) {
            // Header: logo + avatar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LapisColors.dark),
                    contentAlignment = Alignment.Center,
                ) {
                    LapisIcon(LapisIcon.LAYERS, tint = LapisColors.lime, size = 20.dp, strokeWidth = 2.1f)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Vexo Tunnel",
                    modifier = Modifier.weight(1f),
                    style = lapisStyle(22, FontWeight.Bold, LapisColors.ink, lineHeight = 26, letterSpacing = -0.4f),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(LapisColors.mint)
                        .border(1.dp, LapisColors.line, CircleShape)
                        .clickable { navController.navigate(Routes.PROFIL) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("R", style = lapisStyle(15, FontWeight.Bold, LapisColors.primaryDark, lineHeight = 18))
                }
            }

            // Kartu hero
            LapisCard(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .padding(top = 16.dp)
                    .fillMaxWidth(),
                radius = 28.dp,
                elevation = 14.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LapisPill(
                        text = status.label,
                        bg = if (status.connected) LapisColors.mint else LapisColors.soft,
                        fg = if (status.connected) LapisColors.primaryDark else LapisColors.muted,
                        fontSize = 11,
                    )
                    Spacer(Modifier.height(22.dp))
                    LapisPowerButton(
                        connected = status.connected,
                        connecting = status.connecting,
                        onClick = {
                            pendingConnect = true
                            scope.launch { deps.connection.toggle() }
                        },
                    )
                    Spacer(Modifier.height(22.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LapisColors.soft)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Terakhir: ${active?.name ?: "Belum ada profil"}",
                            modifier = Modifier.weight(1f),
                            style = lapisStyle(12, FontWeight.Medium, LapisColors.ink2, lineHeight = 16),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val latency = active?.latencyMs
                        if (latency != null) {
                            Text(
                                text = "$latency ms",
                                style = lapisStyle(11, FontWeight.SemiBold, LapisColors.primaryDark, mono = true, lineHeight = 15),
                            )
                        }
                    }
                }
            }

            // Akses cepat
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                QuickAccessCard(
                    modifier = Modifier.weight(1f),
                    icon = LapisIcon.LAYERS,
                    iconTint = LapisColors.violet,
                    iconBg = LapisColors.violetSoft,
                    title = "Impor Xray",
                    subtitle = "Link / JSON",
                    onClick = { navController.navigate(Routes.IMPOR_XRAY) },
                )
                QuickAccessCard(
                    modifier = Modifier.weight(1f),
                    icon = LapisIcon.GLOBE,
                    iconTint = LapisColors.blue,
                    iconBg = LapisColors.blueSoft,
                    title = "Impor SSH",
                    subtitle = "Akun & mode",
                    onClick = { navController.navigate(Routes.IMPOR_SSH) },
                )
            }

            // Terakhir dipakai
            LapisSectionLabel(
                text = "Terakhir dipakai",
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 10.dp),
            )
            val activeProfile = active
            if (activeProfile != null) {
                LapisCard(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .fillMaxWidth(),
                    radius = 20.dp,
                    elevation = 6.dp,
                    onClick = { navController.goToRoot(Routes.SERVER) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LapisFlag(country = XrayFormLogic.flagCodeFor(activeProfile))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeProfile.name,
                                style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = ProfileRules.summary(activeProfile),
                                style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val latency = activeProfile.latencyMs
                        if (latency != null) {
                            Text(
                                text = "$latency ms",
                                style = lapisStyle(12, FontWeight.SemiBold, LapisColors.primaryDark, mono = true, lineHeight = 16),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        LapisIcon(LapisIcon.CHEVRON_RIGHT, tint = LapisColors.muted, size = 16.dp, strokeWidth = 2f)
                    }
                }
            } else {
                LapisCard(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .fillMaxWidth(),
                    radius = 20.dp,
                    elevation = 4.dp,
                ) {
                    Text(
                        text = "Belum ada profil",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        style = lapisStyle(12, FontWeight.Medium, LapisColors.muted, lineHeight = 16),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAccessCard(
    icon: LapisIcon,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LapisCard(
        modifier = modifier,
        radius = 22.dp,
        elevation = 6.dp,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                LapisIcon(icon = icon, tint = iconTint, size = 20.dp, strokeWidth = 2.1f)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
