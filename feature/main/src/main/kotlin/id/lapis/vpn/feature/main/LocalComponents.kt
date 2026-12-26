package id.lapis.vpn.feature.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisScreen
import id.lapis.vpn.designsystem.LapisBackHeader
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.Routes

internal fun NavHostController.goToRoot(route: String) {
    navigate(route) {
        popUpTo(Routes.BERANDA) { inclusive = false }
        launchSingleTop = true
    }
}

internal fun NavHostController.goHome() {
    if (!popBackStack(Routes.BERANDA, false)) {
        navigate(Routes.BERANDA) {
            popUpTo(graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }
}

@Composable
internal fun NotFoundScreen(title: String, onBack: () -> Unit) {
    LapisScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            LapisBackHeader(title = title, onBack = onBack)
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Profil tidak ditemukan",
                    style = lapisStyle(13, FontWeight.Medium, LapisColors.muted, lineHeight = 18),
                )
            }
        }
    }
}

@Composable
internal fun HeaderTextAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (enabled) LapisColors.mint else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = lapisStyle(
                size = 13,
                weight = FontWeight.SemiBold,
                color = if (enabled) LapisColors.primaryDark else Color(0xFFAFBDB5),
                lineHeight = 18,
            ),
        )
    }
}

@Composable
internal fun HeaderCircleButton(
    icon: LapisIcon,
    onClick: () -> Unit,
    tint: Color = LapisColors.ink,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .shadow(8.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.dp, LapisColors.line, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LapisIcon(icon = icon, tint = tint, size = 19.dp, strokeWidth = 2f)
    }
}

@Composable
internal fun SmallActionButton(
    text: String,
    icon: LapisIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, LapisColors.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        LapisIcon(icon = icon, tint = LapisColors.ink2, size = 15.dp, strokeWidth = 2f)
        Spacer(Modifier.width(6.dp))
        Text(text = text, style = lapisStyle(12, FontWeight.SemiBold, LapisColors.ink2, lineHeight = 16))
    }
}

@Composable
internal fun LapisSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, LapisColors.line, shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LapisIcon(icon = LapisIcon.SEARCH, tint = LapisColors.muted, size = 18.dp, strokeWidth = 2f)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(text = placeholder, style = lapisStyle(13, FontWeight.Normal, LapisColors.muted, lineHeight = 18))
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                textStyle = lapisStyle(13, FontWeight.Normal, LapisColors.ink, lineHeight = 18),
                singleLine = true,
                cursorBrush = SolidColor(LapisColors.primary),
            )
        }
    }
}

@Composable
internal fun FilterChipPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) LapisColors.primary else Color.White)
            .border(1.dp, if (selected) LapisColors.primary else LapisColors.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = lapisStyle(
                size = 12,
                weight = FontWeight.SemiBold,
                color = if (selected) Color.White else LapisColors.ink2,
                lineHeight = 16,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ErrorText(message: String?, modifier: Modifier = Modifier) {
    if (message.isNullOrBlank()) return
    Text(
        text = message,
        modifier = modifier,
        style = lapisStyle(11, FontWeight.Medium, LapisColors.danger, lineHeight = 15),
    )
}

@Composable
internal fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = lapisStyle(13, FontWeight.Medium, LapisColors.ink, lineHeight = 18),
        )
        Spacer(Modifier.width(12.dp))
        id.lapis.vpn.designsystem.LapisToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}
