package com.aiverse.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlin.math.roundToInt

/**
 * 液态玻璃菜单：真正的「背后模糊 + 从按钮处长出/缩回」的浮层。
 *
 * 和 [AppDropdownMenu] 的区别在于它走独立悬浮窗（Dialog window）：
 * 只有在独立窗口上才能申请系统级跨窗口模糊（[WindowManager.LayoutParams.getBlurBehindRadius]），
 * 这样模糊的是**整个 Activity 的内容**（消息文字、图片、顶栏），而不是把半透明白色画在别人身上。
 *
 * 形变按水滴的做法：
 * - 展开用低阻尼弹簧，scale 略微过冲后回落（0.55 → 1.03 → 1.0）；
 * - 收起用短 tween 直接压扁（X 保留、Y 收得更多），视觉上是被吸回右上角按钮；
 * - 形变原点固定在右上角，所以看起来是「从 ··· 里长出来」而不是原地淡入。
 *
 * 非玻璃主题不要用这个，直接用 M3 的 DropdownMenu（本文件的窗口模糊只对玻璃档开启）。
 */
@Composable
fun LiquidGlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect,
    modifier: Modifier = Modifier,
    menuWidth: Dp = 208.dp,
    maxMenuHeight: Dp = 460.dp,
    itemMinHeight: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    // 退出动画要在 expanded 变 false 之后还活一会儿，所以自己维护一个 visible。
    var visible by remember { mutableStateOf(expanded) }
    val progress = remember { Animatable(if (expanded) 0f else 0f) }

    LaunchedEffect(expanded) {
        if (expanded) {
            visible = true
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.58f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else if (visible) {
            // 收起：短促、先压扁再消失，像水滴被吸回去。
            progress.animateTo(0f, animationSpec = tween(durationMillis = 130))
            visible = false
        }
    }

    if (!visible) return

    val shape = RoundedCornerShape(26.dp)
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = true
        )
    ) {
        // 悬浮窗本身透明、去暗角，再申请系统跨窗口模糊（和 AdaptiveModalBottomSheet 同口径）。
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val view = LocalView.current
        SideEffect {
            val window = dialogWindow ?: return@SideEffect
            window.setDimAmount(0f)
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.setBackgroundBlurRadius(56)
            }
            // 弹层是独立窗口，系统栏图标明暗不会自动跟随 Activity；不显式对齐就会「一点开图标变白」。
            val activity = view.context.findActivity()
            val activityLight = activity?.let {
                WindowCompat.getInsetsController(it.window, it.window.decorView)
                    .isAppearanceLightStatusBars
            } ?: false
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.isAppearanceLightStatusBars = activityLight
            controller.isAppearanceLightNavigationBars = activityLight
        }

        val density = LocalDensity.current
        val t = progress.value.coerceIn(0f, 1.05f)
        // 过冲只体现在 scale 上，透明度保持单调，避免闪。
        val alpha = progress.value.coerceIn(0f, 1f)

        BoxWithConstraints(modifier = Modifier.fillMaxSize().imePadding()) {
            val screenWidthPx = constraints.maxWidth.toFloat()
            val widthPx = with(density) { menuWidth.toPx() }
            val gapPx = with(density) { 6.dp.toPx() }
            val edgePx = with(density) { 10.dp.toPx() }
            val topPx = anchorBounds.bottom + gapPx
            val maxEndPx = (screenWidthPx - widthPx).coerceAtLeast(edgePx)
            val endPx = (screenWidthPx - anchorBounds.right).coerceIn(edgePx, maxEndPx)
            val leftPx = (screenWidthPx - endPx - widthPx).coerceAtLeast(edgePx)

            // 点空白关闭：透明遮罩铺满，不吃交互外的滚动手势。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest
                    )
            )

            Column(
                modifier = modifier
                    .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                    .width(menuWidth)
                    .heightIn(max = maxMenuHeight)
                    .graphicsLayer {
                        val enter = 0.55f + 0.45f * t
                        scaleX = (enter + (if (t > 1f) (t - 1f) * 0.35f else 0f)).coerceIn(0.4f, 1.06f)
                        scaleY = (0.5f + 0.5f * t).coerceIn(0.4f, 1.06f)
                        this.alpha = alpha
                        translationY = -(1f - alpha) * with(density) { 8.dp.toPx() }
                        transformOrigin = TransformOrigin(1f, 0f)
                    }
                    .liquidGlassSurface(shape)
                    .verticalScroll(rememberScrollState())
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalMenuItemMinHeight provides itemMinHeight
                ) {
                    content()
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var context: Context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
