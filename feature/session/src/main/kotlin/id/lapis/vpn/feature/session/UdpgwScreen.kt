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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.lapis.vpn.designsystem.LapisBackHeader
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisField
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisPill
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisToggle
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.ProfileRules
import kotlinx.coroutines.launch

@Composable
fun UdpgwScreen(
    deps: LapisDeps,
    onBack: () -> Unit,
) {
    val settings by deps.settings.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var hostText by remember { mutableStateOf(settings.udpgwHost) }
    var hostDirty by remember { mutableStateOf(false) }
    var portText by remember { mutableStateOf(settings.udpgwPort.toString()) }
    var portDirty by remember { mutableStateOf(false) }

    LaunchedEffect(settings.udpgwHost) {
        if (!hostDirty) hostText = settings.udpgwHost
    }
    LaunchedEffect(settings.udpgwPort) {
        if (!portDirty) portText = settings.udpgwPort.toString()
    }

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding(),
        ) {
            LapisBackHeader(title = "UDPGW", onBack = onBack)
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 28.dp)) {
                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "UDPGW",
                                modifier = Modifier.weight(1f),
                                style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18),
                            )
                            LapisPill(
                                text = if (settings.udpgwEnabled) "Aktif" else "Nonaktif",
                                bg = if (settings.udpgwEnabled) LapisColors.mint else LapisColors.soft,
                                fg = if (settings.udpgwEnabled) LapisColors.primaryDark else LapisColors.muted,
                                fontSize = 10,
                            )
                            Spacer(Modifier.width(10.dp))
                            LapisToggle(
                                checked = settings.udpgwEnabled,
                                onCheckedChange = { value ->
                                    scope.launch { deps.settings.update { it.copy(udpgwEnabled = value) } }
                                },
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        LapisField(
                            label = "Host",
                            value = hostText,
                            onValueChange = { value ->
                                hostText = value
                                hostDirty = true
                                val valid = validUdpgwHost(value)
                                if (valid != null) {
                                    scope.launch { deps.settings.update { it.copy(udpgwHost = valid) } }
                                }
                            },
                            mono = true,
                            placeholder = "127.0.0.1",
                        )
                        if (hostText.isNotBlank() && validUdpgwHost(hostText) == null) {
                            FieldError("Host tidak valid")
                        }
                        Spacer(Modifier.height(12.dp))
                        LapisField(
                            label = "Port",
                            value = portText,
                            onValueChange = { value ->
                                val digits = value.filter { it.isDigit() }
                                portText = digits
                                portDirty = true
                                val valid = validUdpgwPort(digits)
                                if (valid != null) {
                                    scope.launch { deps.settings.update { it.copy(udpgwPort = valid) } }
                                }
                            },
                            mono = true,
                            keyboardType = KeyboardType.Number,
                            placeholder = "7300",
                        )
                        if (portText.isNotBlank() && validUdpgwPort(portText) == null) {
                            FieldError("Port harus 1–65535")
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Jalankan di VPS:",
                                modifier = Modifier.weight(1f),
                                style = lapisStyle(13, FontWeight.SemiBold, LapisColors.ink2, lineHeight = 18),
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        copyToClipboard(context, "Perintah BadVPN", ProfileRules.UDPGW_COMMAND)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LapisIcon(icon = LapisIcon.COPY, tint = LapisColors.primary, size = 16.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Salin", style = lapisStyle(12, FontWeight.SemiBold, LapisColors.primary, lineHeight = 16))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(LapisColors.terminal)
                                .padding(14.dp),
                        ) {
                            Text(
                                text = ProfileRules.UDPGW_COMMAND,
                                style = lapisStyle(11, FontWeight.Normal, Color(0xFFDCEAE3), mono = true, lineHeight = 17),
                            )
                        }
                    }
                }
            }
        }
    }
}
