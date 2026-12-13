package com.aiverse.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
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

/**
 * 液态玻璃底板：给下拉菜单、弹层这类浮层用。
 *
 * 和顶栏的「模糊底图 + 色罩」不同，弹层在独立窗口里拿不到身后的内容，
 * 所以这里靠三样东西做出 iOS 液态玻璃的观感：足够透的底色、左上到右下的斜向镜面高光、
 * 以及一圈上亮下暗的亮边（玻璃厚度感主要来自这条边和内反光）。
 * 只在玻璃档生效，其他档原样返回。
 */
@Composable
fun Modifier.liquidGlassSurface(shape: Shape): Modifier {
    if (!LocalSurfaceGlassStyle.current) return this
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val tint = MaterialTheme.semanticColors.surfaceGlass
    val base = if (light) Color.White else Color(0xFF0A111C)
    val gloss = if (light) 0.46f else 0.22f
    val rim = if (light) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.34f)
    return this.clip(shape).drawBehind {
        // 透底：冷色底 + 玻璃色叠两层，总不透明度约一半，身后的界面能透出来。
        drawRect(base.copy(alpha = if (light) 0.34f else 0.36f))
        drawRect(tint.copy(alpha = 0.38f))
        // 镜面高光：从左上角斜着扫下来，越往下越淡。
        drawRect(
            Brush.linearGradient(
                0f to Color.White.copy(alpha = gloss),
                0.45f to Color.White.copy(alpha = gloss * 0.15f),
                1f to Color.Transparent,
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
        // 底部内反光：让下边缘有一点厚度，不是一张纸片。
        drawRect(
            Brush.verticalGradient(
                0.6f to Color.Transparent,
                1f to Color.White.copy(alpha = if (light) 0.14f else 0.07f)
            )
        )
        val outline = shape.createOutline(size, layoutDirection, this)
        drawPath(
            path = Path().apply { addOutline(outline) },
            brush = Brush.linearGradient(
                0f to rim,
                0.55f to rim.copy(alpha = rim.alpha * 0.3f),
                1f to rim.copy(alpha = rim.alpha * 0.75f),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            ),
            style = Stroke(width = 1.dp.toPx())
        )
    }
}
