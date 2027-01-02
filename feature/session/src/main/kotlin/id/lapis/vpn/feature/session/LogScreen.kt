package id.lapis.vpn.feature.session

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisPageHeader
import id.lapis.vpn.designsystem.LapisPill
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisTerminalPanel
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.SshProfile
import kotlinx.coroutines.flow.collectLatest

@Composable
fun LogScreen(
    deps: LapisDeps,
    onOpenUdpgw: () -> Unit,
) {
    val state by deps.connection.state.collectAsStateWithLifecycle()
    val stats by deps.connection.stats.collectAsStateWithLifecycle()
    val logs by deps.logs.entries.collectAsStateWithLifecycle()
    val active by deps.profiles.activeProfile.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val connected = state is ConnectionState.Connected
    val statusLabel = stateStatusLabel(state)
    val profileName = when (val s = state) {
        is ConnectionState.Connected -> s.profileName
        is ConnectionState.Connecting -> s.profileName
        is ConnectionState.Disconnecting -> s.profileName
        is ConnectionState.Failed -> s.profileName
        ConnectionState.Disconnected -> active?.name ?: "Belum ada profil"
    }
    val mode = when (val s = state) {
        is ConnectionState.Connected -> s.modeLabel
        else -> active?.let { profile ->
            if (profile is SshProfile) ProfileRules.modeLabel(profile) else ProfileRules.summary(profile)
        } ?: "—"
    }
    val dotColor = when (state) {
        is ConnectionState.Connected -> LapisColors.primary
        is ConnectionState.Connecting -> LapisColors.amber
        is ConnectionState.Failed -> LapisColors.danger
        is ConnectionState.Disconnecting -> LapisColors.amber
        ConnectionState.Disconnected -> LapisColors.muted
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(logs.size) {
        snapshotFlow { scrollState.maxValue }.collectLatest { max ->
            if (logs.isNotEmpty()) scrollState.scrollTo(max)
        }
    }

    LapisScreen {
        Column(modifier = Modifier.fillMaxSize().padding(bottom = 110.dp)) {
            Spacer(Modifier.height(8.dp))
            LapisPageHeader(
                title = "Log Koneksi",
                actions = {
                    HeaderAction(
                        text = "Salin",
                        enabled = logs.isNotEmpty(),
                        onClick = {
                            if (logs.isNotEmpty()) {
                                copyToClipboard(context, "Vexo Tunnel log", formatLogsForCopy(logs))
                            }
                        },
                    )
                },
            )
            Spacer(Modifier.height(14.dp))
            Column(Modifier.padding(horizontal = 24.dp).weight(1f)) {
                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(statusLabel, style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18))
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "$profileName · $mode",
                                style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15),
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = formatDuration(stats.durationSec),
                            style = lapisStyle(15, FontWeight.Bold, LapisColors.ink, mono = true, lineHeight = 20),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                LapisTerminalPanel(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    title = "lapis.log",
                    live = connected,
                ) {
                    if (logs.isEmpty()) {
                        Text(
                            text = "Belum ada log sesi.",
                            style = lapisStyle(11, FontWeight.Normal, Color(0xFF9FB8AD), mono = true, lineHeight = 16),
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(scrollState),
                        ) {
                            logs.forEach { entry ->
                                LogTerminalRow(entry = entry, onOpenUdpgw = onOpenUdpgw)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogTerminalRow(entry: LogEntry, onOpenUdpgw: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = formatLogTimestamp(entry.timestampMs),
            style = lapisStyle(10, FontWeight.Normal, Color(0xFF9FB8AD), mono = true, lineHeight = 15),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = entry.level.name,
            modifier = Modifier.width(36.dp),
            style = lapisStyle(10, FontWeight.Bold, logLevelColor(entry.level), mono = true, lineHeight = 15),
        )
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.message,
                style = lapisStyle(10, FontWeight.Normal, Color(0xFFDCEAE3), mono = true, lineHeight = 15),
            )
            if (isUdpgwWarning(entry)) {
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onOpenUdpgw),
                ) {
                    LapisPill(
                        text = "Atur",
                        bg = LapisColors.amberSoft,
                        fg = LapisColors.amber,
                        fontSize = 10,
                    )
                }
            }
        }
    }
}
