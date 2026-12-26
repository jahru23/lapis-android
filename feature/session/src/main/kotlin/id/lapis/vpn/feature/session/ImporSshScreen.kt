package id.lapis.vpn.feature.session

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.lapis.vpn.designsystem.LapisBackHeader
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisDropdownField
import id.lapis.vpn.designsystem.LapisField
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.ProxyType
import id.lapis.vpn.model.SshMode
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun ImporSshScreen(
    deps: LapisDeps,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("443") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(SshMode.PROXY) }
    var payload by remember { mutableStateOf(ProfileRules.DEFAULT_PAYLOAD) }
    var sni by remember { mutableStateOf("") }
    var verifyCertificate by remember { mutableStateOf(false) }
    var proxyType by remember { mutableStateOf(ProxyType.HTTP) }
    var proxy by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val input = SshFormInput(
        name = name,
        host = host,
        portText = portText,
        username = username,
        password = password,
        mode = mode,
        payload = payload,
        sni = sni,
        verifyCertificate = verifyCertificate,
        proxyType = proxyType,
        proxy = proxy,
    )
    val validation = validateSshForm(input)
    val showErrors = submitted

    fun save() {
        submitted = true
        if (!validation.isValid) return
        scope.launch {
            val profile = buildSshProfile(input, id = "ssh-${UUID.randomUUID()}")
            deps.profiles.upsert(profile)
            deps.profiles.setActive(profile.id)
            onSaved()
        }
    }

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding(),
        ) {
            LapisBackHeader(
                title = "Impor SSH",
                onBack = onBack,
                actions = { HeaderAction("Simpan", onClick = { save() }) },
            )
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 28.dp)) {
                Text(
                    text = "Impor SSH",
                    style = lapisStyle(28, FontWeight.Bold, LapisColors.ink, lineHeight = 34, letterSpacing = -0.6f),
                )
                Spacer(Modifier.height(16.dp))

                LapisField(label = "Nama profil", value = name, onValueChange = { name = it }, placeholder = "SG Inject")
                if (showErrors && validation.nameError != null) FieldError(validation.nameError)
                Spacer(Modifier.height(12.dp))

                LapisField(label = "Host atau IP", value = host, onValueChange = { host = it }, placeholder = "sg01.lapis.net", mono = true)
                if (showErrors && validation.hostError != null) FieldError(validation.hostError)
                Spacer(Modifier.height(12.dp))

                Row {
                    LapisField(
                        label = "Port",
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                        modifier = Modifier.weight(0.8f),
                        keyboardType = KeyboardType.Number,
                        mono = true,
                    )
                    Spacer(Modifier.width(12.dp))
                    LapisField(
                        label = "Username",
                        value = username,
                        onValueChange = { username = it },
                        modifier = Modifier.weight(1.2f),
                        placeholder = "lapis-sg",
                        mono = true,
                    )
                }
                if (showErrors && validation.portError != null) FieldError(validation.portError)
                if (showErrors && validation.usernameError != null) FieldError(validation.usernameError)
                Spacer(Modifier.height(12.dp))

                LapisField(
                    label = "Password",
                    value = password,
                    onValueChange = { password = it },
                    password = true,
                )
                if (showErrors && validation.passwordError != null) FieldError(validation.passwordError)
                Spacer(Modifier.height(12.dp))

                LapisDropdownField(
                    label = "Mode SSH",
                    value = mode.label,
                    options = SshMode.entries.map { it.label },
                    onSelect = { label ->
                        mode = sshModeFromLabel(label)
                        if (mode == SshMode.PROXY && payload.isBlank()) payload = ProfileRules.DEFAULT_PAYLOAD
                    },
                )
                Spacer(Modifier.height(12.dp))

                when (mode) {
                    SshMode.DIRECT -> Unit

                    SshMode.PAYLOAD -> {
                        LapisField(
                            label = "Payload HTTP",
                            value = payload,
                            onValueChange = { payload = it },
                            mono = true,
                            singleLine = false,
                            placeholder = ProfileRules.DEFAULT_PAYLOAD,
                        )
                    }

                    SshMode.SNI -> {
                        LapisField(
                            label = "SNI / Bug host",
                            value = sni,
                            onValueChange = { sni = it },
                            mono = true,
                            placeholder = "m.facebook.com",
                        )
                        if (showErrors && validation.sniError != null) FieldError(validation.sniError)
                        Spacer(Modifier.height(8.dp))
                        LabeledToggle(
                            title = "Verifikasi sertifikat",
                            checked = verifyCertificate,
                            onCheckedChange = { verifyCertificate = it },
                        )
                    }

                    SshMode.PROXY -> {
                        LapisField(
                            label = "Payload HTTP",
                            value = payload,
                            onValueChange = { payload = it },
                            mono = true,
                            singleLine = false,
                            placeholder = ProfileRules.DEFAULT_PAYLOAD,
                        )
                        Spacer(Modifier.height(12.dp))
                        SegmentControl(
                            options = ProxyType.entries.map { it.label },
                            selectedIndex = ProxyType.entries.indexOf(proxyType),
                            onSelect = { index -> proxyType = ProxyType.entries[index] },
                        )
                        Spacer(Modifier.height(12.dp))
                        LapisField(
                            label = "Proxy / Bug host",
                            value = proxy,
                            onValueChange = { proxy = it },
                            mono = true,
                            placeholder = "m.facebook.com:8080",
                        )
                        if (proxy.isBlank()) {
                            Text(
                                text = "Port default 8080",
                                modifier = Modifier.padding(start = 2.dp, top = 4.dp),
                                style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15),
                            )
                        }
                        if (showErrors && validation.proxyError != null) FieldError(validation.proxyError)
                        Spacer(Modifier.height(12.dp))
                        LapisField(
                            label = "SNI (opsional)",
                            value = sni,
                            onValueChange = { sni = it },
                            mono = true,
                            placeholder = "opsional",
                        )
                    }
                }
            }
        }
    }
}
