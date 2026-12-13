package com.aiverse.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.GraphicsLayer
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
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

/**
 * 顶栏真实背景模糊用的离屏层：内容画一遍到 [source]，顶栏再把 [source] 模糊后垫在自己下面。
 *
 * 之所以要单独录一层：Compose 没法直接读"我背后画了什么"，只能让内容自己录一份，
 * 顶栏按同一坐标重放，模糊后的采样位置才和真实滚动内容对得上。
 */
@Composable
fun rememberGlassBackdropSource(): GraphicsLayer = rememberGraphicsLayer()

/** 模糊采样的中间层，和 [rememberGlassBackdropSource] 配对使用。 */
@Composable
fun rememberGlassBackdropSample(): GraphicsLayer = rememberGraphicsLayer()

/** 内容绘制时顺带把这一份录进 [source]；[enabled] 为 false 时完全不加开销。 */
fun Modifier.glassBackdropRecord(source: GraphicsLayer, enabled: Boolean): Modifier =
    if (!enabled) {
        this
    } else {
        drawWithContent {
            // 显式给出尺寸：离屏层要按当前这块区域建，不能落到默认的空尺寸上。
            val target = IntSize(size.width.toInt(), size.height.toInt())
            source.record(this, layoutDirection, target) {
                this@drawWithContent.drawContent()
            }
            drawLayer(source)
        }
    }

/**
 * 顶栏底板下垫一层对背景内容的真实高斯模糊：[source] 先从录好的内容层拷到 [sample]，
 * 给 [sample] 挂上模糊再把顶栏这块区域裁出来画。顶栏本身随后由 [glassTopBarSurface] 着色。
 */
@Composable
fun Modifier.glassTopBarBlur(
    source: GraphicsLayer,
    sample: GraphicsLayer,
    radius: Dp,
    enabled: Boolean
): Modifier {
    if (!enabled) return this
    val radiusPx = with(LocalDensity.current) { radius.toPx() }
    val effect = remember(radiusPx) { BlurEffect(radiusPx, radiusPx, TileMode.Clamp) }
    return drawWithContent {
        sample.renderEffect = effect
        val target = IntSize(size.width.toInt(), size.height.toInt())
        sample.record(this, layoutDirection, target) { drawLayer(source) }
        clipRect(right = size.width, bottom = size.height) { drawLayer(sample) }
        drawContent()
    }
}
