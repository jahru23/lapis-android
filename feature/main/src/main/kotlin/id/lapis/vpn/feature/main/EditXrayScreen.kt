package id.lapis.vpn.feature.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.lapis.vpn.designsystem.LapisBackHeader
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisDropdownField
import id.lapis.vpn.designsystem.LapisField
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisSectionLabel
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.Routes
import id.lapis.vpn.model.XrayNetwork
import id.lapis.vpn.model.XrayOptions
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XraySecurity
import kotlinx.coroutines.launch

@Composable
fun EditXrayScreen(
    navController: NavHostController,
    deps: LapisDeps,
    profileId: String,
    part: String,
) {
    val profiles by deps.profiles.profiles.collectAsStateWithLifecycle()
    val profile = profiles.firstOrNull { it.id == profileId } as? XrayProfile
    val initial = remember(profile?.id) { profile?.let { XrayFormLogic.fromProfile(it) } }
    var form by remember(profile?.id) { mutableStateOf(initial) }
    var currentPart by remember(profile?.id) {
        mutableStateOf(
            if (part == XrayFormLogic.PART_KEAMANAN) XrayFormLogic.PART_KEAMANAN else XrayFormLogic.PART_DASAR,
        )
    }
    var attempted by remember(profile?.id) { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val current = form
    if (profile == null || current == null) {
        NotFoundScreen(
            title = "Edit Xray",
            onBack = { navController.popBackStack() },
        )
        return
    }

    val errs = remember(current, attempted) {
        if (attempted) XrayFormLogic.validate(current) else XrayFormLogic.FormErrors()
    }

    fun save() {
        val validation = XrayFormLogic.validate(current)
        attempted = true
        if (validation.isValid) {
            val updated = XrayFormLogic.toProfile(current, existing = profile)
            scope.launch {
                deps.profiles.upsert(updated)
                navController.goToRoot(Routes.SERVER)
            }
        } else if (validation.hasDasarErrors) {
            currentPart = XrayFormLogic.PART_DASAR
        } else {
            currentPart = XrayFormLogic.PART_KEAMANAN
        }
    }

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            LapisBackHeader(
                title = "Edit Xray",
                onBack = { navController.popBackStack() },
                actions = {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { showDelete = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        LapisIcon(
                            icon = LapisIcon.TRASH,
                            tint = LapisColors.danger,
                            size = 20.dp,
                            strokeWidth = 2f,
                        )
                    }
                    HeaderTextAction(
                        text = "Simpan",
                        onClick = { save() },
                    )
                },
            )

            // Segmented: Dasar | Keamanan
            Row(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LapisColors.soft)
                    .padding(4.dp),
            ) {
                PartSegment(
                    text = "Dasar",
                    selected = currentPart == XrayFormLogic.PART_DASAR,
                    modifier = Modifier.weight(1f),
                    onClick = { currentPart = XrayFormLogic.PART_DASAR },
                )
                PartSegment(
                    text = "Keamanan",
                    selected = currentPart == XrayFormLogic.PART_KEAMANAN,
                    modifier = Modifier.weight(1f),
                    onClick = { currentPart = XrayFormLogic.PART_KEAMANAN },
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 14.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (currentPart == XrayFormLogic.PART_DASAR) {
                    DasarSection(
                        form = current,
                        errors = errs,
                        onChange = { form = it },
                    )
                } else {
                    KeamananSection(
                        form = current,
                        errors = errs,
                        onChange = { form = it },
                    )
                }
            }
        }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            containerColor = LapisColors.white,
            title = {
                Text(
                    text = "Hapus profil?",
                    style = lapisStyle(16, FontWeight.Bold, LapisColors.ink, lineHeight = 20),
                )
            },
            text = {
                Text(
                    text = "Profil \"${current.name.ifBlank { profile.name }}\" akan dihapus.",
                    style = lapisStyle(13, FontWeight.Normal, LapisColors.ink2, lineHeight = 18),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        scope.launch {
                            deps.profiles.delete(profile.id)
                            navController.goToRoot(Routes.SERVER)
                        }
                    },
                ) {
                    Text(
                        text = "Hapus",
                        style = lapisStyle(13, FontWeight.SemiBold, LapisColors.danger, lineHeight = 18),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text(
                        text = "Batal",
                        style = lapisStyle(13, FontWeight.SemiBold, LapisColors.ink2, lineHeight = 18),
                    )
                }
            },
        )
    }
}

@Composable
private fun PartSegment(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = lapisStyle(
                size = 12,
                weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) LapisColors.primaryDark else LapisColors.muted,
                lineHeight = 16,
            ),
        )
    }
}

@Composable
private fun FormSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        LapisSectionLabel(
            text = title,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        LapisCard(
            modifier = Modifier.fillMaxWidth(),
            radius = 20.dp,
            elevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun DasarSection(
    form: XrayFormLogic.XrayForm,
    errors: XrayFormLogic.FormErrors,
    onChange: (XrayFormLogic.XrayForm) -> Unit,
) {
    FormSection(title = "Dasar") {
        Column {
            LapisField(
                label = "Nama profil",
                value = form.name,
                onValueChange = { onChange(form.copy(name = it)) },
                placeholder = XrayFormLogic.DEFAULT_NEW_NAME,
            )
            Spacer(Modifier.height(4.dp))
            ErrorText(errors.name)
        }
        Column {
            LapisField(
                label = "Alamat",
                value = form.address,
                onValueChange = { onChange(form.copy(address = it)) },
                mono = true,
            )
            Spacer(Modifier.height(4.dp))
            ErrorText(errors.address)
        }
        val portField: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier = modifier) {
                LapisField(
                    label = "Port",
                    value = form.port,
                    onValueChange = { raw ->
                        onChange(form.copy(port = raw.filter { it.isDigit() }.take(5)))
                    },
                    mono = true,
                    keyboardType = KeyboardType.Number,
                )
                Spacer(Modifier.height(4.dp))
                ErrorText(errors.port)
            }
        }
        if (XrayFormLogic.showEncryption(form.protocol)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                portField(Modifier.weight(1f))
                LapisField(
                    label = "Enkripsi",
                    value = form.encryption,
                    onValueChange = { onChange(form.copy(encryption = it)) },
                    modifier = Modifier.weight(1f),
                    mono = true,
                )
            }
        } else {
            portField(Modifier.fillMaxWidth())
        }
        if (XrayFormLogic.showUuid(form.protocol)) {
            Column {
                LapisField(
                    label = "UUID",
                    value = form.uuid,
                    onValueChange = { onChange(form.copy(uuid = it)) },
                    mono = true,
                )
                Spacer(Modifier.height(4.dp))
                ErrorText(errors.credential)
            }
        }
        if (XrayFormLogic.showPassword(form.protocol)) {
            Column {
                LapisField(
                    label = "Password",
                    value = form.password,
                    onValueChange = { onChange(form.copy(password = it)) },
                    mono = true,
                    password = true,
                )
                Spacer(Modifier.height(4.dp))
                ErrorText(errors.credential)
            }
        }
        if (XrayFormLogic.showVmessSecurity(form.protocol)) {
            LapisDropdownField(
                label = "Security",
                value = form.vmessSecurity,
                options = XrayOptions.vmessSecurities,
                onSelect = { onChange(form.copy(vmessSecurity = it)) },
            )
        }
        if (XrayFormLogic.showFlow(form.protocol)) {
            LapisDropdownField(
                label = "Flow",
                value = form.flow.ifEmpty { "none" },
                options = XrayOptions.flows,
                onSelect = { selected ->
                    onChange(form.copy(flow = if (selected == "none") "" else selected))
                },
            )
        }
    }

    FormSection(title = "Transport") {
        LapisDropdownField(
            label = "Network",
            value = form.network.label,
            options = XrayNetwork.entries.map { it.label },
            onSelect = { label ->
                val network = XrayNetwork.entries.firstOrNull { it.label == label } ?: form.network
                onChange(form.copy(network = network))
            },
        )
        if (XrayFormLogic.showHeaderType(form.network)) {
            LapisDropdownField(
                label = "Header type",
                value = form.headerType,
                options = XrayOptions.headerTypes,
                onSelect = { onChange(form.copy(headerType = it)) },
            )
        }
        if (XrayFormLogic.showGrpcMode(form.network)) {
            LapisDropdownField(
                label = "Mode",
                value = form.grpcMode,
                options = XrayOptions.grpcModes,
                onSelect = { onChange(form.copy(grpcMode = it)) },
            )
        }
        if (XrayFormLogic.showXhttpMode(form.network)) {
            LapisDropdownField(
                label = "Mode",
                value = form.xhttpMode,
                options = XrayOptions.xhttpModes,
                onSelect = { onChange(form.copy(xhttpMode = it)) },
            )
        }
        if (XrayFormLogic.showHost(form.network)) {
            LapisField(
                label = "Host",
                value = form.host,
                onValueChange = { onChange(form.copy(host = it)) },
                mono = true,
            )
        }
        if (XrayFormLogic.showAuthority(form.network)) {
            LapisField(
                label = "Authority",
                value = form.authority,
                onValueChange = { onChange(form.copy(authority = it)) },
                mono = true,
            )
        }
        if (XrayFormLogic.showPath(form.network)) {
            LapisField(
                label = "Path",
                value = form.path,
                onValueChange = { onChange(form.copy(path = it)) },
                mono = true,
            )
        }
        if (XrayFormLogic.showServiceName(form.network)) {
            LapisField(
                label = "ServiceName",
                value = form.serviceName,
                onValueChange = { onChange(form.copy(serviceName = it)) },
                mono = true,
            )
        }
    }
}

@Composable
private fun KeamananSection(
    form: XrayFormLogic.XrayForm,
    errors: XrayFormLogic.FormErrors,
    onChange: (XrayFormLogic.XrayForm) -> Unit,
) {
    FormSection(title = "Keamanan") {
        LapisDropdownField(
            label = "Security",
            value = form.security.label,
            options = XraySecurity.entries.map { it.label },
            onSelect = { label ->
                val security = XraySecurity.entries.firstOrNull { it.label == label } ?: form.security
                onChange(form.copy(security = security))
            },
        )
        if (XrayFormLogic.showSni(form.security)) {
            LapisField(
                label = "SNI",
                value = form.sni,
                onValueChange = { onChange(form.copy(sni = it)) },
                mono = true,
            )
        }
        if (XrayFormLogic.showFingerprint(form.security)) {
            LapisDropdownField(
                label = "Fingerprint",
                value = form.fingerprint,
                options = XrayOptions.fingerprints,
                onSelect = { onChange(form.copy(fingerprint = it)) },
            )
        }
        if (XrayFormLogic.showAlpn(form.security)) {
            LapisDropdownField(
                label = "ALPN",
                value = form.alpn.ifEmpty { "none" },
                options = XrayOptions.alpns,
                onSelect = { selected ->
                    onChange(form.copy(alpn = if (selected == "none") "" else selected))
                },
            )
        }
        if (XrayFormLogic.showAllowInsecure(form.security)) {
            ToggleRow(
                label = "Abaikan verifikasi sertifikat",
                checked = form.allowInsecure,
                onCheckedChange = { onChange(form.copy(allowInsecure = it)) },
            )
        }
        if (XrayFormLogic.showRealityFields(form.security)) {
            LapisField(
                label = "Public key",
                value = form.publicKey,
                onValueChange = { onChange(form.copy(publicKey = it)) },
                mono = true,
            )
            LapisField(
                label = "Short ID",
                value = form.shortId,
                onValueChange = { onChange(form.copy(shortId = it)) },
                mono = true,
            )
            LapisField(
                label = "SpiderX",
                value = form.spiderX,
                onValueChange = { onChange(form.copy(spiderX = it)) },
                mono = true,
            )
            LapisField(
                label = "mldsa65Verify",
                value = form.mldsa65Verify,
                onValueChange = { onChange(form.copy(mldsa65Verify = it)) },
                mono = true,
            )
        }
    }

    if (XrayFormLogic.showMux(form.protocol)) {
        FormSection(title = "Mux") {
            ToggleRow(
                label = "Aktifkan Mux",
                checked = form.muxEnabled,
                onCheckedChange = { onChange(form.copy(muxEnabled = it)) },
            )
            if (form.muxEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LapisField(
                        label = "TCP max inner",
                        value = form.muxMaxInnerConns,
                        onValueChange = { raw ->
                            onChange(form.copy(muxMaxInnerConns = raw.filter { it.isDigit() }.take(6)))
                        },
                        modifier = Modifier.weight(1f),
                        mono = true,
                        keyboardType = KeyboardType.Number,
                    )
                    LapisField(
                        label = "TCP max reuse",
                        value = form.muxMaxReuseTimes,
                        onValueChange = { raw ->
                            onChange(form.copy(muxMaxReuseTimes = raw.filter { it.isDigit() }.take(6)))
                        },
                        modifier = Modifier.weight(1f),
                        mono = true,
                        keyboardType = KeyboardType.Number,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LapisField(
                        label = "XUDP max inner",
                        value = form.muxXudpMaxInnerConns,
                        onValueChange = { raw ->
                            onChange(form.copy(muxXudpMaxInnerConns = raw.filter { it.isDigit() }.take(6)))
                        },
                        modifier = Modifier.weight(1f),
                        mono = true,
                        keyboardType = KeyboardType.Number,
                    )
                    LapisField(
                        label = "XUDP max reuse",
                        value = form.muxXudpMaxReuseTimes,
                        onValueChange = { raw ->
                            onChange(form.copy(muxXudpMaxReuseTimes = raw.filter { it.isDigit() }.take(6)))
                        },
                        modifier = Modifier.weight(1f),
                        mono = true,
                        keyboardType = KeyboardType.Number,
                    )
                }
                LapisDropdownField(
                    label = "Penanganan UDP/443",
                    value = form.muxUdp443,
                    options = XrayOptions.muxUdp443,
                    onSelect = { onChange(form.copy(muxUdp443 = it)) },
                )
                ErrorText(errors.mux)
            }
        }
    }
}
