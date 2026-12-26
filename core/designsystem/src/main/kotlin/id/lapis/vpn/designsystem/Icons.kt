package id.lapis.vpn.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class LapisIcon(val d: String, val filled: Boolean = false) {
    HOME("M3 11.2 L12 3.2 L21 11.2 M5.2 9.4 V20.8 H18.8 V9.4 M9.6 20.8 V14.2 H14.4 V20.8"),
    GLOBE("M12 2.8 C17 2.8 21.2 7 21.2 12 C21.2 17 17 21.2 12 21.2 C7 21.2 2.8 17 2.8 12 C2.8 7 7 2.8 12 2.8 Z M2.8 12 H21.2 M12 2.8 C8.9 6.4 8.9 17.6 12 21.2 M12 2.8 C15.1 6.4 15.1 17.6 12 21.2"),
    USER("M7.6 7.6 C7.6 5.2 9.6 3.2 12 3.2 C14.4 3.2 16.4 5.2 16.4 7.6 C16.4 10 14.4 12 12 12 C9.6 12 7.6 10 7.6 7.6 Z M4.6 20.6 C6.2 16.9 8.8 15.4 12 15.4 C15.2 15.4 17.8 16.9 19.4 20.6"),
    PLUS("M12 4.5 V19.5 M4.5 12 H19.5"),
    WIFI("M2.8 9.2 C7.6 4.6 16.4 4.6 21.2 9.2 M6 12.9 C9.6 9.6 14.4 9.6 18 12.9 M9.3 16.4 C10.9 15 13.1 15 14.7 16.4 M12 19.6 L12.01 19.6"),
    CHEVRON_LEFT("M14.8 5 L8 12 L14.8 19"),
    CHEVRON_RIGHT("M9.5 5 L16 12 L9.5 19"),
    CHEVRON_DOWN("M5 9 L12 16 L19 9"),
    SLIDERS("M4 6.5 H5.2 M10.8 6.5 H20 M4 12 H12.7 M18.3 12 H20 M4 17.5 H7.7 M13.3 17.5 H20 M8 4.1 C9.3 4.1 10.4 5.2 10.4 6.5 C10.4 7.8 9.3 8.9 8 8.9 C6.7 8.9 5.6 7.8 5.6 6.5 C5.6 5.2 6.7 4.1 8 4.1 Z M15.5 9.6 C16.8 9.6 17.9 10.7 17.9 12 C17.9 13.3 16.8 14.4 15.5 14.4 C14.2 14.4 13.1 13.3 13.1 12 C13.1 10.7 14.2 9.6 15.5 9.6 Z M10.5 15.1 C11.8 15.1 12.9 16.2 12.9 17.5 C12.9 18.8 11.8 19.9 10.5 19.9 C9.2 19.9 8.1 18.8 8.1 17.5 C8.1 16.2 9.2 15.1 10.5 15.1 Z"),
    LAYERS("M12 3.2 L20.5 8 L12 12.8 L3.5 8 Z M3.8 12.4 L12 17 L20.2 12.4 M3.8 16.6 L12 21 L20.2 16.6"),
    TERMINAL("M4.5 4.5 H19.5 V19.5 H4.5 Z M7.8 9.8 L11 12.2 L7.8 14.6 M12.8 15 H16.5"),
    INFO("M12 2.8 C17 2.8 21.2 7 21.2 12 C21.2 17 17 21.2 12 21.2 C7 21.2 2.8 17 2.8 12 C2.8 7 7 2.8 12 2.8 Z M12 11 V16.5 M12 7.6 V7.7"),
    POWER("M12 3 V11 M7.1 5.6 C4.8 7.3 3.4 10 3.4 12.8 C3.4 17.6 7.3 21.4 12 21.4 C16.7 21.4 20.6 17.6 20.6 12.8 C20.6 10 19.2 7.3 16.9 5.6"),
    QR("M3 3 H8 V8 H3 Z M16 3 H21 V8 H16 Z M3 16 H8 V21 H3 Z M12 4 H13 M11 12 H13 V14 H11 M15 12 H16 V14 M15 16 H16 V19 H15 M18 13 H20 M17 18 H21 V21 H18 M12 17 H13 V19"),
    TRASH("M5 7 H19 M9 7 V5 H15 V7 M7 7 L8 19 H16 L17 7 M10 10 V16 M14 10 V16"),
    EDIT("M15.4 4.5 L19.4 8.5 L9.8 18.2 L5.2 19.3 L6.3 14.6 Z M13.8 6.2 L17.8 10.2"),
    COPY("M9 9 H20 V20 H9 Z M4 15 V4 H15"),
    CHECK("M5 12.5 L10 17.5 L19 7"),
    CLOSE("M6 6 L18 18 M18 6 L6 18"),
    LOCK("M6 11 H18 V20 H6 Z M8.5 11 V8 C8.5 5.6 10 4 12 4 C14 4 15.5 5.6 15.5 8 V11"),
    STAR("M12 3.5 L14.6 8.8 L20.5 9.6 L16.2 13.8 L17.2 19.6 L12 16.9 L6.8 19.6 L7.8 13.8 L3.5 9.6 L9.4 8.8 Z"),
    SEARCH("M10.5 4 C14.1 4 17 6.9 17 10.5 C17 14.1 14.1 17 10.5 17 C6.9 17 4 14.1 4 10.5 C4 6.9 6.9 4 10.5 4 Z M15.2 15.2 L20.5 20.5"),
    SHIELD("M12 3 L20 6 V12 C20 16.5 16.7 19.8 12 21 C7.3 19.8 4 16.5 4 12 V6 Z"),
    CLIPBOARD("M8 5 H16 V8 H8 Z M8 6.5 H5.5 V20.5 H18.5 V6.5 H16 M8.5 11 H15.5 M8.5 14.5 H15.5 M8.5 18 H13"),
    FILE("M6 3.5 H14 L18.5 8 V20.5 H6 Z M14 3.5 V8 H18.5"),
    SIGNAL("M4 19 V15 M9 19 V11 M14 19 V7 M19 19 V3"),
    GLOBE_OFF("M3 3 L21 21 M10.5 5.4 C11 5.4 11.5 5.4 12 5.4 C17 5.4 21.2 9.6 21.2 14.6 M12 3.2 C7 3.2 2.8 7.4 2.8 12.4 C2.8 14 3.2 15.5 3.9 16.8"),
}

@Composable
fun LapisIcon(
    icon: LapisIcon,
    modifier: Modifier = Modifier,
    tint: Color = LapisColors.ink,
    size: Dp = 24.dp,
    strokeWidth: Float = 2f,
) {
    Canvas(modifier.size(size)) {
        val scaleFactor = this.size.minDimension / 24f
        val path: Path = PathParser().parsePathString(icon.d).toPath()
        scale(scaleFactor, scaleFactor, pivot = Offset.Zero) {
            drawPath(
                path = path,
                color = tint,
                style = if (icon.filled) Fill else Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}
