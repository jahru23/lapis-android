package id.lapis.vpn.feature.session

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.lapis.vpn.designsystem.LapisBackHeader
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisSectionLabel
import id.lapis.vpn.model.LapisDeps
import kotlinx.coroutines.launch

@Composable
fun PengaturanScreen(
    deps: LapisDeps,
    onBack: () -> Unit,
    onOpenProxyOpsi: () -> Unit,
    onOpenUdpgw: () -> Unit,
) {
    val settings by deps.settings.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            LapisBackHeader(title = "Pengaturan", onBack = onBack)
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 28.dp)) {
                LapisSectionLabel("Tunnel")
                Spacer(Modifier.height(8.dp))
                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
                    Column(Modifier.fillMaxWidth()) {
                        SettingRow(
                            icon = LapisIcon.GLOBE,
                            title = "Proxy & Opsi Tunnel",
                            subtitle = "Proxy default, kompresi, SSH bits, auto reconnect",
                            onClick = onOpenProxyOpsi,
                            iconTint = LapisColors.blue,
                            iconBg = LapisColors.blueSoft,
                        )
                        SectionDivider()
                        SettingRow(
                            icon = LapisIcon.WIFI,
                            title = "UDPGW",
                            subtitle = udpgwStatusSubtitle(settings.udpgwEnabled, settings.udpgwHost, settings.udpgwPort),
                            onClick = onOpenUdpgw,
                            iconTint = LapisColors.primaryDark,
                            iconBg = LapisColors.mint,
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                LapisSectionLabel("Koneksi")
                Spacer(Modifier.height(8.dp))
                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
                    Column(Modifier.fillMaxWidth()) {
                        ToggleRow(
                            title = "Sambung otomatis",
                            checked = settings.autoConnect,
                            onCheckedChange = { value ->
                                scope.launch { deps.settings.update { it.copy(autoConnect = value) } }
                            },
                        )
                        SectionDivider()
                        ToggleRow(
                            title = "Kill switch",
                            checked = settings.killSwitch,
                            onCheckedChange = { value ->
                                scope.launch { deps.settings.update { it.copy(killSwitch = value) } }
                            },
                        )
                    }
                }
            }
        }
    }
}
