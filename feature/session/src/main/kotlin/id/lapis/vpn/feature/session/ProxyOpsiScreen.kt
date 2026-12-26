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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.lapis.vpn.designsystem.LapisBackHeader
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisField
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.ProxyType
import kotlinx.coroutines.launch

@Composable
fun ProxyOpsiScreen(
    deps: LapisDeps,
    onBack: () -> Unit,
) {
    val settings by deps.settings.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var proxyText by remember { mutableStateOf(settings.proxyDefault) }
    var proxyDirty by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings.proxyDefault) {
        if (!proxyDirty) proxyText = settings.proxyDefault
    }

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            LapisBackHeader(
                title = "Proxy & Opsi Tunnel",
                onBack = onBack,
                actions = {
                    HeaderAction(text = "Reset", primary = false, onClick = { showResetDialog = true })
                },
            )
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 28.dp)) {
                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Proxy default", style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18))
                        Spacer(Modifier.height(12.dp))
                        SegmentControl(
                            options = ProxyType.entries.map { it.label },
                            selectedIndex = ProxyType.entries.indexOf(settings.proxyType),
                            onSelect = { index ->
                                val type = ProxyType.entries[index]
                                scope.launch { deps.settings.update { it.copy(proxyType = type) } }
                            },
                        )
                        Spacer(Modifier.height(14.dp))
                        LapisField(
                            label = "Proxy / Bug host",
                            value = proxyText,
                            onValueChange = { value ->
                                proxyText = value
                                proxyDirty = true
                                val normalized = parseProxyOrNull(value)
                                if (normalized != null) {
                                    scope.launch { deps.settings.update { it.copy(proxyDefault = normalized) } }
                                }
                            },
                            mono = true,
                            placeholder = "127.0.0.1:8080",
                        )
                        if (proxyText.isNotBlank() && parseProxyOrNull(proxyText) == null) {
                            FieldError("Format proxy tidak valid")
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                LapisCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Opsi tunnel", style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18))
                        Spacer(Modifier.height(6.dp))
                        ToggleRow(
                            title = "Kompresi data",
                            checked = settings.compressionEnabled,
                            onCheckedChange = { value ->
                                scope.launch { deps.settings.update { it.copy(compressionEnabled = value) } }
                            },
                        )
                        SectionDivider()
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text("SSH bits", style = lapisStyle(14, FontWeight.Medium, LapisColors.ink, lineHeight = 18))
                            Spacer(Modifier.height(8.dp))
                            SegmentControl(
                                options = listOf("0", "1", "2"),
                                selectedIndex = settings.sshBits.coerceIn(0, 2),
                                onSelect = { index ->
                                    scope.launch { deps.settings.update { it.copy(sshBits = index) } }
                                },
                            )
                        }
                        SectionDivider()
                        ToggleRow(
                            title = "Auto reconnect",
                            checked = settings.autoReconnect,
                            onCheckedChange = { value ->
                                scope.launch { deps.settings.update { it.copy(autoReconnect = value) } }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = Color.White,
            title = { Text("Reset opsi tunnel?", style = lapisStyle(16, FontWeight.SemiBold, LapisColors.ink, lineHeight = 21)) },
            text = {
                Text(
                    "Proxy default dan opsi tunnel dikembalikan ke bawaan.",
                    style = lapisStyle(13, FontWeight.Normal, LapisColors.ink2, lineHeight = 18),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        scope.launch {
                            deps.settings.resetTunnelDefaults()
                            proxyDirty = false
                            proxyText = deps.settings.settings.value.proxyDefault
                        }
                    },
                ) {
                    Text("Reset", style = lapisStyle(13, FontWeight.SemiBold, LapisColors.danger, lineHeight = 18))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Batal", style = lapisStyle(13, FontWeight.SemiBold, LapisColors.muted, lineHeight = 18))
                }
            },
        )
    }
}
