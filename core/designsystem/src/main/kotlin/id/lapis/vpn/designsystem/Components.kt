package id.lapis.vpn.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lapis.vpn.model.Routes

@Composable
fun LapisCard(
    modifier: Modifier = Modifier,
    fill: Color = LapisColors.white,
    radius: Dp = 24.dp,
    border: Color? = LapisColors.line,
    elevation: Dp = 10.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    val base = modifier
        .shadow(elevation, shape, clip = false)
        .clip(shape)
        .background(fill)
    val bordered = if (border != null) base.border(1.dp, border, shape) else base
    Box(modifier = if (onClick != null) bordered.clickable(onClick = onClick) else bordered, content = content)
}

@Composable
fun LapisSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = lapisStyle(12, FontWeight.SemiBold, LapisColors.muted, lineHeight = 16),
    )
}

@Composable
fun LapisToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val track by animateColorAsState(if (checked) LapisColors.primary else Color(0xFFDCE5DF), label = "track")
    Box(
        modifier = modifier
            .size(width = 38.dp, height = 22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(track)
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = if (checked) 19.dp else 3.dp)
                .size(16.dp)
                .shadow(2.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
fun LapisPill(
    text: String,
    modifier: Modifier = Modifier,
    bg: Color = LapisColors.mint,
    fg: Color = LapisColors.primaryDark,
    fontSize: Int = 10,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = lapisStyle(fontSize, FontWeight.SemiBold, fg, lineHeight = 14), maxLines = 1)
    }
}

@Composable
fun LapisPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fill: Color = LapisColors.primary,
    contentColor: Color = Color.White,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(if (enabled) fill else Color(0xFFCBD6CF))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = lapisStyle(13.5f.toInt(), FontWeight.SemiBold, contentColor, lineHeight = 18))
    }
}

@Composable
fun LapisSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: LapisIcon? = null,
    enabled: Boolean = true,
    tint: Color = LapisColors.ink,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, LapisColors.line, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            LapisIcon(icon = icon, tint = tint, size = 20.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text = text, style = lapisStyle(13, FontWeight.SemiBold, tint, lineHeight = 18))
    }
}

@Composable
fun LapisField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    placeholder: String = "",
    singleLine: Boolean = true,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = lapisStyle(12, FontWeight.SemiBold, LapisColors.ink, lineHeight = 16),
        )
        Spacer(Modifier.height(6.dp))
        val shape = RoundedCornerShape(14.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (singleLine) 46.dp else 120.dp)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, LapisColors.line, shape)
                .padding(horizontal = 14.dp),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
        ) {
            Box(modifier = Modifier.weight(1f).padding(top = if (singleLine) 0.dp else 12.dp)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(text = placeholder, style = lapisStyle(13, FontWeight.Normal, LapisColors.muted, mono = mono))
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = lapisStyle(13, if (mono) FontWeight.SemiBold else FontWeight.Normal, LapisColors.ink, mono = mono, lineHeight = 18),
                    singleLine = singleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                    cursorBrush = SolidColor(LapisColors.primary),
                )
            }
            if (trailing != null) trailing()
        }
    }
}

@Composable
fun LapisDropdownField(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    display: (String) -> String = { it },
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(text = label, style = lapisStyle(12, FontWeight.SemiBold, LapisColors.ink, lineHeight = 16))
        Spacer(Modifier.height(6.dp))
        val shape = RoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, LapisColors.line, shape)
                .clickable { expanded = true }
                .padding(horizontal = 14.dp),
        ) {
            Text(
                text = display(value),
                modifier = Modifier.align(Alignment.CenterStart),
                style = lapisStyle(13, if (mono) FontWeight.SemiBold else FontWeight.Normal, LapisColors.ink, mono = mono, lineHeight = 18),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LapisIcon(
                icon = LapisIcon.CHEVRON_DOWN,
                modifier = Modifier.align(Alignment.CenterEnd),
                tint = LapisColors.muted,
                size = 18.dp,
                strokeWidth = 1.8f,
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(Color.White),
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(display(option), style = lapisStyle(13, FontWeight.Normal, LapisColors.ink)) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun LapisBackHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .shadow(8.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, LapisColors.line, CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            LapisIcon(LapisIcon.CHEVRON_LEFT, tint = LapisColors.ink, size = 20.dp, strokeWidth = 2.2f)
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = lapisStyle(15, FontWeight.SemiBold, LapisColors.ink, lineHeight = 20),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

@Composable
fun LapisPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = lapisStyle(28, FontWeight.Bold, LapisColors.ink, lineHeight = 34, letterSpacing = -0.6f),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

enum class LapisTab(val label: String, val route: String, val icon: LapisIcon) {
    BERANDA("Beranda", Routes.BERANDA, LapisIcon.HOME),
    SERVER("Server", Routes.SERVER, LapisIcon.GLOBE),
    IMPOR("Impor", Routes.IMPOR, LapisIcon.PLUS),
    LOG("Log", Routes.LOG, LapisIcon.TERMINAL),
    PROFIL("Profil", Routes.PROFIL, LapisIcon.USER),
}

@Composable
fun LapisBottomNav(
    active: LapisTab,
    onSelect: (LapisTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = modifier
            .width(358.dp)
            .height(78.dp)
            .shadow(18.dp, shape, clip = false)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, LapisColors.line, shape)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LapisTab.entries.forEach { tab ->
            val on = tab == active
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight().clickable { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = if (on) Modifier
                        .width(64.dp)
                        .height(64.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(LapisColors.mint)
                    else Modifier,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    LapisIcon(
                        icon = tab.icon,
                        tint = if (on) LapisColors.primaryDark else Color(0xFF7A8B82),
                        size = 24.dp,
                        strokeWidth = 2.1f,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = lapisStyle(11, if (on) FontWeight.SemiBold else FontWeight.Medium, if (on) LapisColors.primaryDark else LapisColors.muted, lineHeight = 14),
                    )
                }
            }
        }
    }
}

@Composable
fun LapisTerminalPanel(
    modifier: Modifier = Modifier,
    title: String = "lapis.log",
    live: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LapisColors.terminal)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFF5F57)))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFFBD2E)))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF28C840)))
            Spacer(Modifier.width(10.dp))
            Text(text = title, style = lapisStyle(11, FontWeight.Normal, Color(0xFF9FB8AD), mono = true, lineHeight = 15))
            Spacer(Modifier.weight(1f))
            if (live) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF1B3A30))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text("LIVE", style = lapisStyle(9, FontWeight.SemiBold, LapisColors.lime, lineHeight = 12))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1E3B31)))
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
fun LapisPowerButton(
    connected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    connecting: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(82.dp)
            .shadow(18.dp, shape, clip = false)
            .clip(shape)
            .background(if (connected) LapisColors.primary else LapisColors.dark)
            .clickable(enabled = enabled && !connecting, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LapisIcon(
            icon = LapisIcon.POWER,
            tint = if (connected) LapisColors.lime else Color.White,
            size = 34.dp,
            strokeWidth = 2.2f,
        )
    }
}

@Composable
fun LapisFlag(country: String, modifier: Modifier = Modifier) {
    val code = country.uppercase()
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(LapisColors.soft),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            when (code) {
                "SG" -> {
                    drawRect(Color(0xFFDF3B3B), size = Size(size.width, size.height / 2f))
                    drawRect(Color.White, topLeft = Offset(0f, size.height / 2f), size = Size(size.width, size.height / 2f))
                    drawCircle(Color.White, radius = size.width * 0.16f, center = Offset(size.width * 0.32f, size.height * 0.26f))
                    drawCircle(Color(0xFFDF3B3B), radius = size.width * 0.12f, center = Offset(size.width * 0.38f, size.height * 0.26f))
                }
                "JP" -> {
                    drawRect(Color.White)
                    drawCircle(Color(0xFFD9343E), radius = size.width * 0.26f, center = center)
                    drawRect(Color(0xFFD8DEE0), style = Stroke(width = 1.5f))
                }
                "ID" -> {
                    drawRect(Color(0xFFD9343E), size = Size(size.width, size.height / 2f))
                    drawRect(Color.White, topLeft = Offset(0f, size.height / 2f), size = Size(size.width, size.height / 2f))
                }
                "DE" -> {
                    drawRect(Color(0xFF151515), size = Size(size.width, size.height / 3f))
                    drawRect(Color(0xFFD9343E), topLeft = Offset(0f, size.height / 3f), size = Size(size.width, size.height / 3f))
                    drawRect(Color(0xFFFFCC00), topLeft = Offset(0f, size.height * 2f / 3f), size = Size(size.width, size.height / 3f))
                }
                else -> {
                    drawRect(LapisColors.soft)
                }
            }
        }
    }
}

@Composable
fun LapisScreen(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LapisColors.bg),
        content = content,
    )
}
