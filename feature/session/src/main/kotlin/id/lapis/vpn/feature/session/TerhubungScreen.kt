package id.lapis.vpn.feature.session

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisPill
import id.lapis.vpn.designsystem.LapisPowerButton
import id.lapis.vpn.designsystem.LapisPrimaryButton
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisSecondaryButton
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.SshProfile
import kotlinx.coroutines.launch

private val HeroMuted = Color(0xFF9FB8AD)

@Composable
fun TerhubungScreen(
    deps: LapisDeps,
    onOpenLog: () -> Unit,
    onPickProfile: () -> Unit,
    onDisconnected: () -> Unit,
) {
    val state by deps.connection.state.collectAsStateWithLifecycle()
    val stats by deps.connection.stats.collectAsStateWithLifecycle()
    val logs by deps.logs.entries.collectAsStateWithLifecycle()
    val active by deps.profiles.activeProfile.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val activeSummary = active?.let { ProfileRules.summary(it) }.orEmpty()
    val activeModeLabel = active?.let { profile ->
        if (profile is SshProfile) ProfileRules.modeLabel(profile) else ProfileRules.summary(profile)
    }.orEmpty()

    fun connect() {
        scope.launch { deps.connection.connect() }
    }

    fun disconnect() {
        scope.launch {
            deps.connection.disconnect()
            onDisconnected()
        }
    }

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(LapisColors.dark),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(LapisColors.lime))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Vexo Tunnel",
                    style = lapisStyle(20, FontWeight.Bold, LapisColors.ink, lineHeight = 24, letterSpacing = -0.3f),
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(LapisColors.mint),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("R", style = lapisStyle(15, FontWeight.SemiBold, LapisColors.primaryDark, lineHeight = 18))
                }
            }

            Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 28.dp)) {
                when (val s = state) {
                    is ConnectionState.Connected -> {
                        val summary = active?.takeIf { it.id == s.profileId }?.let { ProfileRules.summary(it) }.orEmpty()
                        LapisCard(
                            modifier = Modifier.fillMaxWidth(),
                            fill = LapisColors.dark,
                            border = null,
                            radius = 26.dp,
                            elevation = 12.dp,
                        ) {
                            Column(Modifier.fillMaxWidth().padding(22.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LapisPill(text = "Terlindungi", bg = LapisColors.lime, fg = LapisColors.dark)
                                    Spacer(Modifier.weight(1f))
                                    LapisIcon(icon = LapisIcon.SHIELD, tint = LapisColors.lime, size = 22.dp)
                                }
                                Spacer(Modifier.height(16.dp))
                                Text("Terhubung", style = lapisStyle(24, FontWeight.Bold, Color.White, lineHeight = 28))
                                Spacer(Modifier.height(4.dp))
                                Text(s.profileName, style = lapisStyle(16, FontWeight.SemiBold, Color.White, lineHeight = 20))
                                Text(s.modeLabel, style = lapisStyle(12, FontWeight.Normal, HeroMuted, lineHeight = 16))
                                if (summary.isNotEmpty()) {
                                    Text(summary, style = lapisStyle(11, FontWeight.Normal, HeroMuted, lineHeight = 15))
                                }
                                Spacer(Modifier.height(18.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1E3B31)))
                                Spacer(Modifier.height(16.dp))
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Durasi", style = lapisStyle(10, FontWeight.SemiBold, HeroMuted, lineHeight = 13, letterSpacing = 0.8f))
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = formatDuration(stats.durationSec),
                                            style = lapisStyle(24, FontWeight.Bold, LapisColors.lime, mono = true, lineHeight = 28),
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("UNDUH", style = lapisStyle(10, FontWeight.SemiBold, HeroMuted, lineHeight = 13, letterSpacing = 0.8f))
                                        Text(formatMbps(stats.downBps), style = lapisStyle(13, FontWeight.SemiBold, Color.White, mono = true, lineHeight = 17))
                                        Spacer(Modifier.height(8.dp))
                                        Text("UNGGAH", style = lapisStyle(10, FontWeight.SemiBold, HeroMuted, lineHeight = 13, letterSpacing = 0.8f))
                                        Text(formatMbps(stats.upBps), style = lapisStyle(13, FontWeight.SemiBold, Color.White, mono = true, lineHeight = 17))
                                    }
                                }
                            }
                        }
                    }

                    is ConnectionState.Connecting -> {
                        StatusCard {
                            Text("Menghubungkan…", style = lapisStyle(20, FontWeight.Bold, LapisColors.ink, lineHeight = 26))
                            Spacer(Modifier.height(4.dp))
                            Text(s.profileName, style = lapisStyle(13, FontWeight.Normal, LapisColors.muted, lineHeight = 18))
                            Spacer(Modifier.height(18.dp))
                            LapisPowerButton(connected = false, onClick = {}, connecting = true, enabled = false)
                        }
                    }

                    is ConnectionState.Disconnecting -> {
                        StatusCard {
                            Text("Memutuskan…", style = lapisStyle(20, FontWeight.Bold, LapisColors.ink, lineHeight = 26))
                            Spacer(Modifier.height(4.dp))
                            Text(s.profileName, style = lapisStyle(13, FontWeight.Normal, LapisColors.muted, lineHeight = 18))
                            Spacer(Modifier.height(18.dp))
                            LapisPowerButton(connected = true, onClick = {}, connecting = true, enabled = false)
                        }
                    }

                    is ConnectionState.Failed -> {
                        StatusCard {
                            Text("Gagal terhubung", style = lapisStyle(20, FontWeight.Bold, LapisColors.danger, lineHeight = 26))
                            Spacer(Modifier.height(4.dp))
                            Text(s.profileName, style = lapisStyle(13, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18))
                            Spacer(Modifier.height(8.dp))
                            Text(s.message, style = lapisStyle(12, FontWeight.Normal, LapisColors.danger, lineHeight = 17))
                        }
                    }

                    ConnectionState.Disconnected -> {
                        StatusCard {
                            Text("Belum terhubung", style = lapisStyle(20, FontWeight.Bold, LapisColors.ink, lineHeight = 26))
                            val activeName = active?.name
                            if (activeName != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(activeName, style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink2, lineHeight = 18))
                                if (activeSummary.isNotEmpty()) {
                                    Text(activeSummary, style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15))
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            LapisPowerButton(connected = false, onClick = { connect() })
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                when (state) {
                    is ConnectionState.Connected, is ConnectionState.Connecting -> {
                        LapisPrimaryButton(
                            text = "Putuskan",
                            onClick = { disconnect() },
                            modifier = Modifier.fillMaxWidth(),
                            fill = LapisColors.danger,
                        )
                    }

                    is ConnectionState.Disconnecting -> {
                        LapisPrimaryButton(text = "Memutuskan…", onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false)
                    }

                    is ConnectionState.Failed -> {
                        LapisPrimaryButton(text = "Coba lagi", onClick = { connect() }, modifier = Modifier.fillMaxWidth())
                    }

                    ConnectionState.Disconnected -> {
                        LapisPrimaryButton(text = "Sambungkan", onClick = { connect() }, modifier = Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.height(10.dp))
                LapisSecondaryButton(text = "Ganti profil", onClick = onPickProfile, modifier = Modifier.fillMaxWidth())

                Spacer(Modifier.height(16.dp))

                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Log tunnel", style = lapisStyle(13, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18))
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "Lihat log",
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenLog)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                style = lapisStyle(12, FontWeight.SemiBold, LapisColors.primary, lineHeight = 16),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val recent = remember(logs) { lastLogEntries(logs, 4) }
                        if (recent.isEmpty()) {
                            Text(
                                text = "Belum ada log sesi.",
                                style = lapisStyle(10, FontWeight.Normal, LapisColors.muted, mono = true, lineHeight = 15),
                            )
                        } else {
                            recent.forEachIndexed { index, entry ->
                                if (index > 0) Spacer(Modifier.height(5.dp))
                                LogPreviewRow(entry)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(content: @Composable () -> Unit) {
    LapisCard(modifier = Modifier.fillMaxWidth(), radius = 26.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = { content() },
        )
    }
}

@Composable
private fun LogPreviewRow(entry: LogEntry) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = formatShortTimestamp(entry.timestampMs),
            style = lapisStyle(10, FontWeight.Normal, LapisColors.muted, mono = true, lineHeight = 14),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = entry.tag,
            style = lapisStyle(10, FontWeight.Bold, logLevelColorOnLight(entry.level), mono = true, lineHeight = 14),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = entry.message,
            modifier = Modifier.weight(1f),
            style = lapisStyle(10, FontWeight.Normal, LapisColors.ink2, mono = true, lineHeight = 14),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
