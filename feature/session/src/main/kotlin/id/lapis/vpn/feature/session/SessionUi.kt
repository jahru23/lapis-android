package id.lapis.vpn.feature.session

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.LapisToggle
import id.lapis.vpn.designsystem.lapisStyle
import id.lapis.vpn.model.LogLevel

@Composable
fun HeaderAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = true,
) {
    val bg = when {
        !enabled -> LapisColors.line
        primary -> LapisColors.primary
        else -> LapisColors.soft
    }
    val fg = if (primary) Color.White else LapisColors.ink
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = lapisStyle(12, FontWeight.SemiBold, fg, lineHeight = 16))
    }
}

@Composable
fun IconCircleButton(
    icon: LapisIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .shadow(8.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.dp, LapisColors.line, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LapisIcon(icon = icon, tint = LapisColors.ink, size = 20.dp, strokeWidth = 2f)
    }
}

@Composable
fun SegmentControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LapisColors.soft)
            .padding(4.dp),
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) Color.White else Color.Transparent)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option,
                    style = lapisStyle(
                        12,
                        if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        if (selected) LapisColors.ink else LapisColors.muted,
                        lineHeight = 16,
                    ),
                )
            }
        }
    }
}

@Composable
fun SettingRow(
    icon: LapisIcon,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    iconTint: Color = LapisColors.primaryDark,
    iconBg: Color = LapisColors.mint,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            LapisIcon(icon = icon, tint = iconTint, size = 20.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = lapisStyle(14, FontWeight.SemiBold, LapisColors.ink, lineHeight = 18))
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15))
        }
        LapisIcon(LapisIcon.CHEVRON_RIGHT, tint = LapisColors.muted, size = 18.dp, strokeWidth = 2f)
    }
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = lapisStyle(14, FontWeight.Medium, LapisColors.ink, lineHeight = 18))
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = lapisStyle(11, FontWeight.Normal, LapisColors.muted, lineHeight = 15))
            }
        }
        Spacer(Modifier.width(12.dp))
        LapisToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun LabeledToggle(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = lapisStyle(13, FontWeight.Medium, LapisColors.ink, lineHeight = 18), modifier = Modifier.weight(1f))
        LapisToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun FieldError(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.padding(start = 2.dp, top = 4.dp),
        style = lapisStyle(11, FontWeight.Medium, LapisColors.danger, lineHeight = 15),
    )
}

@Composable
fun SectionDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(1.dp)
            .background(LapisColors.line),
    )
}

fun logLevelColor(level: LogLevel): Color = when (level) {
    LogLevel.INFO -> Color(0xFF9FB8AD)
    LogLevel.OK -> Color(0xFF7FE3A8)
    LogLevel.WARN -> Color(0xFFF2C94C)
    LogLevel.ERROR -> Color(0xFFFF8A80)
}

fun logLevelColorOnLight(level: LogLevel): Color = when (level) {
    LogLevel.INFO -> LapisColors.muted
    LogLevel.OK -> LapisColors.primaryDark
    LogLevel.WARN -> LapisColors.amber
    LogLevel.ERROR -> LapisColors.danger
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
