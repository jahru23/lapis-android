package id.lapis.vpn.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.lapis.vpn.designsystem.R
import kotlin.math.roundToInt

object LapisColors {
    val bg = Color(0xFFF4F6F2)
    val ink = Color(0xFF0D1F19)
    val ink2 = Color(0xFF33473F)
    val muted = Color(0xFF74857D)
    val line = Color(0xFFE1E9E3)
    val primary = Color(0xFF0C8F62)
    val primaryDark = Color(0xFF0A6B4A)
    val mint = Color(0xFFDDF3E7)
    val mint2 = Color(0xFFECF8F1)
    val lime = Color(0xFFC9F26B)
    val amber = Color(0xFFB7791F)
    val amberSoft = Color(0xFFFDF1DC)
    val violet = Color(0xFF6553F4)
    val violetSoft = Color(0xFFEEECFF)
    val blue = Color(0xFF2D7FF9)
    val blueSoft = Color(0xFFE9F1FF)
    val blueDark = Color(0xFF1B5FC9)
    val soft = Color(0xFFEEF3EE)
    val dark = Color(0xFF0E2A22)
    val terminal = Color(0xFF0F2A22)
    val danger = Color(0xFFD64545)
    val white = Color.White
}

val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val MonoFamily = FontFamily(
    Font(R.font.dejavu_sans_mono, FontWeight.Normal),
    Font(R.font.dejavu_sans_mono_bold, FontWeight.Bold),
)

fun lapisStyle(
    size: Int,
    weight: FontWeight = FontWeight.Normal,
    color: Color = LapisColors.ink,
    mono: Boolean = false,
    lineHeight: Int = (size * 1.32f).roundToInt(),
    letterSpacing: Float = 0f,
): TextStyle = TextStyle(
    fontFamily = if (mono) MonoFamily else InterFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    color = color,
    letterSpacing = letterSpacing.sp,
)

@Composable
fun LapisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = LapisColors.primary,
            onPrimary = Color.White,
            secondary = LapisColors.primaryDark,
            background = LapisColors.bg,
            surface = LapisColors.white,
            onSurface = LapisColors.ink,
            onBackground = LapisColors.ink,
            outline = LapisColors.line,
        ),
        typography = Typography(),
        content = content,
    )
}
