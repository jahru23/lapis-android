package id.lapis.vpn.feature.main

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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.lapis.vpn.designsystem.LapisBackHeader
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisSecondaryButton
import id.lapis.vpn.designsystem.LapisSectionLabel
import id.lapis.vpn.designsystem.LapisToggle
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.Routes
import id.lapis.vpn.model.XrayProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReviewXrayScreen(
    navController: NavHostController,
    deps: LapisDeps,
    profileId: String,
) {
    val profiles by deps.profiles.profiles.collectAsStateWithLifecycle()
    val active by deps.profiles.activeProfile.collectAsStateWithLifecycle()
    val profile = profiles.firstOrNull { it.id == profileId } as? XrayProfile

    if (profile == null) {
        NotFoundScreen(
            title = "Tinjau profil",
            onBack = { navController.popBackStack() },
        )
        return
    }

    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    val rows = remember(profile) { XrayFormLogic.detailRows(profile) }
    val isActive = active?.id == profile.id

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            LapisBackHeader(
                title = "Tinjau profil",
                onBack = { navController.popBackStack() },
                actions = {
                    HeaderTextAction(
                        text = "Simpan",
                        onClick = { navController.goToRoot(Routes.SERVER) },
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Kartu ringkasan
                LapisCard(
                    modifier = Modifier.fillMaxWidth(),
                    radius = 22.dp,
                    elevation = 8.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(LapisColors.violetSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            LapisIcon(
                                icon = LapisIcon.LAYERS,
                                tint = LapisColors.violet,
                                size = 23.dp,
                                strokeWidth = 2.1f,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.name,
                                style = lapisStyle(16, FontWeight.SemiBold, LapisColors.ink, lineHeight = 20),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = ProfileRules.summary(profile),
                                style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15),
                            )
                        }
                    }
                }

                // Detail koneksi
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LapisSectionLabel(text = "Detail koneksi", modifier = Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                clipboard.setText(AnnotatedString(XrayFormLogic.detailClipboardText(profile)))
                                copied = true
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LapisIcon(
                            icon = if (copied) LapisIcon.CHECK else LapisIcon.COPY,
                            tint = LapisColors.primaryDark,
                            size = 14.dp,
                            strokeWidth = 2.1f,
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (copied) "Tersalin" else "Salin semua",
                            style = lapisStyle(11, FontWeight.SemiBold, LapisColors.primaryDark, lineHeight = 14),
                        )
                    }
                }
                LapisCard(
                    modifier = Modifier.fillMaxWidth(),
                    radius = 22.dp,
                    elevation = 8.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        rows.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                pair.forEach { (label, value) ->
                                    DetailCell(
                                        label = label,
                                        value = value,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Toggle profil utama
                LapisCard(
                    modifier = Modifier.fillMaxWidth(),
                    radius = 18.dp,
                    elevation = 4.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Jadikan profil utama",
                            modifier = Modifier.weight(1f),
                            style = lapisStyle(13, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18),
                        )
                        LapisToggle(
                            checked = isActive,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    scope.launch { deps.profiles.setActive(profile.id) }
                                }
                            },
                        )
                    }
                }

                LapisSecondaryButton(
                    text = "Ubah profil",
                    icon = LapisIcon.EDIT,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { navController.navigate(Routes.editXray(profile.id, XrayFormLogic.PART_DASAR)) },
                )
            }
        }
    }
}

@Composable
private fun DetailCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = lapisStyle(11, FontWeight.Medium, LapisColors.muted, lineHeight = 14),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            style = lapisStyle(12, FontWeight.SemiBold, LapisColors.ink, mono = true, lineHeight = 16),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
