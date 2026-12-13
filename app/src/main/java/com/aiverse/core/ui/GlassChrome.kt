package com.aiverse.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.LocalSurfaceGlassStyle
import com.aiverse.core.theme.semanticColors

/**
 * 玻璃主题下的顶栏底板：半透明表面色 + 顶部一层很淡的高光 + 底部 1dp 发丝线。
 *
 * 只在「HyperOS 玻璃」档生效，其余主题原样返回，不影响原有观感。
 * 底色本身就是半透明的，滚动内容靠近顶栏时会从底板后透出来，形成磨砂层的层次；
 * 顶栏上方接状态栏，所以不加整圈描边，只留一条底边，避免画出悬浮方框的感觉。
 */
@Composable
fun Modifier.glassTopBarSurface(): Modifier {
    if (!LocalSurfaceGlassStyle.current) return this
    val surface = MaterialTheme.semanticColors.surfaceGlass
    val hairline = MaterialTheme.semanticColors.surfaceGlassBorder
    val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val highlight = if (lightBackground) {
        Color.White.copy(alpha = 0.22f)
    } else {
        Color.White.copy(alpha = 0.06f)
    }
    return drawBehind {
        drawRect(surface)
        // 高光只铺在上半段，越往下越透，玻璃的「厚度」感主要来自这一层。
        drawRect(Brush.verticalGradient(listOf(highlight, Color.Transparent)))
        val hair = 1.dp.toPx()
        drawRect(
            color = hairline,
            topLeft = Offset(0f, size.height - hair),
            size = Size(size.width, hair)
        )
    }
}

/** 玻璃主题下顶栏是否改用透明底交给 [glassTopBarSurface] 绘制。 */
@Composable
fun glassTopBarActive(): Boolean = LocalSurfaceGlassStyle.current

/** 玻璃主题下顶栏的容器色：玻璃档透明（底色由 [glassTopBarSurface] 铺），其余档沿用 [fallback]。 */
@Composable
fun glassTopBarContainer(fallback: Color): Color =
    if (LocalSurfaceGlassStyle.current) Color.Transparent else fallback
