package id.lapis.vpn.feature.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import id.lapis.vpn.designsystem.LapisCard
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisFlag
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisPageHeader
import id.lapis.vpn.designsystem.LapisPill
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.Routes
import id.lapis.vpn.model.XrayProfile
import kotlinx.coroutines.launch

@Composable
fun ServerScreen(navController: NavHostController, deps: LapisDeps) {
    val profiles by deps.profiles.profiles.collectAsStateWithLifecycle()
    val active by deps.profiles.activeProfile.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(XrayFormLogic.ServerFilter.ALL) }
    var filterMenu by remember { mutableStateOf(false) }

    val filtered = remember(profiles, query, filter) {
        XrayFormLogic.filterProfiles(profiles, query, filter)
    }

    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(8.dp))
            LapisPageHeader(
                title = "Server",
                actions = {
                    Box {
                        HeaderCircleButton(
                            icon = LapisIcon.SLIDERS,
                            onClick = { filterMenu = true },
                        )
                        DropdownMenu(
                            expanded = filterMenu,
                            onDismissRequest = { filterMenu = false },
                            modifier = Modifier.background(Color.White),
                        ) {
                            XrayFormLogic.ServerFilter.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            style = lapisStyle(
                                                13,
                                                if (option == filter) FontWeight.SemiBold else FontWeight.Normal,
                                                if (option == filter) LapisColors.primaryDark else LapisColors.ink,
                                            ),
                                        )
                                    },
                                    onClick = {
                                        filter = option
                                        filterMenu = false
                                    },
                                )
                            }
                        }
                    }
                    HeaderCircleButton(
                        icon = LapisIcon.PLUS,
                        onClick = { navController.navigate(Routes.IMPOR) },
                    )
                },
            )
            Spacer(Modifier.height(14.dp))
            LapisSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Cari nama atau host",
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                XrayFormLogic.ServerFilter.entries.forEach { option ->
                    FilterChipPill(
                        text = option.label,
                        selected = filter == option,
                        onClick = { filter = option },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = when {
                                filter == XrayFormLogic.ServerFilter.FAVORIT -> "Belum ada favorit"
                                profiles.isEmpty() -> "Belum ada profil"
                                else -> "Profil tidak ditemukan"
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 40.dp),
                            style = lapisStyle(13, FontWeight.Medium, LapisColors.muted, lineHeight = 18),
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { profile ->
                        ProfileRow(
                            profile = profile,
                            isActive = active?.id == profile.id,
                            onSelect = {
                                scope.launch {
                                    deps.profiles.setActive(profile.id)
                                    navController.goHome()
                                }
                            },
                            onEdit = { navController.navigate(Routes.editXray(profile.id)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileRow(
    profile: Profile,
    isActive: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
) {
    LapisCard(
        modifier = Modifier.fillMaxWidth(),
        radius = 20.dp,
        elevation = 6.dp,
        onClick = onSelect,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LapisFlag(country = XrayFormLogic.flagCodeFor(profile))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.name,
                        modifier = Modifier.weight(1f, fill = false),
                        style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isActive) {
                        Spacer(Modifier.width(6.dp))
                        LapisPill(text = "Aktif", fontSize = 9)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = ProfileRules.summary(profile),
                        modifier = Modifier.weight(1f),
                        style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val latency = profile.latencyMs
                    if (latency != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "$latency ms",
                            style = lapisStyle(11, FontWeight.SemiBold, LapisColors.primaryDark, mono = true, lineHeight = 15),
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            if (profile is XrayProfile) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(LapisColors.soft)
                        .clickable(onClick = onEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    LapisIcon(LapisIcon.EDIT, tint = LapisColors.ink2, size = 17.dp, strokeWidth = 2f)
                }
            } else {
                LapisIcon(LapisIcon.CHEVRON_RIGHT, tint = LapisColors.muted, size = 18.dp, strokeWidth = 2f)
            }
        }
    }
}
