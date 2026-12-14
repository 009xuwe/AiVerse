package com.aiverse.feature.settings.presentation.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import com.aiverse.core.ui.ChevronRotationStyle
import com.aiverse.core.ui.ExpandableChevronIcon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiverse.R
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.theme.LocalIconColorful
import com.aiverse.core.theme.LocalSurfaceGlassStyle
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.glassOr
import com.aiverse.core.theme.glassBorderOr
import compose.icons.FeatherIcons
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.Search

/**
 * 设置页分组组件：浅灰背景 + 白色分组圆角卡片 + 组内缩进分隔线 + 黑色线条图标。
 *
 * 用法：
 * ```
 * SettingsGroupHeader("分组标题")
 * SettingsGroup {
 *     SettingsRow(icon, title, onClick = { ... })
 *     SettingsDivider()
 *     SettingsRow(icon, title, trailing = { AppSwitch(...) })
 * }
 * ```
 */

/** 当前是否浅色模式（据此切换浅灰/主题深色配色）。 */
@Composable
internal fun settingsLightMode(): Boolean =
    MaterialTheme.colorScheme.background.luminance() > 0.5f

/** 可折叠分组标题：点击展开/收起，右侧 chevron 指示状态。与工具授权页的分组一致。 */
@Composable
internal fun CollapsibleGroupHeader(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    /** 标题右侧、折叠箭头左侧的可选内容（如余额）。 */
    trailing: (@Composable () -> Unit)? = null
) {
    val t = LocalUIDensityTokens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(t.chipShape)
            .clickable(onClick = onToggle)
            .padding(start = t.md, end = t.sm, top = t.sm, bottom = t.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            trailing()
            Spacer(Modifier.width(t.xs))
        }
        ExpandableChevronIcon(
            expanded = expanded,
            style = ChevronRotationStyle.RIGHT_DOWN,
            size = 16.dp,
            tint = MaterialTheme.semanticColors.subtleText
        )
    }
}

/**
 * 设置页当前是否铺了自定义背景图。铺图时玻璃档卡片退成半透明，底图才能透出来；
 * 未铺图时保持原来的不透明卡片，观感与旧版完全一致。
 */
internal val LocalSettingsBackdropActive = compositionLocalOf { false }

/**
 * 设置页卡片的底色。
 *
 * 只有「开了背景图 + 玻璃档」才让卡片半透明透出底图：玻璃主题本来就是磨砂语义，
 * 半透明卡片和它的观感一致。非玻璃档（默认 HyperOS 等）页面铺的是**未模糊**的原图，
 * 卡片再半透明就会把原图细节透进卡片四周内边距，看起来像「一层透明的内边距」，
 * 故非玻璃档一律保持实色卡片，底图只在卡片之间与页边距露出来（issue #655）。
 */
@Composable
private fun settingsCardColor(): Color {
    val semantic = MaterialTheme.semanticColors
    return if (LocalSettingsBackdropActive.current && LocalSurfaceGlassStyle.current) {
        semantic.cardSurface.copy(alpha = 0.86f)
    } else {
        glassOr(semantic.surfaceGlass, semantic.cardSurface)
    }
}

/** 设置页背景：统一使用语义定义的 pageBackground。 */
@Composable
internal fun settingsPageBackground(): Color =
    MaterialTheme.semanticColors.pageBackground

/** 分组小标题：卡片上方灰色小字，左对齐。 */
@Composable
internal fun SettingsGroupHeader(text: String) {
    val t = LocalUIDensityTokens.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
        fontWeight = FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = t.md, top = t.lg, bottom = t.sm)
    )
}

/** 白色/深色分组圆角卡片容器：内部按行排布，行间用 [SettingsDivider] 分隔。
 *  磨砂铺开：背景改为半透明玻璃表面色 + 1dp 玻璃描边 + 轻阴影，圆角统一读密度 token。
 *  浅色玻璃例外：描边已降为柔和浅色发丝线，若再叠阴影会与描边形成「两层框」（issue #106），
 *  故浅色玻璃下去掉阴影只留一层边；深色玻璃与非玻璃档仍用 [UIDensityTokens.elevationSm] 不变。 */
@Composable
internal fun SettingsGroup(
    modifier: Modifier = Modifier,
    // null 沿用默认规则（浅色玻璃 0，其余 elevationSm）；展示型内容可显式传 0 去掉阴影（#571）。
    elevation: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val t = LocalUIDensityTokens.current
    val semantic = MaterialTheme.semanticColors
    val dark = isSystemInDarkTheme()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = t.cardShape,
        color = settingsCardColor(),
        border = BorderStroke(1.dp, glassBorderOr(semantic.surfaceGlassBorder)),
        shadowElevation = elevation ?: if (LocalSurfaceGlassStyle.current && !dark) {
            0.dp
        } else {
            t.elevationSm
        }
    ) {
        Column(content = content)
    }
}

/**
 * [SettingsGroup] 的 LazyColumn 版：每行一张独立的四角圆角卡片，行间距由调用方 LazyColumn 的
 * verticalArrangement 控制。
 *
 * 技能 / 子代理这类列表条目数不可控（项目里可能有上百个），必须走 LazyColumn 逐项虚拟化，
 * 只组合可见行；原先靠首项圆上角、末项圆下角拼成一整张卡片，配合行间距后中间行是直角、
 * 还会在行间多出一条分隔线，故改为逐行四角圆角、去掉行内分隔线。
 * 磨砂铺开：背景为半透明玻璃表面色 + 每行一圈 1dp 描边，描边随行圆角闭合。
 * 保守取舍：不逐项加阴影（LazyColumn 分段卡片阴影会与相邻卡片叠加、绘制成本高）。
 */
@Composable
internal fun LazyGroupItem(
    modifier: Modifier = Modifier,
    elevation: Dp = 0.dp,
    containerColor: Color? = null,
    content: @Composable () -> Unit
) {
    val t = LocalUIDensityTokens.current
    val shape = RoundedCornerShape(t.cardCorner)
    // 玻璃档给半透明玻璃描边；非玻璃档不能再返回透明色，否则独立卡片只剩背景色、
    // 行与行之间又没有阴影，整列看起来像没画完的平色块，这里退到 subtleBorder（浅 #E5E5EA / 深 #2A3F56）。
    val borderColor = if (LocalSurfaceGlassStyle.current) {
        MaterialTheme.semanticColors.surfaceGlassBorder
    } else {
        MaterialTheme.semanticColors.subtleBorder
    }
    val borderWidth = t.scale(1)
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 抬起时的阴影（拖拽排序）画在最外层，再依次描边、裁圆角、铺底色。
            // clip=false：shadow 默认会在 elevation>0 时裁掉后续内容，描边有一半在边界外侧会被切掉。
            .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false) else Modifier)
            // 描边先画整圈，再 clip 出圆角背景；行圆角闭合，不再是首尾拼边框。
            .border(borderWidth, borderColor, shape)
            .clip(shape)
            .background(
                containerColor ?: settingsCardColor()
            )
    ) {
        content()
    }
}

/**
 * HyperOS 风格彩色图标取色表：同一图标在所有页面用同一个色，不随主题预设漂移。
 */
private val SettingsIconTints: Map<String, Color> = mapOf(
    "Cloud" to Color(0xFF3482FF),
    "Server" to Color(0xFF00A3A3),
    "HardDrive" to Color(0xFF00A3A3),
    "Wifi" to Color(0xFF00A3A3),
    "Cpu" to Color(0xFF3482FF),
    "Sliders" to Color(0xFF3482FF),
    "Settings" to Color(0xFF3482FF),
    "Layers" to Color(0xFF3482FF),
    "Book" to Color(0xFFFF8A00),
    "BookOpen" to Color(0xFFFF8A00),
    "FileText" to Color(0xFF5B8DEF),
    "Database" to Color(0xFF5B8DEF),
    "MessageSquare" to Color(0xFF00C2A8),
    "Users" to Color(0xFFFF8A00),
    "Shield" to Color(0xFF00B34A),
    "Lock" to Color(0xFF00B34A),
    "Globe" to Color(0xFF3482FF),
    "Terminal" to Color(0xFF00B34A),
    "Zap" to Color(0xFFFFB020),
    "Moon" to Color(0xFF6B5BD6),
    "Image" to Color(0xFFFF8A00),
    "Download" to Color(0xFF3482FF),
    "BarChart2" to Color(0xFF3482FF),
    "PieChart" to Color(0xFF3482FF),
    "Edit2" to Color(0xFF3482FF),
    "Trash2" to Color(0xFFE54545),
    "Info" to Color(0xFF3482FF),
    "RefreshCw" to Color(0xFF8A8A8E),
    "RotateCcw" to Color(0xFF8A8A8E),
    "Save" to Color(0xFF3482FF),
    "Box" to Color(0xFF8B5CF6),
    "GitBranch" to Color(0xFFFF8A00),
    "Brain" to Color(0xFF6B5BD6)
)

/** 按图标名取色，未登记的图标统一用主色蓝。 */
internal fun settingsIconTint(icon: ImageVector): Color =
    SettingsIconTints[icon.name.substringAfterLast('.')] ?: Color(0xFF3482FF)

/**
 * 分组内单行：左侧线条图标 + 标题，右侧可选尾随组件（右箭头/开关/值）。
 *
 * @param icon 左侧图标，null 则标题与无图标行对齐。
 * @param trailing 右侧尾随内容（如 [com.aiverse.core.ui.AppSwitch]、chevron）。
 * @param onClick null 表示无点击行为（如开关行）；非 null 时行尾自动显示右箭头。
 * @param showEndChevron 可点击时是否在行尾自动补静态右箭头。行自带展开/收起箭头（见
 *   [com.aiverse.core.ui.ExpandableChevronIcon]）时传 false，避免与自动右箭头叠成双箭头（issue #191）。
 */
@Composable
internal fun SettingsRow(
    icon: ImageVector? = null,
    title: String,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
    showEndChevron: Boolean = true,
    modifier: Modifier = Modifier,
    /** 自定义左侧内容（如带底色的头像）；给出时优先于 [icon]，缩进与图标行一致。 */
    leading: (@Composable () -> Unit)? = null
) {
    val t = LocalUIDensityTokens.current
    val baseModifier = modifier
        .fillMaxWidth()
        .let { if (onClick != null && enabled) it.clickable { onClick() } else it }
        .padding(horizontal = t.lg, vertical = t.scale(11))
    Row(
        modifier = baseModifier.alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(t.md))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (LocalIconColorful.current) settingsIconTint(icon) else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(t.iconSm)
            )
            Spacer(Modifier.width(t.md))
        }
        Column(modifier = Modifier.weight(1f)) {
            // 标题保持单行：右侧值（模型名等）较长时会压缩左侧宽度，
            // 不限行会被挤成两行（issue #78），超长时用省略号让位。
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                // 副标题放宽到两行（issue #166）：说明文字常被单行截断、也看不到全文；
                // 超过两行仍省略号收尾，避免个别极长文案把行撑得过高。
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing?.invoke(this)
        if (onClick != null && enabled && showEndChevron) {
            Spacer(Modifier.width(t.xs))
            Icon(
                imageVector = FeatherIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.semanticColors.subtleText,
                modifier = Modifier.size(t.iconMd)
            )
        }
    }
}

/** 分组内行间分隔线：左右两端均缩进对齐行内容，末行不显示。 */
@Composable
internal fun SettingsDivider() {
    val t = LocalUIDensityTokens.current
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = t.lg),
        thickness = 0.5.dp,
        color = MaterialTheme.semanticColors.subtleBorder
    )
}

/** iOS 风格搜索框：浅灰胶囊背景、无边框，与设置页分组风格一致。
 *  [trailing] 为可选尾部控件（如清除按钮）。 */
@Composable
internal fun ModelSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val isLight = settingsLightMode()
    val t = LocalUIDensityTokens.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(t.rPill),
        color = MaterialTheme.semanticColors.capsuleSurface
    ) {
        Row(
            // 行高固定：尾部控件（清除按钮的 IconButton 自带 48dp 最小触摸目标）比正文行高更高，
            // 若由内容撑高，有无尾部控件时高度不一致，输入后整条搜索框会突然变高。
            modifier = Modifier
                .heightIn(min = t.scale(40))
                .padding(horizontal = t.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                FeatherIcons.Search,
                contentDescription = null,
                tint = MaterialTheme.semanticColors.subtleText,
                modifier = Modifier.size(t.iconMd)
            )
            Spacer(Modifier.width(t.sm))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.semanticColors.subtleText,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    singleLine = true,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            trailing?.invoke()
        }
    }
}
