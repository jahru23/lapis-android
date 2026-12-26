package id.lapis.vpn.feature.main

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import id.lapis.vpn.designsystem.LapisBackHeader
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisField
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisPill
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisSecondaryButton
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.Routes
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportXrayScreen(navController: NavHostController, deps: LapisDeps) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var text by remember { mutableStateOf(ImportDraft.consume()) }
    var name by remember { mutableStateOf(XrayFormLogic.DEFAULT_NEW_NAME) }
    var nameTouched by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
    var cameraMessage by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val parseState = remember(text, deps.importer) {
        XrayFormLogic.parseImportDraft(text, deps.importer)
    }

    LaunchedEffect(parseState) {
        if (parseState is XrayFormLogic.ImportParseState.Valid && !nameTouched) {
            name = parseState.profile.name.ifBlank { XrayFormLogic.DEFAULT_NEW_NAME }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            cameraMessage = null
            showScanner = true
        } else {
            cameraMessage = "Izin kamera diperlukan"
        }
    }

    val validState = parseState as? XrayFormLogic.ImportParseState.Valid
    val canContinue = validState != null && !saving

    fun save() {
        val state = validState ?: return
        if (saving) return
        saving = true
        val profile = XrayFormLogic.buildImportedProfile(state.profile, name)
        scope.launch {
            deps.profiles.upsert(profile)
            saving = false
            navController.navigate(Routes.tinjauXray(profile.id))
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
                title = "Impor Xray",
                onBack = { navController.popBackStack() },
                actions = {
                    HeaderTextAction(
                        text = "Lanjut",
                        enabled = canContinue,
                        onClick = { save() },
                    )
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 10.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Tempel konfigurasi Xray",
                    style = lapisStyle(20, FontWeight.Bold, LapisColors.ink, lineHeight = 25, letterSpacing = -0.3f),
                )
                LapisField(
                    label = "Konfigurasi",
                    value = text,
                    onValueChange = { text = it },
                    singleLine = false,
                    mono = true,
                    placeholder = "vless://…",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallActionButton(
                        text = "Tempel",
                        icon = LapisIcon.CLIPBOARD,
                        onClick = {
                            val copied = clipboard.getText()?.text?.trim().orEmpty()
                            if (copied.isNotEmpty()) text = copied
                        },
                    )
                    SmallActionButton(
                        text = "Bersihkan",
                        icon = LapisIcon.CLOSE,
                        onClick = {
                            text = ""
                            name = XrayFormLogic.DEFAULT_NEW_NAME
                            nameTouched = false
                        },
                    )
                }
                LapisSecondaryButton(
                    text = "Pindai QR",
                    icon = LapisIcon.QR,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val granted = context.checkSelfPermission(Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            cameraMessage = null
                            showScanner = true
                        } else {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                )
                ErrorText(cameraMessage)

                when (parseState) {
                    XrayFormLogic.ImportParseState.Empty -> Unit
                    is XrayFormLogic.ImportParseState.Invalid -> ErrorText(parseState.message)
                    is XrayFormLogic.ImportParseState.Valid -> {
                        LapisCard(
                            modifier = Modifier.fillMaxWidth(),
                            fill = LapisColors.mint2,
                            radius = 18.dp,
                            border = LapisColors.mint,
                            elevation = 0.dp,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(LapisColors.primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        LapisIcon(
                                            icon = LapisIcon.CHECK,
                                            tint = LapisColors.white,
                                            size = 13.dp,
                                            strokeWidth = 2.6f,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Konfigurasi valid",
                                        style = lapisStyle(13, FontWeight.SemiBold, LapisColors.primaryDark, lineHeight = 18),
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    parseState.chips.forEach { chip ->
                                        LapisPill(
                                            text = chip,
                                            bg = LapisColors.white,
                                            fg = LapisColors.primaryDark,
                                            fontSize = 11,
                                        )
                                    }
                                }
                            }
                        }
                        LapisField(
                            label = "Nama profil",
                            value = name,
                            onValueChange = {
                                name = it
                                nameTouched = true
                            },
                            placeholder = XrayFormLogic.DEFAULT_NEW_NAME,
                        )
                    }
                }
            }
        }
    }

    if (showScanner) {
        QrScannerDialog(
            onResult = { value ->
                text = value
                cameraMessage = null
                showScanner = false
            },
            onClose = { showScanner = false },
        )
    }
}
