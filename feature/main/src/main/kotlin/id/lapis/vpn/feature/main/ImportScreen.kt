package id.lapis.vpn.feature.main

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisPageHeader
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImportScreen(navController: NavHostController, deps: LapisDeps) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) { readTextFile(context, uri) }
                if (content.isNullOrBlank()) {
                    error = "Gagal membaca file"
                } else {
                    error = null
                    ImportDraft.text = content
                    navController.navigate(Routes.IMPOR_XRAY)
                }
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
            Spacer(Modifier.height(8.dp))
            LapisPageHeader(title = "Impor")
            Column(
                modifier = Modifier.padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(Modifier.height(6.dp))
                ImportMethodCard(
                    icon = LapisIcon.LAYERS,
                    iconTint = LapisColors.violet,
                    iconBg = LapisColors.violetSoft,
                    title = "Xray",
                    meta = "VLESS · VMess · Trojan",
                    description = "Link, JSON, atau QR",
                    onClick = { navController.navigate(Routes.IMPOR_XRAY) },
                )
                ImportMethodCard(
                    icon = LapisIcon.GLOBE,
                    iconTint = LapisColors.blue,
                    iconBg = LapisColors.blueSoft,
                    title = "SSH Tunnel",
                    meta = "Host · Akun · Mode",
                    description = "Direct · Payload · SNI · Proxy",
                    onClick = { navController.navigate(Routes.IMPOR_SSH) },
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SmallActionButton(
                        text = "Clipboard",
                        icon = LapisIcon.CLIPBOARD,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val copied = clipboard.getText()?.text?.trim().orEmpty()
                            if (copied.isEmpty()) {
                                error = "Clipboard kosong"
                            } else {
                                error = null
                                ImportDraft.text = copied
                                navController.navigate(Routes.IMPOR_XRAY)
                            }
                        },
                    )
                    SmallActionButton(
                        text = "Pilih file",
                        icon = LapisIcon.FILE,
                        modifier = Modifier.weight(1f),
                        onClick = { filePicker.launch(arrayOf("text/*", "application/json")) },
                    )
                }
                ErrorText(error)
            }
        }
    }
}

private fun readTextFile(context: Context, uri: android.net.Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        stream.bufferedReader().use { reader ->
            val sb = StringBuilder()
            val buffer = CharArray(4096)
            while (sb.length < MAX_IMPORT_CHARS) {
                val count = reader.read(buffer)
                if (count < 0) break
                sb.append(buffer, 0, count)
            }
            sb.toString()
        }
    }
}.getOrNull()

private const val MAX_IMPORT_CHARS = 262_144

@Composable
private fun ImportMethodCard(
    icon: LapisIcon,
    iconTint: Color,
    iconBg: Color,
    title: String,
    meta: String,
    description: String,
    onClick: () -> Unit,
) {
    LapisCard(
        modifier = Modifier.fillMaxWidth(),
        radius = 24.dp,
        elevation = 8.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                LapisIcon(icon = icon, tint = iconTint, size = 24.dp, strokeWidth = 2.1f)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = lapisStyle(16, FontWeight.SemiBold, LapisColors.ink, lineHeight = 20))
                Spacer(Modifier.height(3.dp))
                Text(text = meta, style = lapisStyle(12, FontWeight.Medium, LapisColors.ink2, lineHeight = 16))
                Spacer(Modifier.height(2.dp))
                Text(text = description, style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15))
            }
            LapisIcon(LapisIcon.CHEVRON_RIGHT, tint = LapisColors.muted, size = 18.dp, strokeWidth = 2f)
        }
    }
}
