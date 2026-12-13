package com.aiverse.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.aiverse.core.theme.LocalSurfaceGlassStyle
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.semanticColors
import compose.icons.FeatherIcons
import compose.icons.feathericons.Check

/**
 * 菜单项是否保留前置图标槽。由 [AppDropdownMenu] 下发：同一菜单内有无图标的条目都占同宽的前置槽，
 * 文字起点保持对齐；纯文字菜单可关掉槽位，避免整体右缩。
 */
private val LocalMenuItemLeadingSlot = staticCompositionLocalOf { true }

/**
 * 菜单项最小行高覆盖值。M3 浮层容器的上下留白是内部固定常量，调用方只能从项这一层收紧；
 * 项内边距本身受 48dp 触控目标兜底，收紧视觉靠覆盖行高，null 时保持原口径。
 */
private val LocalMenuItemMinHeight = staticCompositionLocalOf<Dp?> { null }

/**
 * 项目统一的下拉菜单容器：包装 M3 [DropdownMenu]，只注入形状、底色、阴影与描边。
 *
 * 不自绘 Popup，定位翻转、屏幕边缘钳制、超高滚动、进出动效与焦点管理仍由 M3 负责。
 * 样式与输入框弹层、上下文用量气泡同口径：卡片圆角 + surface 底 + 阴影档 + 1dp 描边。
 */
@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    leadingIconSlot: Boolean = true,
    itemMinHeight: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val t = LocalUIDensityTokens.current
    // 玻璃档：菜单底色交给半透明玻璃色 + 纵向渐变，边框换成配套的淡描边；
    // 弹层浮在内容之上，底下的页面会从半透明底色里透出来，形成磨砂菜单。
    val glass = LocalSurfaceGlassStyle.current
    val glassSurface = MaterialTheme.semanticColors.surfaceGlass
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = if (glass) {
            modifier.background(
                Brush.verticalGradient(
                    listOf(
                        glassSurface.copy(alpha = (glassSurface.alpha * 0.92f).coerceAtLeast(0.55f)),
                        glassSurface
                    )
                )
            )
        } else {
            modifier
        },
        offset = offset,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true),
        shape = RoundedCornerShape(t.cardCorner),
        containerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = if (glass) t.elevationSm else t.elevationMd,
        border = BorderStroke(
            t.scale(1),
            if (glass) MaterialTheme.semanticColors.surfaceGlassBorder
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        CompositionLocalProvider(
            LocalMenuItemLeadingSlot provides leadingIconSlot,
            LocalMenuItemMinHeight provides itemMinHeight
        ) {
            content()
        }
    }
}

/** 菜单项：单行文字，带可选前置图标与尾部内容。 */
@Composable
fun AppMenuItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    trailing: @Composable (() -> Unit)? = null,
    checked: Boolean? = null,
    enabled: Boolean = true,
    textColor: Color = Color.Unspecified
) {
    AppMenuItem(
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        iconTint = iconTint,
        trailing = trailing,
        checked = checked,
        enabled = enabled,
        textColor = textColor
    ) {
        Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 菜单项：内容由调用方提供，用于需要富文本或自定义排版的条目。 */
@Composable
fun AppMenuItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    trailing: @Composable (() -> Unit)? = null,
    checked: Boolean? = null,
    enabled: Boolean = true,
    textColor: Color = Color.Unspecified,
    text: @Composable () -> Unit
) {
    val t = LocalUIDensityTokens.current
    val hasLeadingSlot = LocalMenuItemLeadingSlot.current
    val itemMinHeight = LocalMenuItemMinHeight.current
    val resolvedIconTint = if (iconTint == Color.Unspecified) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        iconTint
    }
    val resolvedTextColor = if (textColor == Color.Unspecified) {
        MaterialTheme.colorScheme.onSurface
    } else {
        textColor
    }
    val contentColor = if (enabled) resolvedTextColor else resolvedTextColor.copy(alpha = 0.38f)
    // 选中态对勾统一走 token 尺寸；未传 checked 时才用调用方的 trailing 槽。
    val resolvedTrailing: (@Composable () -> Unit)? = if (checked != null) {
        if (checked) {
            {
                Icon(
                    imageVector = FeatherIcons.Check,
                    contentDescription = null,
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.size(t.iconSm)
                )
            }
        } else {
            null
        }
    } else {
        trailing
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            // 与 M3 菜单项同口径的宽度上下限：短菜单不至于窄成一条，长插件/模型名不撑满屏。
            .widthIn(min = t.scale(112), max = t.scale(280))
            .semantics { if (checked != null) this.selected = checked }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = itemMinHeight ?: t.touchTarget)
            .padding(horizontal = t.scale(12), vertical = t.scale(8)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(t.sm)
    ) {
        if (hasLeadingSlot) {
            Box(modifier = Modifier.width(t.iconMd), contentAlignment = Alignment.Center) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (enabled) resolvedIconTint else resolvedIconTint.copy(alpha = 0.38f),
                        modifier = Modifier.size(t.iconMd)
                    )
                }
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            ProvideTextStyle(value = MaterialTheme.typography.labelLarge) {
                CompositionLocalProvider(LocalContentColor provides contentColor) {
                    text()
                }
            }
        }
        if (resolvedTrailing != null) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                resolvedTrailing()
            }
        }
    }
}

/** 菜单分组分隔线：统一描边色与上下留白。 */
@Composable
fun AppMenuDivider(modifier: Modifier = Modifier) {
    val t = LocalUIDensityTokens.current
    HorizontalDivider(
        modifier = modifier.padding(vertical = t.xs),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}