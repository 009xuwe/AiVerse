package com.aiverse.feature.agent.presentation.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.aiverse.feature.agent.domain.command.SlashNavTarget
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import com.aiverse.core.theme.Radius
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiverse.R
import com.aiverse.core.theme.pluginTopBarBackground
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.tts.LocalTtsController
import com.aiverse.core.util.FileLogger
import com.aiverse.core.ui.expandEnter
import com.aiverse.core.ui.expandExit
import com.aiverse.core.ui.ImageViewerHost
import com.aiverse.core.ui.appImageLoader
import com.aiverse.core.ui.LocalImageViewer
import com.aiverse.core.ui.LocalMediaViewer
import com.aiverse.core.ui.MediaPlayerHost
import com.aiverse.core.ui.PdfViewerHost
import com.aiverse.core.ui.isPdfFile
import com.aiverse.core.ui.pdfViewerRequest
import com.aiverse.core.ui.pdfFileResolver
import com.aiverse.core.ui.rememberMediaViewerState
import com.aiverse.core.ui.rememberPdfViewerState
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.core.ui.AppTextField
import com.aiverse.core.ui.appTextFieldColors
import com.aiverse.core.ui.PressableSurface
import com.aiverse.core.ui.readableContentMaxWidth
import com.aiverse.core.ui.rememberImageViewerState
import com.aiverse.core.ui.rememberViewerDecodeSpec
import com.aiverse.feature.agent.domain.permission.ToolPermissionPolicyEngine
import com.aiverse.feature.agent.domain.tool.question.QuestionResolution
import com.aiverse.feature.agent.domain.tool.question.UserQuestionAnswer
import com.aiverse.feature.agent.domain.tool.picker.PickerAnswer
import com.aiverse.feature.agent.domain.container.ContainerProfile
import com.aiverse.feature.agent.domain.container.RootfsSource
import com.aiverse.feature.agent.presentation.AgentUIMessage
import com.aiverse.feature.agent.presentation.AgentUIState
import com.aiverse.feature.agent.presentation.AIAgentViewModel
import com.aiverse.feature.agent.presentation.AgentAttachment
import com.aiverse.feature.agent.presentation.MessageRole
import com.aiverse.feature.agent.presentation.OptimizeEvent
import com.aiverse.feature.agent.presentation.QueuedRequest
import com.aiverse.feature.agent.presentation.hasVisibleContent
import com.aiverse.feature.agent.presentation.StreamingAssistantMessage
import com.aiverse.feature.agent.presentation.component.LocalChatFileAccess
import com.aiverse.feature.agent.domain.model.Role
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import com.aiverse.feature.agent.presentation.RoleSwitcherViewModel
import com.aiverse.feature.agent.domain.model.InstalledApp
import com.aiverse.feature.onboarding.domain.OnboardingStep
import com.aiverse.feature.onboarding.presentation.onboardingTarget
import com.aiverse.feature.settings.presentation.SettingsViewModel
import com.aiverse.feature.settings.domain.model.DashboardContext
import com.aiverse.feature.plugins.domain.PluginUiSlots
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.domain.newmodel.PluginUiEntry
import com.aiverse.feature.plugins.presentation.PluginActionConfirmDialog
import com.aiverse.feature.plugins.presentation.PluginChatPageHost
import com.aiverse.feature.plugins.presentation.PluginEntryContext
import com.aiverse.feature.plugins.presentation.PluginPageShell
import com.aiverse.feature.plugins.presentation.PluginTipBanner
import com.aiverse.feature.plugins.presentation.PluginsViewModel
import com.aiverse.feature.plugins.presentation.chatSlotEntries
import com.aiverse.feature.plugins.presentation.currentLanguageTag
import com.aiverse.feature.settings.domain.model.ProviderDashboardState
import com.aiverse.feature.settings.domain.model.modelMetadataKey
import com.aiverse.feature.workspace.domain.WorkspacePathMapper
import com.aiverse.feature.workspace.presentation.WorkspaceViewModel
import compose.icons.FeatherIcons
import compose.icons.feathericons.ArrowDown
import compose.icons.feathericons.Code
import compose.icons.feathericons.Download
import compose.icons.feathericons.MessageCircle
import compose.icons.feathericons.Search
import compose.icons.feathericons.X
import compose.icons.feathericons.User
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch


/**
 * 流式尾巴的三种状态，用于 [when] 分支分发。
 *
 * 早先用 [androidx.compose.animation.Crossfade] 做淡入，但 Crossfade 按 targetState
 * 缓存 content 子组合——流式期间 targetState 一直不变，文本增长时不会重新调用 content，
 * 导致 [StreamingBubble] 收不到后续文本、停在首句。故改用枚举 + 直接 [when] 分发。
 */
private enum class TailKind { THINKING, STREAMING, QUEUED, COMPACTING, RETRYING, KEY_SWITCHED, NONE }

internal fun shouldShowToolPreparation(
    preparingTool: String?,
    isBusy: Boolean,
    isCompacting: Boolean,
    awaitingUserInput: Boolean,
): Boolean = preparingTool != null && isBusy && !isCompacting && !awaitingUserInput

/** 内容底部驱动校准的容差（px）：最后内容底部超出安全区超过该值才向下校准，避免亚像素抖动。 */
private const val AUTO_SCROLL_TOLERANCE_PX = 2

/** AI 收工后继续逐帧校准的时长（ms）：md 异步解析仍可能改高度，不能一停就收手。 */
private const val CALIBRATE_TAIL_MS = 1_200L

/** 滚动到底部按钮直径（dp 基准，经 UIDensity 档缩放后使用）。 */
private const val SCROLL_TO_BOTTOM_BTN_SIZE_DP = 34

/** 附件读取失败的日志标签：详细原因只进日志，界面仍给普通错误文案。 */
private const val ATTACHMENT_LOG_TAG = "AIChatPanelAttachment"

/** 滚动到底部按钮内图标的边长（dp 基准，经 UIDensity 档缩放后使用）。 */
private const val SCROLL_TO_BOTTOM_ICON_SIZE_DP = 20

/** 滚动到底部按钮描边宽度（dp 基准，经 UIDensity 档缩放后使用）。 */
private const val SCROLL_TO_BOTTOM_BORDER_DP = 1

/**
 * 会话流末尾恒久挂载的固定尾部 item 的 key。它们与 itemsIndexed(chatItems)、
 * 以及活动尾部 __active__:<tailKind> 一起构成 LazyColumn 的全部 item。
 *
 * 这些 key 同时用于 item(key = …) 与总数校验，新增尾部面板只加这里的常量即可，
 * 不会再出现「列表多了一项、计数没跟上」的回归（#649：加入 __picker__ 后回底按钮失效）。
 */
private const val TRAILING_KEY_ERROR = "__error_trailing__"
private const val TRAILING_KEY_PERMISSION = "__permission__"
private const val TRAILING_KEY_QUESTION = "__question__"
private const val TRAILING_KEY_PICKER = "__picker__"
private const val TRAILING_KEY_PLAN = "__plan__"

/** 活动尾部（按当前 tailKind 变化的那个 item）的 key 前缀。 */
private const val TRAILING_KEY_ACTIVE_PREFIX = "__active__:"

private val TRAILING_FIXED_KEYS = listOf(
    TRAILING_KEY_ERROR,
    TRAILING_KEY_PERMISSION,
    TRAILING_KEY_QUESTION,
    TRAILING_KEY_PICKER,
    TRAILING_KEY_PLAN
)

/**
 * LazyColumn 里 chatItems 之后的 item 总数（固定尾部 + 活动尾部）。
 * 回底按钮的门槛判定据此校验 totalItemsCount；由上面两张表推导，不再手写数字。
 */
private val TRAILING_ITEM_COUNT = TRAILING_FIXED_KEYS.size + 1

/** 连续新消息的入场错开间隔（ms）与总上限：一次插入很多卡片时不能让最后一张等好几秒。 */
private const val MESSAGE_ENTRY_STAGGER_MS = 90L
private const val MESSAGE_ENTRY_MAX_STAGGER_MS = 360L

/** 消息未就绪时延迟多久才显示加载提示（ms）：本地读库很快，立即显示反而闪。 */
private const val MESSAGES_LOADING_HINT_DELAY_MS = 220L

/**
 * 长消息拆块渲染：
 *
 * 超长助手正文（长文档复述）如果塞成单条 LazyColumn item，撑到几屏深时手势命中区
 * 会在列表可见区之外，深处表格的横滑/长按复制/点击全部失效（原版深处交互失效的根因）。
 * 限高+内滚的单窗口方案又会让窗口与列表世界之间出现「接不上、独立一块」的断接。
 *
 * 拆块的思路是：分裂成多条「有界高度」的列表 item，每条都是普通气泡（思考只在首块、
 * 操作行只在末块、相邻块零间距无缝衔接），列表单一滚动轴——世界上下完全接通、深处
 * 交互（表 8+ 横滑/复制/点击）因每条 item 高度有界而全部恢复。
 *
 * 若正文长度不超过阈值，不拆块，与普通消息完全一致。
 *
 * internal（而非 private）是为了让 [buildChatItems] 的用例能断言渲染项，见 ToolGroupExpansionTest。
 */
internal data class ChatRenderItem(
    val message: AgentUIMessage,
    val key: String,
    val contentType: String,
    val slice: String? = null,
    val isChunkHeader: Boolean = true,
    val isChunkFooter: Boolean = true,
    /**
     * 非空表示这是一条「连续工具调用」分组头 item。成员各自仍是独立 item（仅在该组展开时生成），
     * 因此无论展开与否，任何一条 item 的高度都有界——这是深处交互（表格横滑、长按复制）不失效的前提。
     */
    val toolGroup: List<AgentUIMessage>? = null,
    /** 分组当前是否展开（已含用户手动覆盖的结果）。 */
    val groupExpanded: Boolean = true,
    /** 非空 = 整轮折叠头 item（「执行中 / 已完成 Xs」）。 */
    val turnHeader: TurnHeaderState? = null,
    /** 轮头携带的过程项（思考 / 工具分组 / 中间正文），随后转换为独立列表项。 */
    val turnProcess: List<ChatRenderItem> = emptyList(),
    /** 是否渲染消息自带的思考块；结果块把思考抽为过程项后传 false。 */
    val reasoningVisible: Boolean = true,
    val groupMember: Boolean = false,
)

/** 消息条数超过此值后，渲染项列表改在后台线程重建。 */
internal fun reconcileStreamingAssistants(
    previous: List<StreamingAssistantMessage>,
    current: StreamingAssistantMessage?,
    renderedMessages: List<AgentUIMessage>,
    sessionId: String?,
): List<StreamingAssistantMessage> {
    if (current == null || current.sessionId != sessionId) return emptyList()
    val renderedIds = renderedMessages.mapTo(HashSet()) { it.id }
    val pending = previous.filter {
        it.sessionId == sessionId && it.messageId !in renderedIds
    }.associateTo(LinkedHashMap()) {
        it.messageId to if (it.messageId == current.messageId) it else it.copy(settled = true)
    }
    if (current.messageId !in renderedIds) pending[current.messageId] = current
    return pending.values.toList()
}

internal fun canAcknowledgeStreamingAssistant(
    current: StreamingAssistantMessage?,
    previous: List<StreamingAssistantMessage>,
    renderedMessages: List<AgentUIMessage>,
    sessionId: String?,
    messagesReady: Boolean,
): Boolean {
    if (!messagesReady || current == null || current.sessionId != sessionId ||
        !current.settled || !current.persisted) return false
    val renderedIds = renderedMessages.mapTo(HashSet()) { it.id }
    if (previous.any { it.sessionId == sessionId && it.messageId != current.messageId && it.messageId !in renderedIds }) {
        return false
    }
    return current.messageId in renderedIds ||
        (!current.content.hasVisibleContent() && !current.reasoning.hasVisibleContent())
}

private const val ASYNC_CHAT_ITEMS_THRESHOLD = 120

private class AsyncChatItems(val sessionId: String?, val items: List<ChatRenderItem>)

/** 工具调用分组头 item 的 contentType。 */
private const val TOOL_GROUP_CONTENT_TYPE = "tool-group"

/** 整轮折叠头 item 的 contentType。 */
private const val TURN_HEADER_CONTENT_TYPE = "turn-header"

/** 整轮展开时，被抽为独立过程项的「轮末助手思考」的 contentType。 */
private const val REASONING_CONTENT_TYPE = "reasoning"

/**
 * 回滚冲突提示里最多列出几个文件路径。Toast 空间有限，超出部分折叠成「另有 N 个」，
 * 完整清单仍可从日志查看。
 */
private const val MAX_REWIND_CONFLICT_LINES = 3

/** 轮首用户消息 id → 整轮折叠的持久化 key（与 ViewModel.turnExpansionOverrides 同口径）。 */
internal fun turnKeyOf(firstMessageId: String): String = "turn:$firstMessageId"

/**
 * 被窗口截断、找不到轮首的那一截过程（见 [buildChatItems]）的折叠头 key。
 *
 * 取块尾消息 id 而非块首：窗口继续向前补加载时新消息插在块首，块尾不变、key 保持稳定。
 */
internal fun leadingHeadKey(lastMessage: AgentUIMessage): String = "turn:head:${lastMessage.id}"

/**
 * 整轮任务折叠头 item 的渲染状态。非空即表示这是一条「执行中 / 已完成」头行。
 *
 * [endMessageId] 是轮末助手消息 id，据此查本轮耗时（见 [computeTaskDurations]，口径一致）。
 */
internal data class TurnHeaderState(
    val key: String,
    val endMessageId: String?,
    /** 该轮是否仍在执行（末轮且 agent 忙）。 */
    val running: Boolean,
    /** 展开态（已含用户手动覆盖的结果）。 */
    val expanded: Boolean,
)

/**
 * 分组展开时成员行的左缩进：分组头与成员行行首元素原本左右完全对齐（同一格 16dp 图标 + 同一间距），
 * 看不出从属关系；给成员整行缩进一级，分组头是父、成员行是子，层级一眼可辨。
 * 固定取 16dp（不用 [Spacing.lg]：紧凑密度下它只有 14dp，缩进会随屏幕形态忽大忽小）。
 */
private val ToolGroupMemberPadding = PaddingValues(start = 16.dp)

/**
 * 该消息是否参与「连续工具调用」分组。
 *
 * 上下文压缩失败/摘要、后台通知这些 TOOL 消息各有专用渲染分支（见 [AgentMessageItem] 的早退），
 * 混进分组会被当成普通工具行，故一并排除；普通消息（用户/助手）天然打断分组。
 *
 * **带附件的工具（`sendFile` / `generateImage` / `editImage`）也不分组**：它们产出的文件行就是结果本身，
 * 折进「N 次工具调用」后随分组默认收起，等于把发来的文件藏起来；留作顶层 item 才常显。
 */
private fun AgentUIMessage.isGroupableTool(): Boolean =
    role == MessageRole.TOOL && !isCompactionFailure && !isContextSummary &&
        !isCompactionMarker && !isBackgroundNotification && attachments.isEmpty()

/** 分组标识：取组内首条消息 id，保证一批工具调用在追加过程中 item key 稳定（不会重建导致视口跳动）。 */
private fun toolGroupKey(first: AgentUIMessage): String = "toolgroup:${first.id}"

/**
 * 该助手消息是否会渲染出「气泡下方的元信息行」——即能不能承接那排「复制 / 更多」按钮。
 *
 * 压缩标记、上下文摘要、压缩失败、后台通知条在 [AgentMessageItem] 里各有专用渲染分支并提前
 * return，不产生这一行；纯思考无正文的助手消息同理（没有正文可复制）。把「最新一条」的按钮
 * 挂到它们身上，整段会话就一个按钮都不剩。
 */
private fun AgentUIMessage.rendersActionRow(): Boolean =
    role == MessageRole.ASSISTANT &&
        !isCompactionMarker && !isContextSummary && !isCompactionFailure && !isBackgroundNotification &&
        resultCard == null &&
        (content.hasVisibleContent() || attachments.isNotEmpty())

/**
 * 单条消息（非工具分组）在一次渲染中占据的 item：
 * 超长助手正文拆成多条有界 chunk，其余消息 1:1。
 */
private fun messageRenderItems(message: AgentUIMessage): List<ChatRenderItem> {
    val canSplit = message.role == MessageRole.ASSISTANT &&
        !message.isCompactionMarker &&
        !message.isContextSummary &&
        !message.isCompactionFailure &&
        !message.isBackgroundNotification &&
        message.resultCard == null &&
        message.content.length > CHUNK_SPLIT_THRESHOLD_CHARS
    if (!canSplit) {
        return listOf(
            ChatRenderItem(message = message, key = message.id, contentType = message.role.name)
        )
    }
    val slices = splitLongContent(message.content)
    if (slices.size <= 1) {
        // 只拆出一块（如无空行的超长单段）：等同普通消息。
        return listOf(
            ChatRenderItem(message = message, key = message.id, contentType = message.role.name)
        )
    }
    return slices.mapIndexed { idx, slice ->
        ChatRenderItem(
            message = message,
            key = "${message.id}#chunk$idx",
            contentType = "assistant-chunk",
            slice = slice,
            isChunkHeader = idx == 0,
            isChunkFooter = idx == slices.lastIndex,
        )
    }
}

internal fun findChatMessageIndex(items: List<ChatRenderItem>, messageId: String): Int =
    items.indexOfFirst { it.key == messageId }.takeIf { it >= 0 }
        ?: items.indexOfFirst { it.message.id == messageId && it.contentType != REASONING_CONTENT_TYPE }

internal fun reconcileTurnKeys(
    messages: List<AgentUIMessage>,
    previousKeys: Map<String, String>,
    sessionId: String?,
): Map<String, String> = buildMap {
    val (leading, turns) = splitChatTurns(messages)
    if (leading.isNotEmpty()) {
        val key = leading.asReversed().firstNotNullOfOrNull { previousKeys[it.id] }
            ?: if (turns.isEmpty() && sessionId != null) {
                "turn:head:session:$sessionId"
            } else {
                leadingHeadKey(leading.last())
            }
        leading.forEach { put(it.id, key) }
    }
    for (turn in turns) {
        // 分页补齐轮首时，沿用已显示的半轮标识，保留展开选择与列表锚点。
        val key = previousKeys[turn.userMessage.id]
            ?: turn.messages.firstNotNullOfOrNull { previousKeys[it.id] }
            ?: turn.key
        put(turn.userMessage.id, key)
        turn.messages.forEach { put(it.id, key) }
    }
}

/**
 * 消息列表 → LazyColumn item 列表。
 *
 * 三件事：**整轮任务折叠**、长文拆块、**连续工具调用分组**。
 *
 * 先按「用户消息 → 下一个用户消息之前」切成轮（见 [splitChatTurns]）：每轮依次产出「用户消息 →
 * 轮头（携带过程项，仅当该轮有过程或正在运行）→ 常显项与结果」。过程项先归入轮头，展开时转换为
 * 独立列表项；只有带附件的工具常显（见 [isPersistentInTurn]），后台通知与压缩卡片属过程性提示、
 * 随过程折叠。
 * 结果 = 轮内最后一条有可见正文的普通助手消息（其思考抽为过程项）。
 *
 * 轮首之前剩下的散消息同样按「一轮过程」处理：消息按条数截断加载，窗口边界常切在某一轮中间，
 * 这一段缺的是轮首用户消息而不是折叠头——原样常显会在历史最前面摊开一整轮过程。它们补一个不带
 * 耗时的折叠头（key 见 [leadingHeadKey]），默认收起。
 *
 * 轮头展开态：没手动记录时「末轮且 agent 忙」默认展开、其余默认收起（[activeTurnKey]）；
 * 一旦用户在 [turnOverrides] 里点过，就以其选择为准，任务完成自动收起不会覆盖它。
 *
 * 工具调用分组仍**默认收起**，只认 [groupOverrides] 的手动选择。
 */
internal fun buildChatItems(
    messages: List<AgentUIMessage>,
    groupOverrides: Map<String, Boolean>,
    turnOverrides: Map<String, Boolean> = emptyMap(),
    activeTurnKey: String? = null,
    sessionId: String? = null,
    turnKeys: Map<String, String> = emptyMap(),
): List<ChatRenderItem> {
    val items = ArrayList<ChatRenderItem>(messages.size)
    val (leading, turns) = splitChatTurns(messages)
    if (leading.isNotEmpty()) {
        // 没有轮首时，分页窗口两端都可能随工具输出移动，只能用所属会话保持展开标识稳定。
        val headKey = turnKeys[leading.last().id] ?: if (turns.isEmpty() && sessionId != null) {
            "turn:head:session:$sessionId"
        } else {
            leadingHeadKey(leading.last())
        }
        // 这一截通常结尾就是上一轮的最终回复（窗口从某一轮中间切开）：它照旧常显，
        // 只有它的思考与更早的过程步骤折进折叠头，与完整轮次的呈现一致。
        val running = headKey == activeTurnKey
        val resultId = if (running) null else leading.last().takeIf { it.isResultCandidate() }?.id
        val process = buildTurnProcessItems(leading, resultId, groupOverrides)
        if (process.isNotEmpty()) {
            items += ChatRenderItem(
                message = leading.last(),
                key = "$headKey#header",
                contentType = TURN_HEADER_CONTENT_TYPE,
                turnHeader = TurnHeaderState(
                    key = headKey,
                    endMessageId = null,
                    running = running,
                    expanded = turnOverrides[headKey] ?: running,
                ),
                turnProcess = process,
            )
        }
        items += buildTurnPersistentItems(leading, resultId)
    }
    for (turn in turns) {
        items += messageRenderItems(turn.userMessage)
        val endAssistant = turn.messages.lastOrNull {
            it.role == MessageRole.ASSISTANT && !it.isSystemCardInTurn()
        }
        val stableTurnKey = turnKeys[turn.userMessage.id] ?: turn.key
        val running = stableTurnKey == activeTurnKey
        val resultId = if (running) null else turn.messages.lastOrNull { it.isResultCandidate() }?.id
        // 过程与常显项分开构建，展开时由主列表逐项组合。
        val process = buildTurnProcessItems(turn.messages, resultId, groupOverrides)
        val expanded = turnOverrides[stableTurnKey] ?: running
        if (process.isNotEmpty() || running) {
            items += ChatRenderItem(
                message = turn.userMessage,
                key = "$stableTurnKey#header",
                contentType = TURN_HEADER_CONTENT_TYPE,
                turnHeader = TurnHeaderState(
                    key = stableTurnKey,
                    endMessageId = endAssistant?.id,
                    running = running,
                    expanded = expanded,
                ),
                turnProcess = process,
            )
        }
        items += buildTurnPersistentItems(turn.messages, resultId)
    }
    return items
}

internal fun flattenChatProcesses(items: List<ChatRenderItem>): List<ChatRenderItem> = buildList {
    for (item in items) {
        if (item.turnHeader == null) {
            add(item)
            continue
        }
        add(item.copy(turnProcess = emptyList()))
        if (!item.turnHeader.expanded) continue
        for (child in item.turnProcess) {
            val group = child.toolGroup
            if (group == null) {
                add(child)
            } else {
                add(child)
                if (child.groupExpanded) {
                    group.forEach { member ->
                        add(ChatRenderItem(
                            message = member,
                            key = member.id,
                            contentType = member.role.name,
                            groupMember = true,
                        ))
                    }
                }
            }
        }
    }
}

/** 一轮任务：轮首用户消息 + 其后的全部消息（助手 / 工具 / 压缩卡片等）。 */
private class ChatTurn(
    val key: String,
    val userMessage: AgentUIMessage,
    val messages: List<AgentUIMessage>,
)

/**
 * 按「用户消息」切成轮。返回 (轮首之前的散消息, 轮列表)。
 *
 * 后台通知虽可能是 USER 角色，但它是系统注入的提示条而非用户输入，不作为轮起点（归入当前轮内容）。
 */
private fun splitChatTurns(messages: List<AgentUIMessage>): Pair<List<AgentUIMessage>, List<ChatTurn>> {
    val leading = ArrayList<AgentUIMessage>()
    val turns = ArrayList<ChatTurn>()
    var user: AgentUIMessage? = null
    var body: MutableList<AgentUIMessage>? = null
    for (message in messages) {
        if (message.role == MessageRole.USER && !message.isBackgroundNotification && !message.isCompactionMarker) {
            user?.let { turns += ChatTurn(turnKeyOf(it.id), it, body?.toList().orEmpty()) }
            user = message
            body = ArrayList()
        } else {
            if (body == null) leading += message else body.add(message)
        }
    }
    user?.let { turns += ChatTurn(turnKeyOf(it.id), it, body?.toList().orEmpty()) }
    return leading to turns
}

/**
 * 该消息在整轮折叠里是否「常显」——不参与过程折叠，无论轮展开与否都显示。
 *
 * 仅限带附件的工具（sendFile / generateImage / editImage 产出的文件行）与任务结果卡片：文件行就是结果本身，
 * 结果卡片是用户主动命令插入的内容，折进「N 次工具调用」或整轮折叠都等于把产出物藏起来。
 * 后台通知与压缩卡片是过程性提示，随过程一起折叠（见 [isSystemCardInTurn]）。
 */
private fun AgentUIMessage.isPersistentInTurn(): Boolean =
    resultCard != null || (role == MessageRole.TOOL && attachments.isNotEmpty())

/**
 * 系统卡片或命令卡片（后台通知条 / 压缩标记·摘要·失败 / 任务结果）：不得被选为
 * 轮「结果」或轮末耗时锚点——压缩摘要是 ASSISTANT 角色，不排除会顶掉真正的回复正文。
 */
private fun AgentUIMessage.isSystemCardInTurn(): Boolean =
    isCompactionMarker || isContextSummary || isCompactionFailure || isBackgroundNotification ||
        resultCard != null

/** 能否作为一轮的「结果」：最后一条有可见正文的普通助手消息（系统卡片不算，见 [isSystemCardInTurn]）。 */
private fun AgentUIMessage.isResultCandidate(): Boolean =
    role == MessageRole.ASSISTANT && !isSystemCardInTurn() && content.hasVisibleContent()

/**
 * 轮内「过程」项（保持原序）：思考、连续工具调用分组、中间助手正文、后台通知条与压缩卡片。
 * 挂在轮头 item 内一起展开。
 *
 * 结果消息的思考归过程（抽为一个 [REASONING_CONTENT_TYPE] 项）；带附件工具常显、
 * 不进过程，由 [buildTurnPersistentItems] 单独产出。
 */
private fun buildTurnProcessItems(
    messages: List<AgentUIMessage>,
    resultId: String?,
    groupOverrides: Map<String, Boolean>,
): List<ChatRenderItem> {
    val out = ArrayList<ChatRenderItem>(messages.size)
    var i = 0
    while (i < messages.size) {
        val message = messages[i]
        if (message.isGroupableTool()) {
            var j = i
            while (j < messages.size && messages[j].isGroupableTool()) j++
            val members = messages.subList(i, j).toList()
            // 只有一条工具时不折成「1 次工具调用」，直接当普通工具行显示。
            if (members.size == 1) {
                out += messageRenderItems(members.first())
            } else {
                val key = toolGroupKey(members.first())
                out += ChatRenderItem(
                    message = members.first(),
                    key = key,
                    contentType = TOOL_GROUP_CONTENT_TYPE,
                    toolGroup = members,
                    groupExpanded = groupOverrides[key]
                        ?: members.firstNotNullOfOrNull { groupOverrides[toolGroupKey(it)] }
                        ?: members.any { groupOverrides[it.id] == true },
                )
            }
            i = j
            continue
        }
        when {
            message.isPersistentInTurn() -> Unit
            message.id == resultId -> {
                if (!message.reasoning.isNullOrEmpty()) {
                    out += ChatRenderItem(
                        message = message,
                        key = "${message.id}#reasoning",
                        contentType = REASONING_CONTENT_TYPE,
                    )
                }
            }
            else -> out += messageRenderItems(message)
        }
        i++
    }
    return out
}

/** 轮内「常显」项（保持原序）：结果正文（拆块，不重复渲染思考）与带附件的工具行。 */
private fun buildTurnPersistentItems(
    messages: List<AgentUIMessage>,
    resultId: String?,
): List<ChatRenderItem> {
    val out = ArrayList<ChatRenderItem>()
    for (message in messages) {
        if (message.id == resultId) {
            messageRenderItems(message).forEach { out += it.copy(reasoningVisible = false) }
        } else if (message.isPersistentInTurn()) {
            out += messageRenderItems(message)
        }
    }
    return out
}

/** 超过该长度（字符）的助手正文拆成多条有界 chunk。 */
private const val CHUNK_SPLIT_THRESHOLD_CHARS = 2_000

/** 每条 chunk 的目标字符预算：正文按 markdown 块打包，单块超出预算（如巨大表格）时
 *  按行硬切兜底，保证任意 chunk 高度有界（≈0.5-0.7 屏）。 */
private const val CHUNK_BUDGET_CHARS = 1_200

/**
 * 长正文拆块：以行为单位识别三类 markdown 块——代码围栏（整段）、表格（连续 | 行，
 * 整表保持完整）、普通段落（以空行分隔），然后按字符预算贪心打包成 chunk。
 * 超预算的单块按行拆分为多个块，宁可打断表格也不让某条 item 无界长高。
 */
internal fun splitLongContent(text: String): List<String> {
    val lines = text.lines()
    val rawBlocks = ArrayList<String>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                val fence = if (trimmed.startsWith("```")) "```" else "~~~"
                val sb = StringBuilder(line)
                var j = i + 1
                while (j < lines.size && !lines[j].trimStart().startsWith(fence)) {
                    sb.append('\n').append(lines[j]); j++
                }
                if (j < lines.size) {
                    sb.append('\n').append(lines[j]); j++
                }
                rawBlocks.add(sb.toString()); i = j
            }
            line.isBlank() -> i++
            trimmed.startsWith("|") -> {
                val sb = StringBuilder(line)
                var j = i + 1
                while (j < lines.size && lines[j].isNotBlank() && lines[j].trimStart().startsWith("|")) {
                    sb.append('\n').append(lines[j]); j++
                }
                rawBlocks.add(sb.toString()); i = j
            }
            else -> {
                val sb = StringBuilder(line)
                var j = i + 1
                while (j < lines.size && lines[j].isNotBlank() &&
                    !lines[j].trimStart().startsWith("```") &&
                    !lines[j].trimStart().startsWith("~~~") &&
                    !lines[j].trimStart().startsWith("|")
                ) {
                    sb.append('\n').append(lines[j]); j++
                }
                rawBlocks.add(sb.toString()); i = j
            }
        }
    }
    if (rawBlocks.isEmpty()) return listOf(text)

    // 超预算单块（如巨型表格/巨型段落）按行切成预算内的小块，兜底保证有界。
    // 代码块（``` / ~~~）作为不可分割的语法单元必须保持完整，绝不能按行拆碎，
    // 否则围栏闭合被破坏，后续片段会退化为普通正文、丢失高亮与复制，HTML 更会被预处理器误清洗。
    val blocks = ArrayList<String>()
    for (block in rawBlocks) {
        val isCodeBlock = block.trimStart().let { it.startsWith("```") || it.startsWith("~~~") }
        if (block.length <= CHUNK_BUDGET_CHARS || isCodeBlock) {
            blocks.add(block)
        } else {
            val piece = StringBuilder()
            var weight = 0
            for (ln in block.lines()) {
                if (weight > 0 && weight + 1 + ln.length > CHUNK_BUDGET_CHARS) {
                    blocks.add(piece.toString()); piece.setLength(0); weight = 0
                }
                piece.append(ln).append('\n'); weight += ln.length + 1
            }
            if (piece.isNotBlank()) blocks.add(piece.toString())
        }
    }

    val chunks = ArrayList<String>()
    val cur = StringBuilder()
    var weight = 0
    for (block in blocks) {
        val w = block.length + 2
        if (weight > 0 && weight + w > CHUNK_BUDGET_CHARS) {
            chunks.add(cur.toString()); cur.setLength(0); weight = 0
        }
        // 块间必须留空行：丢空行会让 markdown 语义粘连（段落 + 紧跟 --- 会被解析成 setext 标题，段落被夸成标题字号）。
        if (weight > 0) cur.append('\n')
        cur.append(block).append('\n'); weight += w
    }
    if (cur.isNotBlank()) chunks.add(cur.toString())
    return chunks
}

/** 角色切换确认状态（issue #442）：目标角色已绑定且绑定工作区与当前不同，需用户决定是否一起切工作区。 */
private data class PendingRoleSwitch(
    val role: Role,
    val boundWorkspaceName: String,
    val boundWorkspaceLabel: String,
    val hasRunningSessions: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AIChatPanel(
    viewModel: AIAgentViewModel,
    onNavigateToTerminal: () -> Unit = {},
    onNavigateToGit: () -> Unit = {},
    onNavigateToBrowser: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    settingsViewModel: SettingsViewModel? = null,
    workspaceViewModel: WorkspaceViewModel? = null,
    onOpenDrawer: () -> Unit,
    /** 侧栏角色入口点击后递增；>0 时打开角色切换抽屉。 */
    openRoleSwitcherSignal: Int = 0,
    /** 侧栏角色入口信号已被消费，父层需复位，避免导航返回重组时把旧信号当成新请求自动弹层。 */
    onRoleSwitcherSignalConsumed: () -> Unit = {},
    showMenuButton: Boolean = true,
    /** 大屏右栏当前开的是终端 / Git 时，顶栏对应图标高亮。 */
    terminalActive: Boolean = false,
    gitActive: Boolean = false,
    browserActive: Boolean = false,
    currentFile: String? = null,
    selectedCode: String? = null,
    onboardingStep: OnboardingStep? = null,
    onSelectModelInOnboarding: (() -> Unit)? = null,
    onDismissModelSheetInOnboarding: (() -> Unit)? = null,
    /** 长按模型图标 → AI 供应商设置页。 */
    onOpenProviders: () -> Unit = {},
    /** 长按输入框联网搜索图标时打开搜索提供商设置页。 */
    onOpenSearchProviders: () -> Unit = {},
    /** MCP 图标 → MCP 服务器设置页。 */
    onOpenMcp: () -> Unit = {},
    /** /skills 命令 → 技能管理设置页。 */
    onOpenSkills: () -> Unit = {},
    /** 长按「优化输入」图标 → 默认模型配置页。 */
    onOpenOptimizeModelSettings: () -> Unit = {},
    /** 附件「应用内预览」：打开编辑器并直接进预览模式（容器路径）。 */
    onOpenInEditor: (String) -> Unit = {},
    /** 「管理角色」入口：跳设置页角色管理。 */
    onOpenRoles: () -> Unit = {},
    /** 待升级插件数量：>0 时在底部悬浮层展示「可更新」提示条。 */
    pluginUpdateCount: Int = 0,
    /** 提示条「去安装」→ 插件管理页。 */
    onOpenPlugins: () -> Unit = {},
    /** 提示条关闭：本次启动不再提示。 */
    onDismissPluginUpdate: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // 聊天页在前台才允许「发送至聊天」按光标插入，否则外部入口会退回末尾追加（#641）。
    DisposableEffect(viewModel) {
        viewModel.setChatInputMounted(true)
        onDispose { viewModel.setChatInputMounted(false) }
    }
    val agentState by viewModel.agentState.collectAsStateWithLifecycle()
    // Issue #55：失败错误作为消息流的一部分渲染，而非悬浮在输入框上方。
    // messageErrors 按失败回复的助手消息 id 关联；unattachedErrors 按会话关联（失败发生在任何助手内容产出前）。
    val messageErrors by viewModel.messageErrors.collectAsStateWithLifecycle()
    val unattachedErrors by viewModel.unattachedErrors.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val messages = messagesState.messages
    // Issue #122：当前会话中「⚡ 插入排队消息」的用户消息 id 集合。忙碌时跳过它们锚定当前轮，
    // 避免插入消息落库成为新轮首后把 activeTurnKey 从 AI 正在跑的轮迁移走（视觉假象）。
    val interjectedMessageIds by viewModel.interjectedMessageIds.collectAsStateWithLifecycle()
    // 消息导航浮窗的全量消息源：打开浮窗时一次性取全会话消息，不受聊天列表分页限制。
    val timelineMessages by viewModel.timelineMessages.collectAsStateWithLifecycle()
    val pendingScroll by viewModel.pendingScrollMessage.collectAsStateWithLifecycle()
    val highlightedMessageId by viewModel.highlightedMessageId.collectAsStateWithLifecycle()
    // 子代理卡片：状态与动作经 CompositionLocal 下发给 task 工具行，避免逐层透传。
    val subAgentCards by viewModel.subAgentCards.collectAsStateWithLifecycle()

    val currentSessionId by viewModel.currentSessionId.collectAsStateWithLifecycle()
    // 消息流常驻状态行（issue #43）：只取当前会话派发的子代理（按父会话 id 关联），按派发先后排序。
    // 与工具详情卡片复用同一份 [SubAgentCardState]，仅把状态提升到消息流一层常显。
    val currentSubAgentStates = remember(subAgentCards, currentSessionId) {
        subAgentCards.values
            .filter { it.parentSessionId != null && it.parentSessionId == currentSessionId }
            .sortedBy { it.startedAt }
    }
    val inputBarPrefs by viewModel.inputBarPrefs.collectAsStateWithLifecycle()
    val compactionThresholdPercent by viewModel.compactionThresholdPercent.collectAsStateWithLifecycle()
    val webSearchEnabled by viewModel.webSearchEnabled.collectAsStateWithLifecycle()
    // 工具卡片入场调度：只排本次浏览期间新追加到尾部的 TOOL 消息，逐个错开淡入。
    // 换会话时调度器重建，新会话的存量消息不入场。
    val entryScheduler = remember(currentSessionId) { MessageEntryScheduler() }
    val messageEntryDelays = remember(messages, entryScheduler) { entryScheduler.schedule(messages) }
    val currentSessionState by viewModel.currentSessionState.collectAsStateWithLifecycle()
    val currentSession = currentSessionState
    // 角色切换（issue #110）：顶栏入口 + 角色切换抽屉；不改 AIAgentViewModel 的 roleIdentity 接线。
    val roleSwitcherViewModel: RoleSwitcherViewModel =
        androidx.hilt.navigation.compose.hiltViewModel()
    val roleSheetRoles by roleSwitcherViewModel.sheetRoles.collectAsStateWithLifecycle()
    val sessionRoleId = currentSession?.roleId
    val currentRole = remember(roleSheetRoles, sessionRoleId) {
        roleSwitcherViewModel.resolveCurrentRole(sessionRoleId, roleSheetRoles)
    }
    var showRoleSwitcher by remember { mutableStateOf(false) }
    var pendingRoleSwitch by remember { mutableStateOf<PendingRoleSwitch?>(null) }
    val workspaces = workspaceViewModel?.workspaces?.collectAsStateWithLifecycle()?.value.orEmpty()
    // 侧栏底部角色入口（issue #271）通过信号复用同一个角色抽屉，避免两处各养一份弹层状态。
    LaunchedEffect(openRoleSwitcherSignal) {
        if (openRoleSwitcherSignal > 0) {
            showRoleSwitcher = true
            // 消费后立刻复位：否则离开会话页再返回时 remember 归零、信号仍 >0，会被误判为新请求。
            onRoleSwitcherSignalConsumed()
        }
    }
    val sessionTitle = currentSession?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat_new_session_btn)
    val sessionInputTokens = currentSession?.totalInputTokens ?: 0
    val sessionOutputTokens = currentSession?.totalOutputTokens ?: 0
    val sessionLastInputTokens = currentSession?.lastInputTokens ?: 0
    val contextUsages by viewModel.contextUsages.collectAsStateWithLifecycle()
    val messagesReady = messagesState.loaded && messagesState.sessionId == currentSessionId
    val runningTool by viewModel.runningTool.collectAsStateWithLifecycle()
    val isCompacting by viewModel.isCompacting.collectAsStateWithLifecycle()
    val retryState by viewModel.retryState.collectAsStateWithLifecycle()
    val requestQueueState by viewModel.requestQueueState.collectAsStateWithLifecycle()
    val keySwitchState by viewModel.keySwitchState.collectAsStateWithLifecycle()
    val streamingAssistant by viewModel.streamingAssistant.collectAsStateWithLifecycle()
    val preparingTool by viewModel.preparingTool.collectAsStateWithLifecycle()

    var retainedAssistants by remember(currentSessionId) {
        mutableStateOf<List<StreamingAssistantMessage>>(emptyList())
    }
    // 后台列表尚未提交时继续承载原响应，不能拿更新更早到达的数据库快照撤走流式内容。
    val streamingAssistants = remember(retainedAssistants, streamingAssistant, messages, currentSessionId) {
        reconcileStreamingAssistants(retainedAssistants, streamingAssistant, messages, currentSessionId)
    }
    SideEffect { retainedAssistants = streamingAssistants }
    LaunchedEffect(streamingAssistant, messages, currentSessionId, messagesReady, streamingAssistants) {
        val assistant = streamingAssistant
        if (assistant != null && canAcknowledgeStreamingAssistant(
                assistant, streamingAssistants, messages, currentSessionId, messagesReady
            )) {
            viewModel.acknowledgeRenderedAssistant(assistant.sessionId, assistant.messageId)
        }
    }
    val lastStreamingAssistant = streamingAssistants.lastOrNull()
    val displayStreamingText = lastStreamingAssistant?.content
    val displayStreamingReasoning = lastStreamingAssistant?.reasoning
    // 流式期间跟随最后一条流式助手；思考计时取自该条助手的思考起止（运行器维护）。
    val reasoningTiming = lastStreamingAssistant?.reasoningStartMs?.let { start ->
        start to lastStreamingAssistant.reasoningEndMs
    }
    val showStreaming = streamingAssistants.any { it.content.hasVisibleContent() }
    val showReasoning = streamingAssistants.any { it.reasoning.hasVisibleContent() }

    // 等待模型或工具执行时的状态文案：
    // 1. 若当前有正在执行的工具（runningTool）或模型正在准备的工具（preparingTool，工具名先到参数还在流式），
    //    直接说清在做什么（「正在读取文件」、「正在编辑文件」等，见 toolRunningLabelRes）；
    // 2. 否则（如等待模型首字吐出、纯思考间隙）兜底显示「正在思考」。
    val activeTool = runningTool.lastOrNull()?.takeIf { it.toolName.isNotBlank() }
    val activeToolArgs = activeTool?.toolArgs
    val activeToolName = activeTool?.toolName ?: preparingTool
    val thinkingLabel = if (activeToolName != null) {
        stringResource(toolRunningLabelRes(activeToolName, activeToolArgs))
    } else {
        stringResource(R.string.chat_status_thinking)
    }
    val allPendingPermission by viewModel.pendingToolPermission.collectAsStateWithLifecycle()
    // PhoneControl 同时由悬浮确认窗和前台面板处理：resolve 幂等，谁先点都生效。
    val pendingPermission = allPendingPermission
    val pendingPermissionSessionTitle by viewModel.pendingToolPermissionSessionTitle.collectAsStateWithLifecycle()
    val pendingQuestion by viewModel.pendingUserQuestion.collectAsStateWithLifecycle()
    val pendingPicker by viewModel.pendingPicker.collectAsStateWithLifecycle()
    val pendingQuestionSessionTitle by viewModel.pendingUserQuestionSessionTitle.collectAsStateWithLifecycle()
    val planApproval by viewModel.pendingPlanApproval.collectAsStateWithLifecycle()
    val currentTodoItems by viewModel.currentSessionTodoItems.collectAsStateWithLifecycle()
    val queuedRequests by viewModel.queuedRequests.collectAsStateWithLifecycle()
    val isCancelling by viewModel.isCancelling.collectAsStateWithLifecycle()
    val targetRewindMessageId by viewModel.targetRewindMessageId.collectAsStateWithLifecycle()
    val rewindConflicts by viewModel.rewindConflicts.collectAsStateWithLifecycle()
    val providers = (settingsViewModel?.providers?.collectAsStateWithLifecycle()?.value ?: emptyList()).filter { it.isEnabled }
    val modelMetadata = settingsViewModel?.modelMetadata?.collectAsStateWithLifecycle()?.value.orEmpty()
    val sessionProviderModel by viewModel.currentSessionProviderModel.collectAsStateWithLifecycle()
    val defaultProviderId = settingsViewModel?.defaultModelProviderId?.collectAsStateWithLifecycle()?.value ?: ""
    val defaultModelName = settingsViewModel?.defaultModel?.collectAsStateWithLifecycle()?.value ?: ""
    // 新对话页快捷入口：settingsViewModel 为 null 时优雅降级为空列表（WelcomeState 不显示网格）。
    val welcomeEntries = settingsViewModel?.welcomeEntries?.collectAsStateWithLifecycle()?.value ?: emptyList()
    // 背景图是否开启：开启时 Scaffold 容器透明让背景图透出，未开启时用实色背景。
    val chatBackgroundEnabled = settingsViewModel?.backgroundImagePath?.collectAsStateWithLifecycle()?.value != null
    // 未绑定会话回退：新会话默认模型（主页空会话中选择后记忆），未设置则为 null（UI 显示默认图标/顶栏模型名留空）。
    val defaultFallbackProvider = providers
        .find { it.id == defaultProviderId }
        ?.takeIf { it.hasUsableApiKey }
        ?.let { if (defaultModelName.isNotBlank() && defaultModelName in it.models) it.copy(selectedModel = defaultModelName) else it }
    val activeProvider = run {
        val (boundProviderId, boundModel) = sessionProviderModel
        if (!boundProviderId.isNullOrBlank()) {
            // 与 workflow.resolveProviderConfig 保持一致：绑定 provider 须启用且已填 apiKey，否则回退默认模型
            providers.find { it.id == boundProviderId }
                ?.takeIf { it.hasUsableApiKey }
                // 绑定模型已被移出列表时绑定失效，回退默认模型（与 workflow.resolveProviderConfig 一致）
                ?.takeIf { boundModel.isNullOrBlank() || boundModel in it.models }
                ?.let {
                    if (!boundModel.isNullOrBlank()) it.copy(selectedModel = boundModel) else it
                } ?: defaultFallbackProvider
        } else {
            defaultFallbackProvider
        }
    }
    val currentWorkspace = workspaceViewModel?.current?.collectAsStateWithLifecycle()?.value
    val projectRoot = currentWorkspace?.path ?: ""
    val currentMode by viewModel.currentSessionMode.collectAsStateWithLifecycle()
    val currentGoal by viewModel.currentSessionGoal.collectAsStateWithLifecycle()
    val slashCommands by viewModel.slashCommands.collectAsStateWithLifecycle()
    val fileMentionState by viewModel.fileMentionState.collectAsStateWithLifecycle()

    val inputText by viewModel.inputDraft.collectAsStateWithLifecycle()
    val draftInsertSignal by viewModel.draftInsertSignal.collectAsStateWithLifecycle()
    val draftInsertText by viewModel.draftInsertText.collectAsStateWithLifecycle()
    // 输入 "/" 打开命令菜单时重扫技能，反映磁盘上技能的增删改。
    LaunchedEffect(inputText) {
        if (inputText == "/") viewModel.refreshSlashCommands()
    }
    // 待发送附件提到会话级 ViewModel（与草稿同作用域）：切页 / 切会话都在，不再随 composable 销毁。
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    var uploadingCount by remember { mutableStateOf(0) }
    var messageForMenu by remember { mutableStateOf<AgentUIMessage?>(null) }
    var editingMessage by remember { mutableStateOf<AgentUIMessage?>(null) }
    var queuedEditing by remember { mutableStateOf<QueuedRequest?>(null) }
    val listState = rememberLazyListState()
    // 消息时间线浮窗（顶栏 ··· 菜单「消息导航」入口）：显示当前会话各条消息，点某条滚动定位。
    var showMessageTimeline by remember { mutableStateOf(false) }
    // 打开浮窗时加载当前会话的全量消息（见 [AIAgentViewModel.openMessageTimeline]）。
    LaunchedEffect(showMessageTimeline, currentSessionId) {
        val sessionId = currentSessionId
        if (showMessageTimeline && sessionId != null) {
            viewModel.openMessageTimeline(sessionId)
        }
    }
    // 消息未就绪时的加载提示：本地读库通常几十毫秒，立刻显示反而闪一下，等一小会儿还没就绪才提示。
    var showMessagesLoading by remember(currentSessionId) { mutableStateOf(false) }
    LaunchedEffect(currentSessionId, messagesReady) {
        if (messagesReady) {
            showMessagesLoading = false
            return@LaunchedEffect
        }
        delay(MESSAGES_LOADING_HINT_DELAY_MS)
        showMessagesLoading = true
    }
    // 顶栏滚动留白：首帧测量前用兜底估算值，实测 ChatHeader 高度后改为动态值，
    // 让消息列表顶部预留出悬浮顶栏的高度，首条消息不钻到顶栏下（issue #194）。
    // 与下方 inputBarBottomReserveDp 同一套「兜底→实测」模式。
    val chatHeaderBottomReserveDp = 88.dp
    var headerHeightPx by remember { mutableStateOf(0f) }
    val headerReserveDp = with(LocalDensity.current) {
        (if (headerHeightPx > 0f) headerHeightPx else chatHeaderBottomReserveDp.toPx()).toDp()
    }
    // 贴底滚动留白：首帧测量前用兜底值（约输入框 + 间距），实测悬浮层高度后改为动态值，
    // 横幅/面板/输入框任何形态下最后一条消息都停在悬浮层上方不被遮挡。
    val inputBarBottomReserveDp = 156.dp
    var floatingLayerHeightPx by remember { mutableStateOf(0) }
    val inputBarReservePx = with(LocalDensity.current) {
        val floatingGapPx = LocalUIDensityTokens.current.sm.toPx()
        (if (floatingLayerHeightPx > 0) floatingLayerHeightPx + floatingGapPx
        else inputBarBottomReserveDp.toPx()).toInt()
    }
    // 缓存按会话隔离：切会话时重建，避免旧会话的 AST 与新会话消息串味（保留预算也随会话重置）。
    val markdownCache = remember(currentSessionId) { MarkdownRenderCache() }
    // 工具调用（分组头 / 单条工具行）的手动展开态：放在 ViewModel 里，切页、滚出视口回收后仍保留。
    // key = 分组 key（`toolgroup:<组内首条消息 id>`）或单条消息 id。
    val toolExpansionOverrides = viewModel.toolExpansionOverrides
    // 快照：读一次 map 让组合订阅到它的变化，同时给下面的 remember 一个可比较的 key。
    val toolGroupOverrideSnapshot = toolExpansionOverrides.toMap()
    // 整轮折叠的手动展开态，同款快照。
    val turnExpansionOverrides = viewModel.turnExpansionOverrides
    val turnOverrideSnapshot = turnExpansionOverrides.toMap()
    // 思考卡片的展开态，同款快照。
    val reasoningExpansionOverrides = viewModel.reasoningExpansionOverrides
    val reasoningOverrideSnapshot = reasoningExpansionOverrides.toMap()
    // 「思考自动展开」偏好：没有手动展开/收起记录的思考卡片默认展开。
    val autoExpandReasoning by viewModel.autoExpandReasoning.collectAsStateWithLifecycle()
    // 「显示令牌吞吐量统计」偏好：只影响气泡下方速度串的渲染，不参与计算与落库。
    val showTurnSpeedStats by
        (settingsViewModel?.showTurnSpeedStats?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(true) })
    // 正在执行的工具 id 集合：只让集合内容参与 remember key，避免实时输出逐字刷新导致整表重建。
    val runningToolIds by remember { derivedStateOf { runningTool.mapTo(HashSet()) { it.messageId } } }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // 「粘贴图片直接上传」偏好（issue #432）：关闭时落盘后弹预览确认抽屉，开启时直接进待发送附件。
    val pasteImageDirectUpload =
        settingsViewModel?.pasteImageDirectUpload?.collectAsStateWithLifecycle()?.value ?: false
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    // 粘贴已落盘但尚未确认发送的图片；抽屉关闭且未发送时由 onPasteDismiss 清理。
    var pendingPaste by remember { mutableStateOf<List<UploadedWorkspaceFile>>(emptyList()) }
    var showPasteSheet by remember { mutableStateOf(false) }
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // 页面首次出现时焦点会被下发给第一个可聚焦节点，聊天页里就是输入框，表现为光标常亮、
    // 输入法却不弹（#510）。这里主动释放一次，光标留给用户点击输入框时再出现。
    // force 绕过焦点捕获与自定义 Exit 重定向，确保真正释放到 root，不被重定向回原节点。
    LaunchedEffect(Unit) {
        // 焦点下发发生在窗口获焦之后、与首次组合同属一帧，等一帧再清，避免被随后的下发覆盖。
        androidx.compose.runtime.withFrameNanos { }
        focusManager.clearFocus(force = true)
    }

    // 聊天页插件槽位：顶栏「···」菜单与空态建议区；提示条在输入框上方单独挂载。
    val pluginsViewModel: PluginsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val installedPlugins by pluginsViewModel.plugins.collectAsStateWithLifecycle()
    val pluginLanguageTag = currentLanguageTag()
    val headerPluginEntries = remember(installedPlugins) {
        chatSlotEntries(installedPlugins, PluginUiSlots.CHAT_HEADER_MENU)
    }
    val welcomePluginEntries = remember(installedPlugins) {
        chatSlotEntries(installedPlugins, PluginUiSlots.CHAT_WELCOME)
    }
    var activePluginPage by remember { mutableStateOf<PluginPage?>(null) }
    var pendingPluginAction by remember { mutableStateOf<PluginUiEntry?>(null) }
    val openPluginPage: (PluginPage) -> Unit = { activePluginPage = it }
    val executePluginAction: (PluginUiEntry) -> Unit = { entry ->
        pluginsViewModel.runUiAction(
            entry = entry,
            entryContext = PluginEntryContext(sessionId = currentSessionId),
            onMessage = { message ->
                if (!message.isNullOrBlank()) {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
    val runPluginAction: (PluginUiEntry) -> Unit = { entry ->
        if (entry.confirm) pendingPluginAction = entry else executePluginAction(entry)
    }

    activePluginPage?.let { page ->
        PluginPageShell(
            page = page,
            onClose = { activePluginPage = null }
        ) { setSheetHeight ->
            PluginChatPageHost(
                page = page,
                pluginsViewModel = pluginsViewModel,
                sessionId = currentSessionId,
                onClose = { activePluginPage = null },
                modifier = Modifier.fillMaxSize(),
                onSheetHeight = setSheetHeight
            )
        }
    }
    pendingPluginAction?.let { entry ->
        PluginActionConfirmDialog(
            entry = entry,
            languageTag = pluginLanguageTag,
            onConfirm = {
                pendingPluginAction = null
                executePluginAction(entry)
            },
            onDismiss = { pendingPluginAction = null }
        )
    }

    // 回滚代码时若有文件因「快照后被改过」被跳过，必须告知用户——静默跳过等于把数据丢失
    // 换成了无声的失败。展示后立即清空状态，避免重组时重复弹。
    LaunchedEffect(rewindConflicts) {
        val skipped = rewindConflicts
        if (skipped.isEmpty()) return@LaunchedEffect
        val shown = skipped.take(MAX_REWIND_CONFLICT_LINES)
        val more = skipped.size - shown.size
        val listText = shown.joinToString("\n") + (if (more > 0) "\n" + context.getString(R.string.chat_rewind_more, more) else "")
        val message = if (skipped.size == 1) {
            context.getString(R.string.checkpoint_skipped_single, listText)
        } else {
            context.getString(R.string.checkpoint_skipped_multiple, skipped.size, listText)
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        viewModel.clearRewindConflicts()
    }

    val isBusy = agentState is AgentUIState.Loading || agentState is AgentUIState.Streaming
    // 整轮是否仍在进行：agentState 在多步任务的「流式→工具→流式」衔接处可能短暂回落到
    // Idle/Result（如工具执行间隙、轮次边界），此时仅靠 isBusy 会误判本轮已结束。
    // 只要仍有流式文本、运行中/准备中的工具或压缩在途，本轮就未真正收尾；
    // 以「busy 或 仍有在途工作」作为整轮进行中信号，保证本轮结束前所有朗读按钮都不出现。
    val turnInProgress = isBusy || streamingAssistants.isNotEmpty() || runningTool.isNotEmpty() ||
        preparingTool != null || isCompacting
    // 自动朗读：整轮回复真正完成（turnInProgress 下降沿）且开关开启时，朗读最后一条助手消息。
    val autoRead by viewModel.ttsController.autoReadFlow.collectAsStateWithLifecycle(initialValue = false)
    val ttsEnabled by viewModel.ttsEnabled.collectAsStateWithLifecycle(initialValue = false)
    val prevBusyForTts = remember { mutableStateOf(false) }
    LaunchedEffect(turnInProgress) {
        if (prevBusyForTts.value && !turnInProgress && autoRead && ttsEnabled) {
            val last = messages.lastOrNull {
                it.role == MessageRole.ASSISTANT && it.content.hasVisibleContent()
            }
            if (last != null) viewModel.ttsController.play(last.id, last.content)
        }
        prevBusyForTts.value = turnInProgress
    }
    LaunchedEffect(Unit) {
        viewModel.ttsController.errorMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }
    // 拆块 + 工具分组：超长助手消息展开成多条有界 item（单条滚动轴、外观连续），
    // 连续的工具调用折成一个「N 次工具调用」分组；chatItems 的顺序即 LazyColumn item 顺序。
    // 提到这里（而不是 LazyColumn 分支内）是因为 isFarFromBottom 的「布局是否对应当前消息」判定
    // 需要它：分组会让 item 数 ≠ 消息数 + 1，不能再拿消息数当期望值。
    // 末轮且 agent 忙 = 当前正在跑的那一轮：它的折叠头默认展开（显示「执行中」），收工后自动收起。
    val turnKeyHistory = remember(currentSessionId) {
        currentSessionId?.let { viewModel.turnMessageKeys.getOrPut(it) { mutableMapOf() } }
            ?: mutableMapOf()
    }
    val stableTurnKeys = remember(messages, currentSessionId, messagesReady) {
        if (messagesReady) {
            reconcileTurnKeys(messages, turnKeyHistory, currentSessionId)
        } else {
            emptyMap()
        }
    }
    SideEffect { turnKeyHistory.putAll(stableTurnKeys) }
    // Issue #122：忙碌时以「最后一条非 ⚡ 插入消息」作为当前展开轮的锚点。插入的排队消息落库后
    // 会成为消息列表新轮首，若按 messages.lastOrNull() 取轮 key，会把 activeTurnKey 从 AI 正在跑的
    // 轮迁移到插入消息的空新轮，导致原当前轮 running/expanded 变 false 被折叠、思考/工具过程被隐藏
    // （纯视觉假象，AI 并未真断流）。跳过插入消息，当前轮保持展开。
    val activeTurnKey = if (isBusy) {
        messages.lastOrNull { it.id !in interjectedMessageIds }?.let { stableTurnKeys[it.id] }
    } else null
    // 长会话里重建整张列表要遍历全部消息（拆轮、分组、拆块），在主线程上做会卡住每次落库与补载历史。
    // 超过阈值后改在后台算，算完前继续显示上一版（LazyColumn 与它的条数一直自洽）；
    // 切换会话后的首版仍同步算，避免短暂显示上一个会话的内容。
    val chatItemsKey = remember(messages, toolGroupOverrideSnapshot, turnOverrideSnapshot, activeTurnKey, currentSessionId, stableTurnKeys) { Any() }
    val buildItems = {
        flattenChatProcesses(buildChatItems(
            messages = messages,
            groupOverrides = toolGroupOverrideSnapshot,
            turnOverrides = turnOverrideSnapshot,
            activeTurnKey = activeTurnKey,
            sessionId = currentSessionId,
            turnKeys = stableTurnKeys,
        ))
    }
    val useAsyncItems = messages.size > ASYNC_CHAT_ITEMS_THRESHOLD
    var asyncItems by remember { mutableStateOf<AsyncChatItems?>(null) }
    LaunchedEffect(chatItemsKey, useAsyncItems) {
        if (!useAsyncItems) return@LaunchedEffect
        val sessionId = currentSessionId
        val built = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { buildItems() }
        asyncItems = AsyncChatItems(sessionId, built)
    }
    val readyAsyncItems = asyncItems?.takeIf { useAsyncItems && it.sessionId == currentSessionId }
    val chatItems = readyAsyncItems?.items ?: remember(chatItemsKey) { buildItems() }
    // 每轮任务的总耗时（用户发送 → 本轮 AI 收工）与 token 合计，都只挂在轮末助手气泡下方
    val taskDurations = remember(messages, isBusy) {
        computeTaskDurations(messages, lastTurnFinished = !isBusy)
    }
    val turnUsages = remember(messages, isBusy) {
        computeTurnUsage(messages, lastTurnFinished = !isBusy)
    }
    val reasoningDurations = viewModel.reasoningDurations
    // 速度采样只在内存里，按消息 id 记录；历史消息缺数据时不显示，不做假数据。
    val modelCallTimings = viewModel.modelCallTimings
    val turnSpeeds = remember(messages, isBusy, modelCallTimings.size) {
        computeTurnSpeeds(messages, lastTurnFinished = !isBusy, timings = modelCallTimings)
    }
    // 方案 A：每轮正常收尾的最终回复（包括历史所有轮次的回复）均挂操作行（复制/更多），
    // 彻底解决依赖内存集合导致重启 App 后历史消息丢失操作按钮的 Bug。
    // 仅在最新一轮正在生成（isBusy == true）时暂不挂出，避免生成中途按钮乱跳。
    val actionableMessageIds = remember(messages, isBusy) {
        val (leading, turns) = splitChatTurns(messages)
        val ids = mutableSetOf<String>()
        leading.filter { it.rendersActionRow() }.forEach { ids += it.id }
        for (i in turns.indices) {
            val turn = turns[i]
            val isLastTurn = i == turns.lastIndex
            val turnFinished = !isLastTurn || !isBusy
            if (turnFinished) {
                val resultMsg = turn.messages.lastOrNull { it.isResultCandidate() && it.rendersActionRow() }
                    ?: turn.messages.lastOrNull { it.rendersActionRow() }
                if (resultMsg != null) {
                    ids += resultMsg.id
                }
            }
        }
        ids
    }
    // 朗读按钮口径同 actionableMessageIds：只挂每轮「结论」（最后一条 isResultCandidate 的助手消息），
    // 多步工具调用轮的中间助手正文不再各自挂喇叭。isBusy 期间最新一轮暂不挂，避免生成中途按钮乱跳。
    // leading 段（轮首前散消息，如欢迎语）不挂：保持「只有结论才挂」的一致口径。
    val speakableMessageIds = remember(messages, isBusy, ttsEnabled) {
        if (!ttsEnabled) return@remember emptySet<String>()
        val (_, turns) = splitChatTurns(messages)
        val ids = mutableSetOf<String>()
        for (i in turns.indices) {
            val turn = turns[i]
            val turnFinished = i != turns.lastIndex || !isBusy
            if (turnFinished) {
                turn.messages.lastOrNull { it.isResultCandidate() }?.let { ids += it.id }
            }
        }
        ids
    }
    val activeModel = activeProvider?.effectiveModel.orEmpty()
    val activeModelMetadata = activeProvider?.let { modelMetadata[modelMetadataKey(it.id, activeModel)] }
    // 上下文用量明细：点击快捷栏圆环弹出；分类按当前会话消息快照估算。
    val contextUsageDetail = remember(currentSessionId, activeModelMetadata, contextUsages, messages, sessionInputTokens, sessionLastInputTokens) {
        val contextLimit = activeModelMetadata?.let {
            com.aiverse.feature.settings.domain.model.ModelContextPolicy.effectiveInputBudget(it)
        } ?: 0
        val usage = contextUsages[currentSessionId]
        // 有真实 ContextUsage 事件用事件值；无事件时用会话 DB 记录的真实 lastInputTokens
        //（重开/回放历史是准确值）；仅真实值也为 0（新会话/发送前）且消息非空才退回消息快照估算。
        val used = usage?.inputTokens?.takeIf { it > 0 }
            ?: sessionLastInputTokens.takeIf { it > 0 }
            ?: 0
        val estimated = usage?.estimated ?: (currentSessionId != null && used == 0)
        // 首次进入会话（历史消息尚未加载 / 无事件 / 无真实用量）时返回 usedTokens=0 的明细而非 null：
        // 与顶栏圆环的兜底一致（圆环 messages 空时 progress=0），且保证明细卡可展开（组件层不再硬编码 0 兜底），
        // 避免 detail 为 null 时明细卡显示 0% 但圆环有进度的不一致。
        if (contextLimit > 0 && currentSessionId != null) {
            if (used > 0 || messages.isNotEmpty()) {
                ContextUsageEstimator.estimate(messages, used, contextLimit, estimated)
            } else {
                ContextUsageDetail(
                    usedTokens = 0,
                    budgetTokens = contextLimit,
                    fileTokens = 0, mcpTokens = 0, thinkingTokens = 0, otherTokens = 0,
                    estimated = true
                )
            }
        } else null
    }
    val canUploadFiles = projectRoot.isNotBlank() && activeModelMetadata?.supportsTools == true
    val canUploadImages = projectRoot.isNotBlank()
    var showAppUploadSheet by remember { mutableStateOf(false) }
    var showSketchCanvas by remember { mutableStateOf(false) }
    val reasoningEffort by viewModel.currentSessionReasoningEffort.collectAsStateWithLifecycle()
    // 顶栏副行只读展示「模型名 / 档位」；不思考时省略档位（issue #271）。
    val reasoningEffortLabel = reasoningEffort
        ?.takeIf { it != ReasoningEffort.NONE }
        ?.let { stringResource(reasoningEffortLabelRes(it)) }

    // 上下文用量占比与「是否估算」标记：驱动顶栏用量圆环（原在快捷栏，现固定顶栏）。
    val contextTokenEstimated = contextUsages[currentSessionId]?.estimated
        ?: (currentSessionId != null &&
            (contextUsages[currentSessionId]?.inputTokens?.takeIf { it > 0 }
                ?: sessionLastInputTokens.takeIf { it > 0 } ?: 0) == 0)
    val contextTokenProgress = run {
        val contextLimit = activeModelMetadata?.let {
            com.aiverse.feature.settings.domain.model.ModelContextPolicy.effectiveInputBudget(it)
        } ?: 0
        // 上下文用量：优先用最近一次真实 ContextUsage 事件（流式预测/实际，随每轮更新）；
        // 无事件时用会话 DB 记录的真实 lastInputTokens（重开/回放历史准确值）；
        // 仅真实值也为 0（新会话/发送前）且消息非空时才退回消息快照估算（estimateTotal）。
        val usedTokens = contextUsages[currentSessionId]?.inputTokens?.takeIf { it > 0 }
            ?: sessionLastInputTokens.takeIf { it > 0 }
            ?: 0
        val effectiveUsed = if (usedTokens > 0) usedTokens
        else if (messages.isNotEmpty()) ContextUsageEstimator.estimateTotal(messages) else 0
        if (contextLimit > 0) (effectiveUsed.toFloat() / contextLimit).coerceIn(0f, 1f) else 0f
    }

    val providerDashboards by (settingsViewModel?.providerDashboards?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyMap()) })
    val currentDashboardState = activeProvider?.let { providerDashboards[it.id] } ?: ProviderDashboardState.Idle

    // 键盘弹出时收起面板，避免输入框被挤压
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val imeVisible = imeBottomPx > 0

    // 余额/待办面板展开状态：展开时叠加面板联动折叠，避免输入框被双重顶开
    var dashboardExpanded by rememberSaveable { mutableStateOf(false) }
    var todoExpanded by rememberSaveable { mutableStateOf(false) }
    // ProviderDashboardBar 仅在有面板脚本的 provider 下渲染（见 ChatInputBar）。无该栏时
    // dashboardExpanded 可能残留 true：面板曾展开后随 provider 切换/脚本移除而卸载，LaunchedEffect
    // 上报链路中断无法复位，直接拿它做 forceCollapse 会把授权/询问/计划面板永久压成收起态。
    // 故叠加可见性，只在面板当前可见且展开时才折叠叠加面板。
    val dashboardBarVisible = activeProvider?.dashboardScriptPath?.isNotBlank() == true
    val dashboardCollapseActive = (dashboardExpanded && dashboardBarVisible) || (todoExpanded && currentTodoItems.isNotEmpty())

    fun buildDashboardContext(
        lastInput: Int = 0,
        lastOutput: Int = 0,
        lastCached: Int = 0,
        refreshReason: String = ""
    ): DashboardContext {
        val curSessionId = currentSessionId.orEmpty()
        val agentStateStr = when (agentState) {
            is AgentUIState.Idle -> "idle"
            is AgentUIState.Loading -> "loading"
            is AgentUIState.Streaming -> "streaming"
            is AgentUIState.Result -> "result"
            is AgentUIState.Error -> "error"
        }
        // 未显式传最近 token（切会话/任务完成/手动刷新等场景）时，从最后一条含 token 的助手消息兜底：
        // 否则面板的「最近输入/输出/缓存」会显示 0。llm 事件触发的刷新仍用事件带的实时值（更及时）。
        val lastTokenMsg = messages.asReversed().firstOrNull {
            it.role == MessageRole.ASSISTANT && (it.inputTokens > 0 || it.outputTokens > 0)
        }
        val effLastInput = if (lastInput > 0) lastInput else (lastTokenMsg?.inputTokens ?: 0)
        val effLastOutput = if (lastOutput > 0) lastOutput else (lastTokenMsg?.outputTokens ?: 0)
        val effLastCached = if (lastCached > 0) lastCached else (lastTokenMsg?.cachedInputTokens ?: 0)
        return DashboardContext(
            model = activeModel,
            // 面板脚本在容器内执行，工作区路径必须是容器视角（~/workspace）；宿主真实路径在容器内不存在
            workspacePath = WorkspacePathMapper.CONTAINER_ROOT,
            workspaceName = if (projectRoot.isNotBlank()) File(projectRoot).name else "",
            sessionId = curSessionId,
            lastInputTokens = effLastInput,
            lastOutputTokens = effLastOutput,
            lastCachedTokens = effLastCached,
            totalInputTokens = currentSession?.totalInputTokens ?: 0,
            totalOutputTokens = currentSession?.totalOutputTokens ?: 0,
            modelContextTokens = activeModelMetadata?.contextTokens ?: 0,
            // inputTokens 留空表示输入窗口与总窗口共享（#576），这里回退到总窗口，避免给插件传 0。
            modelMaxInputTokens = activeModelMetadata?.inputTokens?.takeIf { it > 0 }
                ?: activeModelMetadata?.contextTokens ?: 0,
            modelMaxOutputTokens = activeModelMetadata?.outputTokens ?: 0,
            modelInputCostUsdPerM = activeModelMetadata?.inputCostUsdPerM ?: 0.0,
            modelOutputCostUsdPerM = activeModelMetadata?.outputCostUsdPerM ?: 0.0,
            modelCacheReadCostUsdPerM = activeModelMetadata?.cacheReadCostUsdPerM ?: 0.0,
            modelSupportsTools = activeModelMetadata?.supportsTools ?: false,
            modelSupportsVision = activeModelMetadata?.supportsVision ?: false,
            modelSupportsReasoning = activeModelMetadata?.supportsReasoning ?: false,
            messageCount = messages.size,
            agentState = agentStateStr,
            sessionMode = currentMode.name.lowercase(),
            reasoningEffort = reasoningEffort.apiValue,
            refreshReason = refreshReason
        )
    }

    // 首次进入、切换提供商、切换脚本路径或切换会话时拉取一次面板。
    // 会话切换时等 currentSession / messages 都落到新会话（sessionReady）再刷新：
    // 否则 buildDashboardContext 读到的是切换瞬间的旧会话快照，面板会显示旧数据或空 token。
    val sessionReady = currentSession?.id == currentSessionId && messagesReady
    LaunchedEffect(activeProvider?.id, activeProvider?.dashboardScriptPath, currentSessionId, sessionReady) {
        val provider = activeProvider ?: return@LaunchedEffect
        if (provider.dashboardScriptPath.isBlank()) return@LaunchedEffect
        if (!sessionReady) return@LaunchedEffect
        val context = buildDashboardContext(refreshReason = "session")
        settingsViewModel?.refreshProviderDashboard(provider, context = context, force = true)
    }

    // 每次单次 LLM 请求返回时，立即带上最新 Token 与上下文实时刷新面板
    // 注意：LaunchedEffect(Unit) 只启动一次，collect 闭包会捕获首次组合时的变量快照，
    // 必须用 rememberUpdatedState 取最新值，否则会话累计 Token/消息数等永远停留在旧值。
    val latestBuildDashboardContext by rememberUpdatedState(
        { lastInput: Int, lastOutput: Int, lastCached: Int, refreshReason: String ->
            buildDashboardContext(lastInput, lastOutput, lastCached, refreshReason)
        }
    )
    val latestActiveProvider by rememberUpdatedState(activeProvider)
    LaunchedEffect(Unit) {
        viewModel.llmCallEvents.collect { callEvent ->
            val provider = latestActiveProvider ?: return@collect
            if (provider.dashboardScriptPath.isBlank()) return@collect
            val context = latestBuildDashboardContext(
                callEvent.inputTokens,
                callEvent.outputTokens,
                callEvent.cachedTokens,
                "llm"
            )
            settingsViewModel?.refreshProviderDashboard(provider, context = context, force = true)
        }
    }

    // 「优化输入」状态与一次性事件：按钮 loading/停止态 + 失败 Snackbar（成功改为输入栏常驻撤销小按钮，见 canUndoOptimize）。
    val isOptimizing by viewModel.isOptimizing.collectAsStateWithLifecycle()
    val optimizeSnackbarHostState = remember { SnackbarHostState() }
    // 切换模型后思考档位被自动收敛的提示：复用「优化输入」同一个 Snackbar 宿主（同一时刻只显示一条，后到者排队）。
    LaunchedEffect(Unit) {
        viewModel.reasoningConvergedEvents.collect {
            optimizeSnackbarHostState.showSnackbar(
                message = context.getString(R.string.chat_reasoning_level_unsupported),
                duration = SnackbarDuration.Short
            )
        }
    }
    LaunchedEffect(Unit) {
        viewModel.optimizeEvents.collect { event ->
            when (event) {
                // 成功不再用 Snackbar：撤销改为输入栏常驻小按钮（见 canUndoOptimize），此处仅兜底消费事件。
                OptimizeEvent.Success -> Unit
                is OptimizeEvent.Failure -> {
                    optimizeSnackbarHostState.showSnackbar(
                        message = context.getString(R.string.chat_optimize_failed),
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }

    // 聊天内模型选择抽屉的外部打开信号：斜杠命令 /models 触发时递增，由输入栏模型按钮接住打开。
    var modelSheetSignal by remember { mutableStateOf(0) }
    // 聊天内思考强度弹层 / 工作区抽屉的外部打开信号，同理由输入栏对应组件接住。
    var thinkingSheetSignal by remember { mutableStateOf(0) }
    var folderSheetSignal by remember { mutableStateOf(0) }

    // 斜杠命令触发的导航事件：映射到现有面板/页面打开回调。
    LaunchedEffect(Unit) {
        viewModel.navEvents.collect { target ->
            when (target) {
                SlashNavTarget.MCP -> onOpenMcp()
                SlashNavTarget.SKILLS -> onOpenSkills()
                SlashNavTarget.MODELS -> modelSheetSignal++
                SlashNavTarget.THINKING -> thinkingSheetSignal++
                SlashNavTarget.WORKSPACE -> folderSheetSignal++
                SlashNavTarget.TERMINAL -> onNavigateToTerminal()
                SlashNavTarget.GIT -> onNavigateToGit()
                SlashNavTarget.WEB_SEARCH_PROVIDERS -> onOpenSearchProviders()
            }
        }
    }

    // AI 一轮任务完成后刷新面板：让脚本拿到最终 agentState（result/idle/error），
    // 否则面板状态会一直停在「生成中」。busy→非busy 每轮只发生一次（Result 后再置 Idle 属
    // 非busy→非busy，不会重复触发），故这里触发的刷新恰好落在最终状态上。
    var lastAgentStateForPanel by remember { mutableStateOf<AgentUIState?>(null) }
    LaunchedEffect(agentState) {
        val prev = lastAgentStateForPanel
        lastAgentStateForPanel = agentState
        val wasBusy = prev is AgentUIState.Loading || prev is AgentUIState.Streaming
        val nowDone = agentState !is AgentUIState.Loading && agentState !is AgentUIState.Streaming
        if (wasBusy && nowDone) {
            val provider = latestActiveProvider ?: return@LaunchedEffect
            if (provider.dashboardScriptPath.isBlank()) return@LaunchedEffect
            val context = latestBuildDashboardContext(0, 0, 0, "done")
            settingsViewModel?.refreshProviderDashboard(provider, context = context, force = true)
        }
    }

    LaunchedEffect(activeProvider?.type, activeModel) {
        val provider = activeProvider ?: return@LaunchedEffect
        if (activeModel.isNotBlank()) {
            settingsViewModel?.resolveModelMetadata(provider.id, provider.type, listOf(activeModel))
        }
    }

    // 主页模型选择面板复用 ModelSelectionSheet，能力 Tag 依赖全量模型元数据；
    // 仅 resolve 当前激活模型会导致未选过的模型无 Tag（设置页进入时已全量加载，主页补齐）。
    // providers 异步加载，首次组合时为空，需等非空后再解析（providers 后续变化也会触发，成本低有缓存）。
    LaunchedEffect(providers) {
        if (providers.isNotEmpty()) {
            settingsViewModel?.loadAllModelMetadata()
        }
    }

    /**
     * 逐个把 uri 落盘到工作区附件目录，返回（成功列表，失败消息列表）。
     * 不弹任何提示、不写待发送列表：由调用方决定后续（选图直接入附件、粘贴图片先预览确认）。
     */
    suspend fun uploadUrisToWorkspace(
        uris: List<Uri>,
        images: Boolean
    ): Pair<List<UploadedWorkspaceFile>, List<String>> {
        val uploaded = mutableListOf<UploadedWorkspaceFile>()
        val failures = mutableListOf<String>()
        uploadingCount = uris.size
        try {
            uris.forEach { uri ->
                runCatching {
                    copyUriToWorkspace(context, uri, viewModel.fileAccess, includeImageData = images)
                }.onSuccess { uploaded += it }.onFailure { error ->
                    FileLogger.w(
                        ATTACHMENT_LOG_TAG,
                        "读取选中文件失败 uri=$uri scheme=${uri.scheme} " +
                            "authority=${uri.authority} mime=${runCatching { context.contentResolver.getType(uri) }.getOrNull()}",
                        error
                    )
                    failures += (error.message ?: uploadFallbackError(context))
                }
            }
        } finally {
            uploadingCount = 0
        }
        return uploaded to failures
    }

    fun handlePickedAttachments(uris: List<Uri>, images: Boolean) {
        if (uris.isEmpty()) return
        if (projectRoot.isBlank()) {
            Toast.makeText(context, emptyWorkspaceMessage(context), Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasAttachmentSlots(pendingAttachments.size)) {
            Toast.makeText(context, maxAttachmentMessage(context, MAX_PENDING_ATTACHMENTS), Toast.LENGTH_SHORT).show()
            return
        }
        val selected = selectedAttachments(uris, pendingAttachments.size)
        scope.launch {
            val (uploaded, failures) = uploadUrisToWorkspace(selected, images)
            // 同内容附件幂等追加：已存在则跳过，不重复占用名额（issue #448）。
            val addedCount = uploaded.count {
                viewModel.addPendingAttachmentIfAbsent(it.toPendingAttachment())
            }
            val duplicateCount = uploaded.size - addedCount
            val successCount = addedCount
            // 结果提示：全失败展示首个错误；有文件被上限截断或上传失败时用 partial 文案；全成功用 success 文案。
            val skipped = uris.size - selected.size
            when {
                successCount == 0 && failures.isNotEmpty() ->
                    Toast.makeText(context, failures.first(), Toast.LENGTH_LONG).show()
                skipped > 0 || failures.isNotEmpty() ->
                    Toast.makeText(context, partialUploadMessage(context, successCount), Toast.LENGTH_LONG).show()
                else ->
                    Toast.makeText(context, uploadSuccessMessage(context, successCount), Toast.LENGTH_SHORT).show()
            }
            if (duplicateCount > 0) {
                Toast.makeText(context, duplicateAttachmentMessage(context), Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * 粘贴剪贴板图片（issue #432）：两个入口（长按菜单「粘贴图片」/ 输入框聚焦时剪贴板变化）共用。
     *
     * 非图片剪贴板直接忽略，不干扰系统默认的文本粘贴；落盘成功后按偏好分两路：
     * 「粘贴图片直接上传」开启时直接进待发送附件，关闭时弹预览确认抽屉。
     */
    fun handleClipboardImagePaste(fromMenu: Boolean = false) {
        val manager = clipboardManager ?: return
        val uris = clipboardImageUris(context, manager)
        if (uris.isEmpty()) {
            // 剪贴板监听是自动触发的，非图片时静默，不干扰默认文本粘贴；
            // 用户从长按菜单主动点「粘贴图片」时则必须给反馈，否则看起来像点了没反应。
            if (fromMenu) {
                Toast.makeText(context, clipboardImageFailedMessage(context), Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (projectRoot.isBlank()) {
            Toast.makeText(context, emptyWorkspaceMessage(context), Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasAttachmentSlots(pendingAttachments.size)) {
            Toast.makeText(context, maxAttachmentMessage(context, MAX_PENDING_ATTACHMENTS), Toast.LENGTH_SHORT).show()
            return
        }
        val selected = selectedAttachments(uris, pendingAttachments.size)
        scope.launch {
            val (uploaded, failures) = uploadUrisToWorkspace(selected, images = true)
            failures.forEach { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
            if (uploaded.isEmpty()) return@launch
            // 从输入框按钮主动点进来时不做二次确认，直接进待发送附件；
            // 偏好只作用于剪贴板自动侦测与其它隐式入口。
            if (pasteImageDirectUpload || fromMenu) {
                // 同内容附件幂等追加，已存在则跳过不占名额（issue #448）。
                val addedCount = uploaded.count {
                    viewModel.addPendingAttachmentIfAbsent(it.toPendingAttachment())
                }
                val duplicateCount = uploaded.size - addedCount
                if (addedCount > 0) {
                    Toast.makeText(context, uploadSuccessMessage(context, addedCount), Toast.LENGTH_SHORT).show()
                }
                if (duplicateCount > 0) {
                    Toast.makeText(context, duplicateAttachmentMessage(context), Toast.LENGTH_SHORT).show()
                }
            } else {
                // 重复粘贴时上一轮未确认的文件会没人管：先收下旧列表再清，避免落盘文件泄漏。
                val stale = pendingPaste
                // 与已选附件、待确认列表按内容去重；重复项不落进新列表，直接清理。
                val existingKeys = pendingAttachments.map { it.dedupKey() }.toMutableSet()
                existingKeys += pendingPaste.map { it.dedupKey() }
                val fresh = mutableListOf<UploadedWorkspaceFile>()
                var duplicateCount = 0
                uploaded.forEach { file ->
                    if (!existingKeys.add(file.dedupKey())) {
                        duplicateCount++
                        cleanupUploadedFile(viewModel.fileAccess, file)
                        return@forEach
                    }
                    fresh.add(file)
                }
                pendingPaste = fresh
                stale.forEach { cleanupUploadedFile(viewModel.fileAccess, it) }
                if (fresh.isNotEmpty()) {
                    showPasteSheet = true
                }
                if (duplicateCount > 0) {
                    Toast.makeText(context, duplicateAttachmentMessage(context), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /** 关闭粘贴确认抽屉：未发送，落盘文件全部清理（容器侧 + 宿主副本）。 */
    fun dismissPasteSheet() {
        showPasteSheet = false
        val toClean = pendingPaste
        pendingPaste = emptyList()
        if (toClean.isEmpty()) return
        scope.launch {
            toClean.forEach { cleanupUploadedFile(viewModel.fileAccess, it) }
        }
    }

    /** 确认发送：先把文件移交给待发送附件，再清空待确认列表（清空后不会被清理逻辑误删）。 */
    fun confirmPasteSheet() {
        val toSend = pendingPaste
        pendingPaste = emptyList()
        showPasteSheet = false
        toSend.forEach { viewModel.addPendingAttachment(it.toPendingAttachment()) }
    }

    // 导出已安装应用为附件：单 APK 直传，含分包先打 .apks(zip)。落盘后与其它附件一样进入待发送列表。
    fun handleExportApp(app: InstalledApp) {
        if (projectRoot.isBlank()) {
            Toast.makeText(context, emptyWorkspaceMessage(context), Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasAttachmentSlots(pendingAttachments.size)) {
            Toast.makeText(context, maxAttachmentMessage(context, MAX_PENDING_ATTACHMENTS), Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            Toast.makeText(
                context,
                context.getString(R.string.chat_upload_app_exporting, app.label),
                Toast.LENGTH_SHORT
            ).show()
            runCatching { exportInstalledApp(context, app, viewModel.fileAccess) }
                .onSuccess { attachment ->
                    viewModel.addPendingAttachment(attachment)
                    val messageRes = if (app.hasSplits) {
                        R.string.chat_upload_app_split_hint
                    } else {
                        null
                    }
                    if (messageRes != null) {
                        Toast.makeText(context, context.getString(messageRes), Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, uploadSuccessMessage(context, 1), Toast.LENGTH_SHORT).show()
                    }
                }
                .onFailure {
                    Toast.makeText(
                        context,
                        context.getString(R.string.chat_upload_app_export_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        handlePickedAttachments(uris, images = false)
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        handlePickedAttachments(uris, images = true)
    }

    // 拍照：输出到 cache 临时文件（FileProvider 授权 uri），拍完按图片附件处理。
    var cameraPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = cameraPhotoUri
        cameraPhotoUri = null
        if (success && uri != null) {
            handlePickedAttachments(listOf(uri), images = true)
        }
    }
    fun takePhoto() {
        val photoFile = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
        val uri = runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
        }.getOrNull()
        if (uri == null) {
            Toast.makeText(context, context.getString(R.string.chat_camera_file_failed), Toast.LENGTH_SHORT).show()
            return
        }
        cameraPhotoUri = uri
        takePictureLauncher.launch(uri)
    }

    // 打字机渲染进度：持有在 LazyColumn 之外，尾巴 item 滚出视口被 dispose 后进度不丢。
    // active 跟随流式助手未 settled：流式刚结束而落库消息尚未出现的短窗口里继续撑住底部气泡，
    // 彻底杜绝「字快打完了突然整段蒸发消失（空白闪回）」或「思考块突然消失又冒出」。
    val typewriter = rememberTypewriterStreamingText(
        text = displayStreamingText ?: "",
        active = lastStreamingAssistant?.settled == false,
        sessionKey = lastStreamingAssistant?.messageId
    )
    val typewriterRenderText = typewriter.text
    // 思考过程同样走打字机：与回复文本共用同一速率自适应逻辑。
    // 正文开始输出即视为思考结束：思考打字机立即收尾，避免思考还没打完、正文已开始导致两者叠着慢慢打。
    val typewriterReasoningText = rememberTypewriterStreamingText(
        text = displayStreamingReasoning ?: "",
        active = lastStreamingAssistant?.settled == false &&
            lastStreamingAssistant.reasoningEndMs == null && displayStreamingText.isNullOrEmpty(),
        sessionKey = lastStreamingAssistant?.messageId
    ).text

    // 自动滚动跟随
    // 两个状态都必须 saveable：窄窗打开编辑器 / 终端 / Git / 设置都是全屏路由，聊天页整棵组合
    // 被 dispose。用普通 remember 的话返回时 positionedSession 归 null（当成换了会话重新贴底）、
    // followBottom 归 true（校准循环把恢复出的位置拉回底部），浏览历史的位置就丢了。
    var positionedSession by rememberSaveable { mutableStateOf<String?>(null) }
    var followBottom by rememberSaveable { mutableStateOf(true) }
    var userScrollGesture by remember { mutableStateOf(false) }
    var pointerDown by remember { mutableStateOf(false) }
    var nestedFling by remember { mutableStateOf(false) }
    val userScrollConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    userScrollGesture = true
                    followBottom = false
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                nestedFling = true
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                nestedFling = false
                return Velocity.Zero
            }
        }
    }

    // key 必须带上 inputBarReservePx：闭包捕获的是创建时的值，用无 key 的 remember 会让
    // 判定永远停在首帧的兜底留白（156dp）上，面板展开把悬浮层顶高后仍按旧安全区算。
    val isAtBottom by remember(inputBarReservePx) {
        derivedStateOf {
            val layout = listState.layoutInfo
            // 列表还没测量（首帧、或消息未就绪期间 LazyColumn 未挂载）时 layoutInfo 为空、
            // canScrollForward 恒 false。此时不能判「在底部」——从别的页面返回的首帧会因此
            // 恢复跟随，把 listState 刚恢复出的滚动位置拉回底部。
            val lastVisible = layout.visibleItemsInfo.lastOrNull()
                ?: return@derivedStateOf false
            if (!listState.canScrollForward) return@derivedStateOf true
            val lastIndex = layout.totalItemsCount - 1
            // 到底 = 最后内容底部停在安全区（悬浮层上沿）附近，而非视口底：
            // 判定更严格，避免用户拖走一小段后仍被判「在底部」而恢复跟随、立即被拉回。
            val safeBottom = layout.viewportEndOffset - inputBarReservePx
            lastVisible.index >= lastIndex &&
                (lastVisible.offset + lastVisible.size) <= safeBottom + AUTO_SCROLL_TOLERANCE_PX
        }
    }

    // 「在顶部」判定，与 isAtBottom 同一套写法：首条内容上沿停在视口上沿附近即算在顶。
    // 列表未测量（visibleItemsInfo 为空）时一律返回 false，交给 fadeActive 走保守分支启用离屏。
    val isAtTop by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val firstVisible = layout.visibleItemsInfo.firstOrNull()
                ?: return@derivedStateOf false
            if (!listState.canScrollBackward) return@derivedStateOf true
            firstVisible.index == 0 && firstVisible.offset >= layout.viewportStartOffset - AUTO_SCROLL_TOLERANCE_PX
        }
    }

    LaunchedEffect(pointerDown, userScrollGesture, nestedFling, listState.isScrollInProgress) {
        if (!pointerDown && userScrollGesture && !nestedFling && !listState.isScrollInProgress) {
            delay(150)
            userScrollGesture = false
            followBottom = isAtBottom
        }
    }

    // 回底按钮的显示门槛：只用「不在底部」会让流式增长的那一两帧（校准循环还没把视口拉回）
    // 也算离底，按钮跟着闪。要求离底超过半个视口，用户真的翻上去看历史时才出现。
    // messagesReady / messages.isEmpty() 与 totalItemsCount 是同一枚硬币的两面：layoutInfo 是
    // 「最后一次布局 pass」的产物，LazyColumn 卸载（空会话 WelcomeState、加载占位）后不会自动
    // 清空——旧会话翻历史后切到空会话，残留布局会让按钮悬在新会话上。totalItemsCount 再拦截
    // 「新列表尚未按当前消息重测」（layout 开始前 layoutInfo 仍是旧会话的）那一帧。
    val isFarFromBottom by remember(inputBarReservePx, messagesReady, messages.size, chatItems.size) {
        derivedStateOf {
            if (!messagesReady || messages.isEmpty()) return@derivedStateOf false
            if (!listState.canScrollForward) return@derivedStateOf false
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()
                ?: return@derivedStateOf false
            if (layout.totalItemsCount != chatItems.size + TRAILING_ITEM_COUNT) return@derivedStateOf false
            if (lastVisible.index < layout.totalItemsCount - 1) return@derivedStateOf true
            val safeBottom = layout.viewportEndOffset - inputBarReservePx
            (lastVisible.offset + lastVisible.size) - safeBottom > layout.viewportEndOffset / 2
        }
    }

    // 用户开始拖拽：停止跟随。松手时若已到底则恢复跟随。
    // 额外：流式输出时内容持续增长，用户可能松手后又被「顶」离底部——
    // 用 snapshotFlow { isAtBottom } 持续监测，只要滑到底部就恢复跟随，
    // 满足「流式中滚到底部自动继续跟随」。
    val latestIsAtBottom = rememberUpdatedState(isAtBottom)
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> followBottom = false
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    // 松手后延迟判定是否恢复跟随：等惯性滚动稳定，
                    // 避免「松手在底部但惯性上滑」被立即拉回。
                    scope.launch {
                        delay(150)
                        if (!userScrollGesture) followBottom = latestIsAtBottom.value
                    }
                }
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { latestIsAtBottom.value && !userScrollGesture }.collect { atBottom ->
            if (atBottom) followBottom = true
        }
    }

    // 贴底定位（发送消息、切换会话）：直接滚到锚点——scrollToItem 的目标 offset 使
    // 最后一项底部恰好停在悬浮层上方（contentPadding 预留 reserve，滚到该位置即列表
    // 可滚的最底部，无需依赖动画与逐步对齐）。
    val snapToBottom: suspend () -> Unit = {
        val lastIndex = listState.layoutInfo.totalItemsCount - 1
        if (lastIndex >= 0) {
            // 滚到列表可滚最底部：scrollToItem 的 offset 会被 clamp 到 maxScroll，
            // 最后一项底部恰好停在 contentPadding 底部（= 悬浮层上沿预留），无需手算项高度。
            listState.scrollToItem(lastIndex, Int.MAX_VALUE)
        }
    }

    // 底部预留变化（键盘弹起/收起、悬浮层顶高）后补一次贴底校准：预留更新前已在底部的会话，
    // 预留稳定后消息要回到输入框上方，避免抬起的输入框盖住最后一条消息（issue #347，#290 残留场景）。
    LaunchedEffect(inputBarReservePx) {
        if (followBottom && !userScrollGesture) {
            snapToBottom()
        }
    }

    // 锚点式常驻校准循环：锚点 = 最后内容底部恰好停在悬浮层（输入框）上沿。
    // scrollToItem(最后一项, Int.MAX_VALUE) 会被 LazyColumn clamp 到可滚的最底部
    // （contentPadding 底部预留 reserve 保证），即最后一项底部停在悬浮层上沿，
    // 数学上任何时刻都成立——消息足够时，最后一条消息永不落入输入框之下，
    // 且不依赖“最后可见项 == 最后一项”的高度假设（高度跳变时也不会算错目标）。
    // 每帧检查最后可见项：最后内容被增长推下（底部超安全区）或有内容被推出视口下方
    // （最后可见项不是最后一项，即跟丢）时，滚回锚点；md 异步解析的高度跳变也会在
    // 下一帧被检测到，不存在信号与渲染错位。
    // 只向下校准：内容变矮（流式结束、折叠）时保持当前位置，避免「往回滚」与拉锯。
    // reserve 经 State 传递：下面这个 lambda 只创建一次，直接捕获局部 Int 会一直用首帧的兜底值。
    val reservePxState = rememberUpdatedState(inputBarReservePx)
    val busyState = rememberUpdatedState(isBusy)
    val calibrateToAnchor: suspend () -> Unit = remember(listState) {
        {
            // 无向下滚动空间（内容不满屏或已滚到锚点）：最后内容必然在安全区上方，无需校准。
            if (followBottom && !userScrollGesture && listState.canScrollForward) {
                val layout = listState.layoutInfo
                val lastIndex = layout.totalItemsCount - 1
                if (lastIndex >= 0) {
                    val lastVisible = layout.visibleItemsInfo.lastOrNull()
                    val safeBottom = layout.viewportEndOffset - reservePxState.value
                    // 最后一项被推出视口下方（跟丢）或最后内容底部越过安全区：滚回锚点。
                    // 用户在别处浏览时 followBottom 已为 false，不会走到这里。
                    val lost = lastVisible == null || lastVisible.index < lastIndex
                    val pushedDown = lastVisible != null &&
                        lastVisible.offset + lastVisible.size > safeBottom + AUTO_SCROLL_TOLERANCE_PX
                    if (lost || pushedDown) listState.scrollToItem(lastIndex, Int.MAX_VALUE)
                }
            }
        }
    }

    // 只在「跟随中且内容可能还在动」时逐帧校准。原来是无条件 while(true)，followBottom
    // 为 false 也只 continue、帧回调照旧注册，等于让主线程全程每帧醒一次（空闲也在耗电）。
    LaunchedEffect(listState, messagesReady) {
        if (!messagesReady) return@LaunchedEffect
        snapshotFlow { followBottom && (busyState.value || listState.isScrollInProgress) }
            .collectLatest { active ->
                if (active) {
                    while (true) {
                        withFrameNanos { }
                        calibrateToAnchor()
                    }
                } else {
                    // 收工那一刻内容未必已稳定（md 异步解析往往落在后面），再兜一小段再收手。
                    val deadline = System.nanoTime() + CALIBRATE_TAIL_MS * 1_000_000L
                    while (System.nanoTime() < deadline) {
                        withFrameNanos { }
                        calibrateToAnchor()
                    }
                }
            }
    }

    // 内容变化信号旁路：文本/思考/消息条数变化时立即校准一次，不等下一帧——
    // 与常驻校准循环互为补充，覆盖「无动画帧」的间隙，杜绝跟丢窗口。
    val latestMessageCount = rememberUpdatedState(messages.size)
    LaunchedEffect(listState, messagesReady) {
        if (!messagesReady) return@LaunchedEffect
        snapshotFlow {
            Triple(displayStreamingText?.length, displayStreamingReasoning?.length, latestMessageCount.value)
        }.collect { calibrateToAnchor() }
    }

    // 键盘几何变化信号旁路（#290）：统一为「拉起与回弹」。
    // - 原本在底部跟随：键盘弹起 / 收起只校准到底部锚点，不改变阅读位置；
    // - 正在翻历史（followBottom=false）：按键盘高度平移视口，键盘弹起内容整体上移、
    //   收起再按同一 delta 回弹，避免输入框直接盖住当前阅读内容，也不强制滚到底。
    // 常驻校准循环只认 busy / 拖拽，idle 时不会启动，所以这里单独监听 ime inset。
    LaunchedEffect(listState, messagesReady) {
        if (!messagesReady) return@LaunchedEffect
        var lastImeBottomPx = imeBottomPx
        snapshotFlow { imeBottomPx }
            .distinctUntilChanged()
            .collect { now ->
                val delta = now - lastImeBottomPx
                lastImeBottomPx = now
                if (delta == 0) return@collect
                if (followBottom && !userScrollGesture) {
                    calibrateToAnchor()
                } else if (!followBottom) {
                    // LazyColumn 正 delta 向列表后方滚，内容整体上移；收起时负 delta 回弹。
                    runCatching { listState.scrollBy(delta.toFloat()) }
                }
            }
    }

    val sendMessage: () -> Unit = {
        val text = inputText.trim()
        if (text.isNotEmpty() || pendingAttachments.isNotEmpty()) {
            val attachments = pendingAttachments
            val modelSupportsVision = activeModelMetadata?.supportsVision == true
            val promptAttachments = if (modelSupportsVision) attachments.filterNot { it.isImage } else attachments
            val modelRequest = appendAttachmentsToRequest(context, text, promptAttachments)
            val images = if (modelSupportsVision) attachments.toAgentImages() else emptyList()
            // 统一走队列：AI 忙时入队（等本轮结束后自动发送下一条），空闲时直接发送。
            // 斜杠命令在 ViewModel 内（agent workflow 之前）分流执行，无需在此区分。
            viewModel.enqueueAgentRequest(
                request = text,
                modelRequest = modelRequest,
                currentFile = currentFile,
                selectedCode = selectedCode,
                projectRoot = projectRoot,
                inputImages = images,
                inputAttachments = attachments.toAgentAttachments()
            )
            viewModel.clearInputDraft()
            viewModel.clearPendingAttachments()
            followBottom = true
            scope.launch {
                kotlinx.coroutines.delay(0)
                snapToBottom()
            }
            // 走到这说明请求已成功提交到发送流程（enqueue 未抛异常）。此时被优化前的旧草稿
            // 已无恢复意义，清除撤销快照以免撤销按钮常驻。放在 enqueue 之后：若 enqueue 抛异常，
            // 则保留快照，用户仍可撤回优化前草稿（失败路径由 ViewModel 的发送失败事件处理，不走到这里）。
            viewModel.clearUndoOptimize()
        }
    }

    // 高亮消息短暂展示后自动清除（定位跳转后方便确认）。
    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(2600)
            viewModel.clearHighlightedMessage()
        }
    }

    // 切换会话 / 打开搜索命中：优先定位到目标消息，否则贴底并恢复跟随。
    LaunchedEffect(currentSessionId, messagesReady, pendingScroll, chatItems) {
        if (!messagesReady) return@LaunchedEffect
        val pending = pendingScroll
        if (pending != null && pending.first == currentSessionId) {
            val index = findChatMessageIndex(chatItems, pending.second)
            if (index >= 0) {
                // 等一帧让 LazyColumn 按新会话完成重组，再瞬移到目标消息。
                withFrameNanos { }
                followBottom = false
                listState.scrollToItem(index)
                positionedSession = currentSessionId
                viewModel.consumePendingScroll()
            } else if (!messagesState.hasMore) {
                // 全部消息已加载仍找不到（消息可能已被删除）：放弃，避免卡在待定位态。
                viewModel.consumePendingScroll()
            }
            return@LaunchedEffect
        }
        if (positionedSession != currentSessionId) {
            // 等一帧让 LazyColumn 按新会话完成重组，再滚到锚点（maxScroll）。
            withFrameNanos { }
            snapToBottom()
            positionedSession = currentSessionId
            followBottom = true
        }
    }

    // 展开/收起一条 item（工具卡片、工具分组头）之后**不做任何主动滚动**：就地展开、就地收起，
    // 视口一动不动；只暂停贴底跟随（用户滚回底部时由 isAtBottom 监测自动恢复）。
    //
    // 从前这里会按「让 item 底部露出安全区」重定位视口，还带一条「item 完全不可见就 scrollToItem」
    // 的兜底；卡片比一屏高时前者算出的目标被夹到 0，后者干脆把 item 顶到视口顶——两条路径都会让
    // 被点的那一行整条跳到顶部（概率性出现，取决于点的那一刻布局稳定到哪一帧）。这个跳动比
    // 「展开后底部被输入框挡一点」难接受得多，整段重定位逻辑去掉。
    val onToolItemToggled: () -> Unit = { followBottom = false }

    // 顶部快到头时加载更多历史。绝不能把 firstVisibleItemIndex 作为组合期读取的 effect key：
    // fling 中 index 每跨一个 item 就变一次，会让整个 AIChatPanel 大函数随之重组、连带全部可见
    // item 重组，是快速滚动掉帧（进而 fling 补偿跳变、抽搐）的主要放大器。改为在协程内用
    // snapshotFlow 观察 index，组合体完全不读它。
    // 触发信号里带上分页上限：消息按条数分页，一轮长过程折叠后整页补载可能一个可见项都不增加，
    // index 不再变化；只监听 index 会卡在这里，要用户上下晃动才能再触发一页。
    // 上限纳入信号后，每页补载完成都会重新判断，仍在顶部就连续补载。
    val latestMessagesState = rememberUpdatedState(messagesState)
    LaunchedEffect(listState, messagesReady) {
        if (!messagesReady) return@LaunchedEffect
        snapshotFlow {
            val ms = latestMessagesState.value
            Triple(listState.firstVisibleItemIndex <= 3 && ms.hasMore && !ms.isLoadingMore, ms.sessionId, ms.limit)
        }
            .distinctUntilChanged()
            .collect { (shouldLoad, _, _) ->
                if (shouldLoad) viewModel.loadMoreMessages()
            }
    }

    val connectionState = settingsViewModel?.connectionState?.collectAsStateWithLifecycle()?.value
    // 顶栏「SSH: 未连接 / ↑↓」只看当前激活 profile 的真实类型，不再看可能过期的 execution_mode。
    // 内置 Alpine 等本地 rootfs 永远不显示这一行；只有 RemoteSsh 才渲染。
    val activeProfileId = settingsViewModel?.activeProfileId?.collectAsStateWithLifecycle()?.value
    val allProfiles = settingsViewModel?.profiles?.collectAsStateWithLifecycle()?.value.orEmpty()
    // 激活 id 在列表中找不到时按本地内置容器处理，绝不回退到列表第一项：列表首项可能是用户
    // 建的自定义远程 profile，回退过去会让本地模式凭空渲染远程顶栏（#414 回归）。
    val activeProfile = allProfiles.firstOrNull { it.id == activeProfileId }
        ?: ContainerProfile.BUILTIN_ALPINE
    val isRemote = activeProfile.rootfsSource is RootfsSource.RemoteSsh
    // 顶栏「SSH + TokenStats」只在远程 profile 且连接真正建立后显示。远程未连接时由消息区的
    // RemoteConnectingPlaceholder 承担提示，避免空会话/本地模式顶部常驻一条「SSH: 未连接」。
    val showRemoteStatus = isRemote &&
        connectionState == com.aiverse.feature.agent.domain.container.ConnectionState.CONNECTED

    val markdownImageTransformer = remember(viewModel.fileAccess) {
        MarkdownImageTransformer(viewModel.fileAccess)
    }
    val imageViewerState = rememberImageViewerState()
    val viewerDecodeSpec = rememberViewerDecodeSpec()
    val viewerImageContext = LocalContext.current
    val viewerImageLoader = viewerImageContext.appImageLoader
    val chatImageLoad = remember(viewModel.fileAccess, viewerDecodeSpec, viewerImageLoader) {
        chatImageLoader(
            viewerImageContext,
            viewerImageLoader,
            viewModel.fileAccess,
            viewerDecodeSpec.maxEdge,
            viewerDecodeSpec.maxPixels
        )
    }
    // 应用内音视频播放器（issue #91）：取源统一走 FileAccessProvider.copyToLocal，远程 SSH 会先下载。
    val mediaViewerState = rememberMediaViewerState()
    val mediaFileResolve = remember(viewModel.fileAccess) { mediaFileResolver(viewModel.fileAccess) }
    // 应用内 PDF 查看器（issue #176）：取源同走 FileAccessProvider.copyToLocal，远程 SSH 先整份下载。
    val pdfViewerState = rememberPdfViewerState()
    val pdfFileResolve = remember(viewModel.fileAccess) { pdfFileResolver(viewModel.fileAccess) }

    // 文件卡片点击：可预览文档（md / html / txt 等）弹「预览 / 用其他应用打开」；
    // 其余非图片直接系统打开。重取/拷贝需要在 IO 线程跑（远程模式要下载），故由这里注入协程。
    var attachmentSheet by remember { mutableStateOf<AgentAttachment?>(null) }
    val attachmentOpener = remember(viewModel.fileAccess, context) {
        AttachmentOpener { attachment ->
            when {
                isChatPreviewableDocument(attachment.fileName, attachment.mimeType) -> attachmentSheet = attachment
                isPdfFile(attachment.fileName, attachment.mimeType) -> pdfViewerState.show(
                    pdfViewerRequest(attachment.fileName, attachment.containerPath, attachment.localPath)
                )
                else -> scope.launch { openSentAttachment(context, attachment, viewModel.fileAccess) }
            }
        }
    }

    // 过程始终按独立列表项组合，追加工具时不切换布局结构。
    @Composable
    fun RenderChatItem(item: ChatRenderItem) {
        val header = item.turnHeader
        val group = item.toolGroup
        when {
            header != null -> {
                TurnCollapseHeader(
                    running = header.running,
                    durationMs = header.endMessageId?.let { taskDurations[it] },
                    expanded = header.expanded,
                    onToggle = {
                        viewModel.setTurnExpanded(header.key, !header.expanded)
                        onToolItemToggled()
                    }
                )
            }
            item.contentType == REASONING_CONTENT_TYPE -> {
                // 助手的思考抽为过程项：展开态交给宿主持久化，划出视口/切页返回仍保持。
                ReasoningBubble(
                    text = item.message.reasoning.orEmpty(),
                    cache = markdownCache,
                    durationMs = reasoningDurations[item.message.id],
                    expandedOverride = reasoningOverrideSnapshot[item.message.id],
                    defaultExpanded = autoExpandReasoning,
                    onExpandedChange = {
                        viewModel.setReasoningExpanded(item.message.id, it)
                        onToolItemToggled()
                    },
                    scrollState = viewModel.reasoningScrollStates.getOrPut(item.message.id) { newReasoningScrollState() },
                )
            }
            group != null -> {
                ToolCallGroupHeader(
                    count = group.size,
                    running = group.any { it.id in runningToolIds || it.isToolRunning(null) },
                    expanded = item.groupExpanded,
                    onToggle = {
                        viewModel.setToolExpanded(item.key, !item.groupExpanded)
                        onToolItemToggled()
                    }
                )
            }
            else -> {
                val message = item.message
                val live = runningTool.firstOrNull { it.messageId == message.id }?.text
                // 定位跳转后的短暂高亮：命中消息背景渐变淡出，方便确认位置。
                val highlighted = message.id == highlightedMessageId
                val highlightColor by animateColorAsState(
                    targetValue = if (highlighted) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 300),
                    label = "message-highlight"
                )
                // 用 Column 让回复正文与错误气泡上下顺序排列（Box 会层叠导致错误卡片压住正文，issue #86），高亮背景保留。
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(highlightColor, RoundedCornerShape(Radius.md))
                ) {
                CompositionLocalProvider(LocalTtsController provides viewModel.ttsController) {
                AgentMessageItem(
                    message = message,
                    showActions = message.id in actionableMessageIds,
                    speakable = message.id in speakableMessageIds,
                    liveOutput = live,
                    markdownCache = markdownCache,
                    contentSlice = item.slice,
                    isChunkHeader = item.isChunkHeader,
                    isChunkFooter = item.isChunkFooter,
                    // 该消息仍在生成中（AI 思考/流式）：隐藏朗读按钮，回答完毕才显示。
                    messageInProgress = isBusy && message.id == messages.lastOrNull()?.id,
                    // 整轮回复仍在进行中（turnInProgress）：整轮期间隐藏所有朗读按钮，待整轮结束才显示。
                    turnBusy = turnInProgress,
                    reasoningVisible = item.reasoningVisible,
                    contentPadding = if (item.groupMember) ToolGroupMemberPadding else PaddingValues(0.dp),
                    onRewindClick = { viewModel.openRewindMenu(it) },
                    onMoreClick = { messageForMenu = it },
                    toolExpandedOverride = toolGroupOverrideSnapshot[message.id],
                    onToolExpandedChange = { isExpanded -> viewModel.setToolExpanded(message.id, isExpanded) },
                    onToolToggle = onToolItemToggled,
                    reasoningExpandedOverride = reasoningOverrideSnapshot[message.id],
                    reasoningDefaultExpanded = autoExpandReasoning,
                    onReasoningExpandedChange = {
                        viewModel.setReasoningExpanded(message.id, it)
                        onToolItemToggled()
                    },
                    reasoningDurationMs = reasoningDurations[message.id],
                    taskDurationMs = taskDurations[message.id],
                    turnUsage = turnUsages[message.id],
                    turnSpeed = if (showTurnSpeedStats) turnSpeeds[message.id] else null,
                    entryDelayMs = messageEntryDelays[message.id]
                )
                // Issue #55/#237：失败错误落在对应消息下方（仅分块末块渲染一次），随消息流滚动；
                // #237 起该 messageId 也可能是「触发失败的用户消息」id（见 AgentUIState.Error.messageId）。
                if (item.isChunkFooter) {
                    messageErrors[message.id]?.let { errorText ->
                        ErrorBubble(
                            message = errorText,
                            onDismiss = { viewModel.dismissMessageError(message.id) }
                        )
                    }
                }
                }
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalMarkdownImageTransformer provides markdownImageTransformer,
        LocalImageViewer provides imageViewerState,
        LocalMediaViewer provides mediaViewerState,
        LocalChatFileAccess provides viewModel.fileAccess,
        LocalAttachmentOpener provides attachmentOpener,
        LocalSubAgentCardHost provides SubAgentCardHost(
            states = subAgentCards,
            onOpen = { id -> viewModel.selectSession(id) },
            onStop = { id -> viewModel.stopAgentSession(id) }
        )
    ) {
        Scaffold(
        // 背景图启用时容器透明，让下层 ChatBackground（背景图+蒙版）透出（issue #75）；
        // 未启用时保持实色背景，与无背景图时的既有视觉一致。防透字由内容层顶/底渐隐负责（issue #269）。
        containerColor = if (chatBackgroundEnabled) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.background
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(
            modifier = modifier
                .fillMaxSize()
        ) {
        // 大屏正文列限宽居中：铺满整个平板宽度会让一行文字过长、气泡横跨全屏，读起来很累。
        // 窄窗下 readableContentMaxWidth() 返回 Dp.Unspecified，widthIn 不产生任何约束。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = readableContentMaxWidth())
                .fillMaxSize()
        ) {
            val t = LocalUIDensityTokens.current
            // 内容层：消息列表延伸到屏幕底部，输入框悬浮其上，滚动时卡片可滑入输入框后面
            // 顶/底渐隐（issue #269）：用一个离屏层 + BlendMode.DstIn 同时擦除内容本身的顶部与底部，
            // 替代原先「顶栏渐变 scrim + 输入框颜色蒙版」两套铺色逻辑。顶栏与输入框是本 Column 的
            // 兄弟节点、在其之后绘制，不会被擦除。
            // P4：渐变的起止偏移（startY/endY）直接烘焙进 brush，draw 阶段不再新建 brush、只复用缓存。
            // 注意 startY/endY 是 Brush.verticalGradient 的参数（DrawScope.drawRect 并无此参数），
            // 因此这里在组合期用 LocalDensity 换算像素并缓存；顶栏实测高度 / 输入区留白变化时才重建。
            val density = LocalDensity.current
            // 顶部：屏幕顶端全透明 → 顶栏下沿(+一小段缓冲)恢复不透明，滚进来的内容越靠上越淡；
            // 缓冲用密度 token（标准档 4~8dp 区间）避免硬边，不引入新私有 dp。
            val headerPx = if (headerHeightPx > 0f) headerHeightPx
            else with(density) { chatHeaderBottomReserveDp.toPx() }
            // 渐隐到顶栏下沿 + 缓冲恢复不透明：缓冲值参与密度缩放，边界随顶栏实测高度变化重建。
            val topEndPx = with(density) { headerPx + t.sm.toPx() }
            val topFadeBrush = remember(topEndPx) {
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0f),
                    topEndPx to Color.Black.copy(alpha = 1f)
                )
            }
            // P3：按需离屏。全屏 CompositingStrategy.Offscreen 每帧都要一块全屏缓冲，成本高。
            // 滚动中恒启用，保证滚进顶/底带的内容始终被淡出；只有内容同时贴顶且贴底
            //（无滚动空间 / 已滚到两端、没有内容落在渐隐带里）时才跳过离屏。
            // 长对话停在中间时两端都有内容，fadeActive 仍为 true，这是正确行为，不是漏优化。
            val fadeActive = headerHeightPx <= 0f || listState.isScrollInProgress || !isAtTop || !isAtBottom
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { if (fadeActive) compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        if (!fadeActive) return@drawWithContent
                        if (size.height <= 0f) return@drawWithContent
                        // 只画到渐隐带内，减少一次全屏 overdraw。
                        drawRect(
                            brush = topFadeBrush,
                            size = Size(size.width, topEndPx.coerceAtMost(size.height)),
                            blendMode = BlendMode.DstIn
                        )
                        // 底部：擦除方向相反，输入框上沿仍不透明 → 屏幕最底(含导航栏/手势条)全透明，
                        // 滑入输入区的内容被擦除。范围沿用 inputBarReservePx（已含悬浮层实测高度 + 键盘跟随），
                        // 终点画到 size.height，导航栏那条区域落在全透段内，绝不露内容。
                        // P2：小屏 + 键盘弹起 + 顶部横幅（上传/插件更新）同时展开时，inputBarReservePx 可能
                        // 吃掉几乎整列高度。此时既不能留负数起点（渐变区间被拉满），也不能从 0 起画（整列
                        // 被淡到几乎看不见），而是直接放弃底部渐隐：没有可读的正文区，渐隐也守不住任何内容。
                        val bottomTop = size.height - inputBarReservePx.toFloat()
                        if (bottomTop > topEndPx) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    bottomTop to Color.Black.copy(alpha = 1f),
                                    size.height to Color.Black.copy(alpha = 0f)
                                ),
                                topLeft = Offset(0f, bottomTop),
                                size = Size(size.width, size.height - bottomTop),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
            ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    // 点消息区空白处收起光标与输入法（#510）：Compose 不像原生 View 体系那样
                    // 因点击非可聚焦区域自动清焦点，需要手动补。子元素的 clickable 先消费 down，
                    // 消息内按钮、复制与长按选词不受影响。
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                            }
                        )
                    }
            ) {
                if (!messagesReady) {
                    // 远程模式连接未就绪时显示连接状态占位，避免空白或旧工作区记录闪烁
                    if (isRemote && connectionState != null && connectionState != com.aiverse.feature.agent.domain.container.ConnectionState.CONNECTED) {
                        RemoteConnectingPlaceholder(state = connectionState)
                    } else if (showMessagesLoading) {
                        // 本地模式读库偏慢时的占位：以前这里什么都不画，切会话会先闪一下空白。
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (messages.isEmpty()) {
                    WelcomeState(
                        bottomReserve = with(LocalDensity.current) { inputBarReservePx.toDp() },
                        modifier = Modifier.fillMaxSize(),
                        welcomeEntries = welcomeEntries,
                        onNavigateToTerminal = onNavigateToTerminal,
                        onNavigateToGit = onNavigateToGit,
                        onNavigateToBrowser = onNavigateToBrowser,
                        onNavigateToHistory = onNavigateToHistory,
                        onFillPrompt = { prompt ->
                            // 仅当输入框为空时填入提示词（不自动发送）。
                            if (inputText.isBlank()) {
                                viewModel.updateInputDraft(prompt)
                            }
                        },
                        pluginEntries = welcomePluginEntries,
                        pluginLanguageTag = pluginLanguageTag,
                        onOpenPluginPage = openPluginPage,
                        onRunPluginAction = runPluginAction
                    )
                } else {
                    val t = LocalUIDensityTokens.current
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(userScrollConnection)
                            .pointerInput(listState) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    pointerDown = true
                                    try {
                                        do {
                                            val event = awaitPointerEvent(PointerEventPass.Final)
                                        } while (event.changes.any { it.pressed })
                                    } finally {
                                        pointerDown = false
                                    }
                                }
                            },
                        contentPadding = PaddingValues(
                            start = t.lg,
                            end = t.lg,
                            // 顶部预留悬浮顶栏高度（issue #194）：列表延伸到顶栏区域，
                            // 首条消息停在顶栏下方，滚动时内容可从顶栏底下穿过。
                            // 顶栏高度之外只留 8dp 呼吸空间，避免副标题到首条消息留白偏大（issue #343）。
                            top = headerReserveDp + t.sm,
                            bottom = with(LocalDensity.current) { inputBarReservePx.toDp() }
                        )
                    ) {
                        itemsIndexed(chatItems, key = { _, item -> item.key }, contentType = { _, item -> item.contentType }) { _, item ->
                            RenderChatItem(item)
                        }
                        // 无法关联到具体回复的失败（失败发生在任何助手内容产出前，如鉴权/连接失败）：
                        // 渲染在当前会话消息流末尾，同样可折叠/复制/关闭（Issue #55）。
                        // item 恒久挂载、内容用 AnimatedVisibility 增删，避免 totalItemsCount 突变导致视口上跳。
                        val unattachedErrorText = unattachedErrors[currentSessionId]
                        item(key = TRAILING_KEY_ERROR, contentType = "trailingError") {
                            val lastErrorText = rememberLastNonNull(unattachedErrorText)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = unattachedErrorText != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                lastErrorText?.let { text ->
                                    ErrorBubble(
                                        message = text,
                                        onDismiss = {
                                            currentSessionId?.let { viewModel.dismissUnattachedError(it) }
                                        }
                                    )
                                }
                            }
                        }
                        // 阻塞式确认面板内嵌进会话流：权限 / askUserQuestion / 计划审批三类必须等用户确认
                        // 才能继续的面板，渲染在最后一条消息之后、尾巴 item 之前，作为可滚动内容的一部分。
                        // 键盘弹起时列表可滚动，面板不再与输入框争固定高度（旧的底部悬浮层会把按钮压瘪）。
                        // 排序固定为 权限 → 询问 → 计划：权限是工具执行的安全闸门优先级最高，
                        // askUserQuestion 往往是回答后立刻触发的下一道闸门，计划审批发生在整轮计划完成后、最靠后。
                        // item 恒久挂载、内容用 AnimatedVisibility 增删：totalItemsCount 不突增突减，
                        // 不会把 firstVisibleItemIndex 向下 clamp 导致视口上跳（与尾巴 item 同一考虑）。
                        // 非阻塞展示（StatusBanner / UploadingBanner / 待办 / 数据面板）仍留在底部悬浮层，不动。
                        item(key = TRAILING_KEY_PERMISSION, contentType = "blockingPanel") {
                            val permissionForPanel = rememberLastNonNull(pendingPermission)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = pendingPermission != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                permissionForPanel?.let { request ->
                                    ToolPermissionPanel(
                                        request = request,
                                        onChoice = { choice -> viewModel.resolveToolPermission(request.id, choice) },
                                        sessionTitle = pendingPermissionSessionTitle,
                                        forceCollapse = dashboardCollapseActive,
                                        isScrolling = listState.isScrollInProgress
                                    )
                                }
                            }
                        }
                        item(key = TRAILING_KEY_QUESTION, contentType = "blockingPanel") {
                            // pendingQuestion 已由 ViewModel 按 currentSessionId 过滤（当前会话队首问题）。
                            // 显示内容按 question.id 去重（[rememberLastNonNullKeyed]），
                            // 避免 resolve 后的退出动画期间快速写入下一道问题时复用旧内容反复弹。
                            val questionForPanel = rememberLastNonNullKeyed(
                                key = pendingQuestion?.id,
                                value = pendingQuestion
                            )
                            androidx.compose.animation.AnimatedVisibility(
                                visible = pendingQuestion != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                questionForPanel?.let { question ->
                                    AskUserQuestionPanel(
                                        question = question,
                                        onConfirm = { answer ->
                                            // 面板可能在退出动画中仍短暂展示已消费的旧问题：
                                            // 仅当它仍是当前会话队首时才回传答案，防止误答下一道或他会话的问题。
                                            if (pendingQuestion?.id == question.id) {
                                                viewModel.resolveUserQuestion(question.id, answer)
                                            }
                                        },
                                        // 「补充」：未选预设选项，稍后补充——保持 SUPPLEMENT 语义
                                        onSkip = {
                                            if (pendingQuestion?.id == question.id) {
                                                viewModel.resolveUserQuestion(
                                                    question.id,
                                                    UserQuestionAnswer(emptyList(), QuestionResolution.SUPPLEMENT)
                                                )
                                            }
                                        },
                                        // 「忽略」：直接结束本次提问，工具以「被忽略」语义结束
                                        onIgnore = {
                                            if (pendingQuestion?.id == question.id) {
                                                viewModel.resolveUserQuestion(
                                                    question.id,
                                                    UserQuestionAnswer(emptyList(), QuestionResolution.IGNORED)
                                                )
                                            }
                                        },
                                        sessionTitle = pendingQuestionSessionTitle,
                                        forceCollapse = dashboardCollapseActive
                                    )
                                }
                            }
                        }
                        item(key = TRAILING_KEY_PICKER, contentType = "blockingPanel") {
                            val pickerForPanel = rememberLastNonNull(pendingPicker)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = pendingPicker != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                pickerForPanel?.let { picker ->
                                    AskPickerPanel(
                                        request = picker,
                                        onConfirm = { selected ->
                                            if (pendingPicker?.id == picker.id) {
                                                viewModel.resolvePicker(
                                                    picker.id,
                                                    PickerAnswer(selected = selected)
                                                )
                                            }
                                        },
                                        onCancel = {
                                            if (pendingPicker?.id == picker.id) {
                                                viewModel.resolvePicker(
                                                    picker.id,
                                                    PickerAnswer(canceled = true)
                                                )
                                            }
                                        },
                                        forceCollapse = dashboardCollapseActive
                                    )
                                }
                            }
                        }
                        item(key = TRAILING_KEY_PLAN, contentType = "blockingPanel") {
                            val planApprovalSessionTitle by viewModel.pendingPlanApprovalSessionTitle
                                .collectAsStateWithLifecycle()
                            val planForPanel = rememberLastNonNull(planApproval)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = planApproval != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                planForPanel?.let { state ->
                                    PlanApprovalPanel(
                                        state = state,
                                        onApprove = { viewModel.approvePlanAndBuild(state.id) },
                                        onRefine = { viewModel.refinePlan(state.id) },
                                        forceCollapse = dashboardCollapseActive,
                                        sessionTitle = planApprovalSessionTitle
                                    )
                                }
                            }
                        }
                        val reasoning = displayStreamingReasoning
                        val showReasoning = reasoning?.hasVisibleContent() == true
                        // 忙碌状态指示器：在没有正文/思考流式输出、未在压缩、未被权限弹窗或询问挂起时展示。
                        // 工具正在执行或模型正在准备工具时，文案会由 thinkingLabel 动态呈现为对应场景（如「正在读取文件」）；
                        // 既无流式又无具体工具时兜底显示「正在思考」。
                        val showToolPreparation = shouldShowToolPreparation(
                            preparingTool = preparingTool,
                            isBusy = isBusy,
                            isCompacting = isCompacting,
                            awaitingUserInput = pendingPermission != null || pendingQuestion != null,
                        )
                        val showThinking = !showReasoning && !showStreaming && !isCompacting && isBusy && pendingPermission == null && pendingQuestion == null
                        val showRetrying = retryState != null && isBusy && !isCompacting && !showStreaming && !showReasoning
                        val showKeySwitched = keySwitchState != null && isBusy && !isCompacting && !showStreaming && !showReasoning
                        val showQueued = requestQueueState != null && isBusy && !isCompacting && !showStreaming && !showReasoning
                        val tailKind = when {
                            showStreaming -> TailKind.STREAMING
                            isCompacting -> TailKind.COMPACTING
                            showQueued -> TailKind.QUEUED
                            showKeySwitched -> TailKind.KEY_SWITCHED
                            showRetrying -> TailKind.RETRYING
                            showThinking -> TailKind.THINKING
                            else -> TailKind.NONE
                        }
                        // 尾巴 item：思考气泡与状态尾巴合并进同一个永久挂载的 item，二者都不按状态增删。
                        // 思考开始/结束或流式开始/结束若让 totalItemsCount 突增突减，LazyColumn 会把
                        // firstVisibleItemIndex 向下 clamp → 视口上跳（旧症状2根因）。item 数量恒为 1，
                        // anchor 不会被 clamp：showReasoning 时渲染思考气泡（内部自带折叠），否则为空；
                        // tailKind 为 NONE 时尾巴为空 Box（0 高度）。流结束落库后跟随 effect 会把新消息贴底。
                        // key 必须带 tailKind：固定 key + 固定 contentType 时 Compose 会把这一个 item
                        // 当成「没变」而复用旧的测量结果。上下文超限触发自动压缩恢复时，流式思考项的
                        // messageId 会被换新，旧项消失、新项在它位置插入，沿用旧测量会把这条状态提示
                        // 永久卡在列表底部，直到页面重建才恢复。把 tailKind 编进 key/contentType，
                        // 状态一变就重建该节点。
                        item(key = TRAILING_KEY_ACTIVE_PREFIX + tailKind, contentType = "tail:$tailKind") {
                            Column {
                                if (showReasoning) {
                                    // 流式实时：默认收起，折叠行跟着正在写的那一行滚动；点开看全文
                                    val reasoningLive = reasoningTiming != null && reasoningTiming?.second == null &&
                                        !showStreaming && preparingTool == null
                                    ReasoningBubble(
                                        text = typewriterReasoningText,
                                        cache = markdownCache,
                                        showTimer = reasoningLive,
                                        durationMs = reasoningTiming?.let { (start, end) -> end?.minus(start) },
                                        timerStartMs = reasoningTiming?.first,
                                        preRendered = true,
                                        sessionKey = currentSessionId,
                                        live = reasoningLive,
                                        expandedOverride = currentSessionId?.let {
                                            reasoningOverrideSnapshot[viewModel.streamingReasoningKey(it)]
                                        },
                                        defaultExpanded = autoExpandReasoning,
                                        onExpandedChange = { expanded ->
                                            currentSessionId?.let {
                                                viewModel.setReasoningExpanded(viewModel.streamingReasoningKey(it), expanded)
                                            }
                                            onToolItemToggled()
                                        },
                                        scrollState = currentSessionId?.let { sid ->
                                            viewModel.reasoningScrollStates.getOrPut(viewModel.streamingReasoningKey(sid)) { newReasoningScrollState() }
                                        } ?: newReasoningScrollState(),
                                        streamingCacheKey = lastStreamingAssistant?.messageId?.let { "$it:reasoning" },
                                    )
                                }
                                when (tailKind) {
                                    TailKind.THINKING -> ThinkingBubble(label = thinkingLabel)
                                    TailKind.QUEUED -> ThinkingBubble(
                                        label = stringResource(R.string.chat_status_request_queued, requestQueueState?.requestsAhead ?: 1)
                                    )
                                    TailKind.STREAMING -> StreamingBubble(
                                        text = typewriterRenderText,
                                        cache = markdownCache,
                                        streamingCacheKey = lastStreamingAssistant?.messageId?.let { "$it:content" },
                                    )
                                    TailKind.COMPACTING -> CompactionProgressBubble()
                                    TailKind.RETRYING -> {
                                        val rs = retryState
                                        if (rs != null) RetryingBubble(rs.attempt, rs.maxRetries, rs.error) else Box(Modifier)
                                    }
                                    TailKind.KEY_SWITCHED -> {
                                        val ks = keySwitchState
                                        if (ks != null) KeySwitchedBubble(ks.newIndex, ks.total) else Box(Modifier)
                                    }
                                    TailKind.NONE -> Box(Modifier)
                                }
                                // 工具参数仍在生成时，保留的思考或正文不能遮掉进度反馈。
                                if (showToolPreparation && (tailKind == TailKind.NONE || tailKind == TailKind.STREAMING)) {
                                    ThinkingBubble(label = thinkingLabel)
                                }
                            }
                        }
                    }
                }
            }
            } // 内容层结束

            // 悬浮顶栏（issue #194）：不再占用 Scaffold topBar 槽位，改为叠加在消息列表上方，
            // 列表顶部 contentPadding 已预留其高度，滚动时内容可从顶栏底下穿过（与输入框表现一致）。
            // issue #269：顶栏默认不铺任何颜色，也不再随滚动整体淡出。原先的渐变 scrim 与把整块顶栏
            // 淡到 0.4 的 headerAlpha 会发白发糊、标题跟着变淡，现已全部删除；顶栏标题/图标/胶囊
            // 始终保持原色，滚过的消息改由内容层的顶部渐隐负责淡出（见上方内容层 drawWithContent）。
            // 这里仅保留一个透明容器用于测量顶栏真实高度（headerHeightPx），驱动内容渐隐顶部边界。
            // 可选着色：默认不铺色；仅当插件声明 topBarColor 时铺一层全强度纯色（不渐变、不随滚动淡出），
            // 避免回到 issue #269 的发白蒙版。
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // 顶栏空白处只消费点击、不消费拖动：避免点击穿透到下层被遮住的消息按钮（#339）；
                    // detectTapGestures 不拦截竖滑，列表仍可在顶栏区域上下滚动（#194 观感不变）。
                    // 点击同时收起光标与输入法，与点消息区空白处一致（#510）。
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                            }
                        )
                    }
                    .onSizeChanged { headerHeightPx = it.height.toFloat() }
            ) {
            Column(modifier = Modifier.fillMaxWidth()) {
            ChatHeader(
                sessionTitle = sessionTitle,
                modelName = activeProvider?.effectiveModel,
                inputTokens = sessionInputTokens,
                outputTokens = sessionOutputTokens,
                onOpenDrawer = {
                    keyboardController?.hide()
                    onOpenDrawer()
                },
                onNewChat = { viewModel.newSession() },
                onNavigateToTerminal = onNavigateToTerminal,
                onNavigateToGit = onNavigateToGit,
                onNavigateToBrowser = onNavigateToBrowser,
                currentMode = currentMode,
                onToggleMode = { viewModel.setSessionMode(it) },
                connectionState = connectionState?.takeIf { showRemoteStatus },
                showMenuButton = showMenuButton,
                terminalActive = terminalActive,
                gitActive = gitActive,
                browserActive = browserActive,
                sessionId = currentSessionId,
                onRenameSession = { id, title -> viewModel.renameSession(id, title) },
                providerId = activeProvider?.id.orEmpty(),
                providers = providers,
                modelMetadata = modelMetadata,
                onSelectModel = { p, m -> viewModel.setSessionProviderModel(p, m) },
                runModelTest = settingsViewModel?.let { svm -> { p, m -> svm.runModelTest(p, m) } },
                tokenProgress = contextTokenProgress,
                tokenEstimated = contextTokenEstimated,
                contextUsageDetail = contextUsageDetail,
                compactionThresholdPercent = compactionThresholdPercent,
                onCompactContext = { viewModel.compactCurrentSession() },
                onOpenMessageTimeline = { showMessageTimeline = true },
                currentRole = currentRole,
                onOpenRoleSwitcher = { showRoleSwitcher = true },
                reasoningEffortLabel = reasoningEffortLabel,
                pluginHeaderEntries = headerPluginEntries,
                pluginLanguageTag = pluginLanguageTag,
                onOpenPluginPage = openPluginPage,
                onRunPluginAction = runPluginAction,
                topBarColor = pluginTopBarBackground()
            )
            // 子代理状态行（issue #43）挂在顶栏容器里，而不是内容层顶部：
            // 顶栏自 #194 起悬浮在内容之上，放在内容层会被整条盖住，看起来像被删掉了。
            // 放进顶栏容器后高度参与 headerHeightPx 实测，消息列表的顶部留白会自动排到它下面。
            if (currentSubAgentStates.isNotEmpty()) {
                val subAgentAlpha by animateFloatAsState(
                    targetValue = if (listState.isScrollInProgress) 0.4f else 1f,
                    animationSpec = tween(200),
                    label = "sub-agent-row-alpha"
                )
                SubAgentStatusRow(
                    states = currentSubAgentStates,
                    onOpen = { id -> viewModel.selectSession(id) },
                    onStop = { id -> viewModel.stopAgentSession(id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            top = Spacing.xs,
                            bottom = Spacing.xs
                        )
                        .graphicsLayer { alpha = subAgentAlpha }
                )
            }
            } // 顶栏容器内容 Column 结束
            } // 顶栏透明容器 Box 结束（默认不铺色，仅测量 headerHeightPx；插件声明时才铺色）

            // 悬浮层：错误气泡 / 面板 / 输入框（原先的底部颜色蒙版已删，防透字改由内容层底部渐隐负责）
            val floatingPanelAlpha by animateFloatAsState(
                targetValue = if (listState.isScrollInProgress) 0.4f else 1f,
                animationSpec = tween(200),
                label = "floating-panel-alpha"
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // 实测悬浮层实际高度作为滚动留白，横幅/面板/输入框任何形态都不遮挡最后一条
                    .onGloballyPositioned { if (it.size.height > 0) floatingLayerHeightPx = it.size.height }
            ) {

            // 退场动画期间 uploadingCount 已归零，直接读会淡出一个「正在上传 0 个文件」，
            // 与 StatusBanner 同样用非空记忆值兜住退场。
            val lastUploadingCount = rememberLastNonNull(uploadingCount.takeIf { it > 0 })
            AnimatedVisibility(
                visible = uploadingCount > 0,
                modifier = Modifier.graphicsLayer { alpha = floatingPanelAlpha },
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                lastUploadingCount?.let { UploadingBanner(count = it) }
            }

            // 插件「待升级」提示条：与 UploadingBanner 同在底部非阻塞悬浮层，不遮挡输入框。
            AnimatedVisibility(
                visible = pluginUpdateCount > 0,
                modifier = Modifier.graphicsLayer { alpha = floatingPanelAlpha },
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                PluginUpdateBanner(
                    count = pluginUpdateCount,
                    onOpenPlugins = onOpenPlugins,
                    onDismiss = onDismissPluginUpdate
                )
            }

            // 阻塞式确认面板（权限 / askUserQuestion / 计划审批）已内嵌进上方会话流末尾，
            // 不再挤在输入框上方——键盘弹起时它们可随列表滚动，不再被压缩高度。

            // 「优化输入」/「思考档位收敛」Snackbar：显示在输入框上方，不遮挡消息与输入框。
            SnackbarHost(hostState = optimizeSnackbarHostState)

            // 插件 host.tip 提示条：队首一条，关闭/执行动作后自动露出下一条。
            PluginTipBanner()

            ChatInputBar(
                value = inputText,
                onValueChange = viewModel::updateInputDraft,
                onSend = sendMessage,
                enterToSend = settingsViewModel?.enterToSend?.collectAsStateWithLifecycle()?.value ?: false,
                onStop = { viewModel.stopAgent() },
                isBusy = turnInProgress,
                workspaceViewModel = workspaceViewModel,
                hasRunningSessions = { viewModel.hasRunningSessionsInCurrentWorkspace() },
                onSwitchWorkspaceConfirmed = { viewModel.stopAllAndCloseTerminal() },
                activeProvider = activeProvider,
                providers = providers,
                modelMetadata = modelMetadata,
                onSelectModel = { p, m ->
                    viewModel.setSessionProviderModel(p, m)
                },
                currentMode = currentMode,
                onToggleMode = { viewModel.setSessionMode(it) },
                currentGoal = currentGoal,
                onSetGoalPaused = { viewModel.setGoalPaused(it) },
                onClearGoal = { viewModel.clearGoal() },
                reasoningEffort = reasoningEffort,
                onReasoningEffortChange = { viewModel.setSessionReasoningEffort(it) },
                pendingAttachments = pendingAttachments,
                onRemoveAttachment = viewModel::removePendingAttachment,
                canUploadFiles = canUploadFiles,
                canUploadImages = canUploadImages,
                onUploadFile = { filePicker.launch(arrayOf("*/*")) },
                onUploadApp = { showAppUploadSheet = true },
                onUploadImage = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onTakePhoto = ::takePhoto,
                onUploadCanvas = { showSketchCanvas = true },
                slashCommands = slashCommands,
                fileMentionState = fileMentionState,
                onFileMentionOpen = viewModel::requestFileMention,
                onFileMentionDismiss = viewModel::dismissFileMention,
                matchFileMentions = viewModel::matchFileMentions,
                isStoppingPreviousRun = isCancelling,
                queuedRequests = queuedRequests,
                onRemoveQueued = { viewModel.removeQueuedRequest(it) },
                onMoveQueued = { from, to -> viewModel.moveQueuedRequest(from, to) },
                onEditQueued = { queuedEditing = it },
                onInterjectQueued = { viewModel.interjectQueuedRequest(it) },
                dashboardState = currentDashboardState,
                todoItems = currentTodoItems,
                sessionId = currentSessionId.orEmpty(),
                onTodoExpandedChange = { todoExpanded = it },
                forceCollapseDashboard = pendingPermission != null || pendingQuestion != null || planApproval != null || imeVisible,
                onDashboardExpandedChange = { dashboardExpanded = it },
                onRefreshDashboard = {
                    activeProvider?.let {
                        val context = buildDashboardContext(refreshReason = "manual")
                        settingsViewModel?.refreshProviderDashboard(it, context = context, force = true)
                    }
                },
                onRefreshDashboardByButton = {
                    activeProvider?.let {
                        val context = buildDashboardContext(refreshReason = "button")
                        settingsViewModel?.refreshProviderDashboard(it, context = context, force = true)
                    }
                },
                isScrolling = listState.isScrollInProgress,
                forceOpenModelSheet = onboardingStep == OnboardingStep.SIMULATE_CHOOSE_MODEL,
                modelSheetOpenSignal = modelSheetSignal,
                thinkingSheetOpenSignal = thinkingSheetSignal,
                folderSheetOpenSignal = folderSheetSignal,
                draftInsertSignal = draftInsertSignal,
                draftInsertText = draftInsertText,
                onDraftInsertConsumed = { viewModel.consumeDraftInsert() },
                onSelectModelInOnboarding = onSelectModelInOnboarding,
                onModelSheetDismiss = onDismissModelSheetInOnboarding,
                onOpenProviders = onOpenProviders,
                onOpenSearchProviders = onOpenSearchProviders,
                onOpenMcp = onOpenMcp,
                onOptimizeInput = { viewModel.optimizeInput() },
                onCancelOptimize = { viewModel.cancelOptimize() },
                isOptimizing = isOptimizing,
                canUndoOptimize = viewModel.canUndoOptimize.collectAsStateWithLifecycle().value,
                onUndoOptimize = { viewModel.undoOptimize() },
                onOpenOptimizeModelSettings = onOpenOptimizeModelSettings,
                onOpenInEditor = onOpenInEditor,
                // 粘贴剪贴板图片（issue #432）：长按菜单是用户主动操作，取不到图要提示；
                // 剪贴板监听是自动触发，非图片时静默，不干扰默认文本粘贴。
                onPasteImageFromMenu = { handleClipboardImagePaste(fromMenu = true) },
                onClipboardImageChanged = { handleClipboardImagePaste(fromMenu = false) },
                // 主页模型弹层的「测试」按钮：直接复用设置页的连通性测试链路，状态由弹层自己持有。
                onRunModelTest = settingsViewModel?.let { svm -> { p, m -> svm.runModelTest(p, m) } },
                inputBarPrefs = inputBarPrefs,
                onToggleWebSearch = { viewModel.toggleWebSearch() },
                webSearchEnabled = webSearchEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .onboardingTarget(OnboardingStep.SEND_MESSAGE)
            )
            } // 悬浮层结束

            // 「上传应用」弹层：列出已安装应用，选中后导出为附件（与文件/图片附件同链路）。
            if (showAppUploadSheet) {
                AppUploadSheet(
                    repository = viewModel.installedAppRepository,
                    onDismiss = { showAppUploadSheet = false },
                    onExport = { app ->
                        showAppUploadSheet = false
                        handleExportApp(app)
                    }
                )
            }

            // 手绘画布：确认后导出 PNG 落附件目录，进当前会话附件预览（#325）。
            if (showSketchCanvas) {
                SketchCanvasDialog(
                    onDismiss = { showSketchCanvas = false },
                    onConfirm = { bitmap ->
                        showSketchCanvas = false
                        if (projectRoot.isBlank()) {
                            Toast.makeText(context, emptyWorkspaceMessage(context), Toast.LENGTH_SHORT).show()
                            return@SketchCanvasDialog
                        }
                        if (!hasAttachmentSlots(pendingAttachments.size)) {
                            Toast.makeText(context, maxAttachmentMessage(context, MAX_PENDING_ATTACHMENTS), Toast.LENGTH_SHORT).show()
                            return@SketchCanvasDialog
                        }
                        scope.launch {
                            runCatching { saveSketchAttachment(bitmap, viewModel.fileAccess) }
                                .onSuccess {
                                    viewModel.addPendingAttachment(it)
                                    Toast.makeText(context, uploadSuccessMessage(context, 1), Toast.LENGTH_SHORT).show()
                                }
                                .onFailure {
                                    Toast.makeText(context, uploadFallbackError(context), Toast.LENGTH_LONG).show()
                                }
                        }
                    }
                )
            }

            // 授权确认面板已内嵌进会话流末尾（见上方 LazyColumn 的 __permission__ item），
            // 不再单独绝对定位悬浮在输入框上方。

            // 滚动到底部按钮：悬浮在输入框右上角上方（避让底栏），离底超过半屏时
            // 显示，不看滚动方向——往上翻历史后停住恰恰是最需要一键回底的时刻；滚动时跟随输入框淡出。
            androidx.compose.animation.AnimatedVisibility(
                visible = isFarFromBottom,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = Spacing.lg)
                    .padding(bottom = with(LocalDensity.current) {
                        (floatingLayerHeightPx + LocalUIDensityTokens.current.sm.toPx()).toDp()
                    })
                    .graphicsLayer { alpha = if (listState.isScrollInProgress) 0.4f else 1f },
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                ScrollToBottomButton(
                    onClick = {
                        followBottom = true
                        scope.launch { snapToBottom() }
                    }
                )
            }

            targetRewindMessageId?.let { targetId ->
                val targetMsg = messages.find { it.id == targetId }
                RewindOptionsBottomSheet(
                    promptSnippet = targetMsg?.content ?: "",
                    onOptionSelected = { option ->
                        viewModel.executeRewindOption(targetId, option) { text, attachments ->
                            viewModel.updateInputDraft(text)
                            viewModel.setPendingAttachments(attachments.map { it.toPendingAttachment() })
                        }
                    },
                    onDismissRequest = { viewModel.dismissRewindMenu() }
                )
            }

            messageForMenu?.let { message ->
                val clipboard = LocalClipboard.current
                val copyScope = rememberCoroutineScope()
                val favoriteViewModel: com.aiverse.feature.agent.presentation.FavoriteViewModel =
                    androidx.hilt.navigation.compose.hiltViewModel()
                MessageActionsBottomSheet(
                    message = message,
                    onDismiss = { messageForMenu = null },
                    onEditClick = { editingMessage = message },
                    onCopyClick = {
                        copyScope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("message", message.content)))
                        }
                    },
                    onFavoriteClick = {
                        favoriteViewModel.add(message.content)
                        Toast.makeText(context, context.getString(R.string.favorites_added), Toast.LENGTH_SHORT).show()
                    },
                    onForkClick = { viewModel.forkFromMessage(message.id) },
                    onDeleteClick = { viewModel.deleteMessage(message.id) },
                    // 图片操作从图片卡下方搬到「更多」菜单（#304）：与复制 / 重试 / 更多同级。
                    onSaveImage = { attachment ->
                        scope.launch { saveImageAttachment(context, attachment, viewModel.fileAccess) }
                    },
                    onShareImage = { attachment ->
                        scope.launch { shareAttachment(context, attachment, viewModel.fileAccess) }
                    },
                    onInsertImage = { attachment ->
                        // 读盘 + base64 放 IO 线程（远程临时副本可能已失效，
                        // toPendingAttachment 内部会按 containerPath 兜底），完成后写入当前会话待发送列表。
                        scope.launch {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                viewModel.addPendingAttachment(attachment.toPendingAttachment())
                            }
                        }
                    }
                )
            }

            editingMessage?.let { message ->
                EditMessageDialog(
                    initialText = message.content,
                    onDismiss = { editingMessage = null },
                    onConfirm = { newContent ->
                        viewModel.updateMessageContent(message.id, newContent)
                        editingMessage = null
                    }
                )
            }

            queuedEditing?.let { req ->
                EditMessageDialog(
                    initialText = req.request,
                    onDismiss = { queuedEditing = null },
                    onConfirm = { newContent ->
                        viewModel.updateQueuedRequest(req.id, newContent)
                        queuedEditing = null
                    }
                )
            }
        }
        }
    }

        // Dialog 是独立 window、不占父布局尺寸，挂在 Scaffold 之后即可覆盖整屏 ——
        // 平板双栏下不会只盖住聊天列，也不会被 MainActivity 画在最上层的全局背景水印压住。
        if (showMessageTimeline) {
            MessageTimelineSheet(
                messages = timelineMessages,
                onDismiss = { showMessageTimeline = false },
                onSelectMessage = { message ->
                    val sid = currentSessionId
                    showMessageTimeline = false
                    if (sid != null) viewModel.locateMessage(sid, message.id)
                }
            )
        }
        // 角色切换抽屉（issue #110 / #442）：点顶栏或侧栏角色入口打开；切换即写回会话 roleId（切回默认置 null）。
        if (showRoleSwitcher) {
            val sid = currentSessionId
            RoleSheet(
                roles = roleSheetRoles,
                currentSessionRoleId = sessionRoleId,
                workspaces = workspaces,
                onSelectRole = { role ->
                    val boundWorkspace = role.workspaceId?.let { id ->
                        workspaces.firstOrNull { it.name == id }
                    }
                    val currentName = currentWorkspace?.name
                    if (boundWorkspace != null && currentName != null && boundWorkspace.name != currentName) {
                        // 绑定工作区与当前不同：先确认是否与角色一起切工作区（含运行会话停止提示，不叠两层弹窗）。
                        pendingRoleSwitch = PendingRoleSwitch(
                            role = role,
                            boundWorkspaceName = boundWorkspace.name,
                            boundWorkspaceLabel = boundWorkspace.displayLabel,
                            hasRunningSessions = viewModel.hasRunningSessionsInCurrentWorkspace()
                        )
                    } else if (sid != null) {
                        roleSwitcherViewModel.switchSessionRole(
                            sessionId = sid,
                            roleId = if (role.id == Role.DEFAULT_ROLE_ID) null else role.id
                        )
                    }
                    showRoleSwitcher = false
                },
                onManageRoles = {
                    showRoleSwitcher = false
                    onOpenRoles()
                },
                onDismiss = { showRoleSwitcher = false }
            )
        }
        // 角色切换确认（issue #442）：与角色抽屉同层挂载；取消只清状态，选「一起切换」时先停会话再切工作区与角色。
        pendingRoleSwitch?.let { pending ->
            AlertDialog(
                onDismissRequest = { pendingRoleSwitch = null },
                title = { Text(stringResource(R.string.role_switch_confirm_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.role_switch_confirm_bound, pending.boundWorkspaceLabel))
                        if (pending.hasRunningSessions) {
                            Spacer(Modifier.height(Spacing.sm))
                            Text(stringResource(R.string.role_switch_confirm_running))
                        }
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        TextButton(onClick = {
                            val sid = currentSessionId
                            if (pending.hasRunningSessions) {
                                viewModel.stopAllAndCloseTerminal()
                            }
                            workspaceViewModel?.selectWorkspace(pending.boundWorkspaceName)
                            if (sid != null) {
                                roleSwitcherViewModel.switchSessionRole(
                                    sessionId = sid,
                                    roleId = if (pending.role.id == Role.DEFAULT_ROLE_ID) null else pending.role.id
                                )
                            }
                            pendingRoleSwitch = null
                        }) {
                            Text(stringResource(R.string.role_switch_together))
                        }
                        TextButton(onClick = {
                            val sid = currentSessionId
                            if (sid != null) {
                                roleSwitcherViewModel.switchSessionRole(
                                    sessionId = sid,
                                    roleId = if (pending.role.id == Role.DEFAULT_ROLE_ID) null else pending.role.id
                                )
                            }
                            pendingRoleSwitch = null
                        }) {
                            Text(stringResource(R.string.role_switch_only_role))
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRoleSwitch = null }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            )
        }
        attachmentSheet?.let { attachment ->
            AttachmentOpenSheet(
                fileName = attachment.fileName,
                onPreview = { onOpenInEditor(attachment.containerPath.ifBlank { attachment.localPath }) },
                onOpenExternal = {
                    scope.launch { openSentAttachment(context, attachment, viewModel.fileAccess) }
                },
                onDismiss = { attachmentSheet = null }
            )
        }
        // 粘贴图片确认抽屉（issue #432）：与其它抽屉同层挂载，不占 Scaffold 布局尺寸。
        if (showPasteSheet) {
            PasteImageConfirmSheet(
                files = pendingPaste,
                onDismiss = { dismissPasteSheet() },
                onSend = { confirmPasteSheet() },
                onPreview = { uploaded ->
                    imageViewerState.show(uploaded.toPendingAttachment().toViewerRequest())
                }
            )
        }
        ImageViewerHost(state = imageViewerState, load = chatImageLoad, peek = motionAwarePeek(viewModel.fileAccess))
        MediaPlayerHost(state = mediaViewerState, resolve = mediaFileResolve)
        PdfViewerHost(state = pdfViewerState, resolve = pdfFileResolve)
    }
}

/**
 * 记住最后一个非空值，供 [AnimatedVisibility] 的退出动画继续渲染旧内容。
 *
 * 用普通对象而不是 [androidx.compose.runtime.MutableState] 持有：这里只需要跨重组留住上一个值，
 * 不需要它自己触发重组（源值变化本身就会重组读取点），进快照系统反而会多引发一次无效重组。
 */
@Composable
internal fun <T : Any> rememberLastNonNull(value: T?): T? {
    val holder = remember { LastNonNullHolder<T>() }
    if (value != null) holder.value = value
    return holder.value
}

private class LastNonNullHolder<T : Any>(var value: T? = null)

/**
 * 按 key 记住最后一个非空值：key 未变时跨重组留住上一个值，key 变化则只接受新值。
 *
 * 用于源值在 null（退出动画）与新值之间快速切换的场景（如会话流内依次弹出的提问面板）：
 * 不按 key 区分会让新值在旧值的退出动画里直接复用，表现为同一面板反复弹。
 * key 为 null 表示当前无内容，持有值原样返回，供退出动画继续渲染。
 */
@Composable
internal fun <K : Any, T : Any> rememberLastNonNullKeyed(key: K?, value: T?): T? {
    val holder = remember { LastNonNullKeyedHolder<K, T>() }
    if (value != null && key != null && holder.key == key) {
        holder.value = value
    } else if (value != null && key != null) {
        holder.key = key
        holder.value = value
    }
    return holder.value
}

private class LastNonNullKeyedHolder<K : Any, T : Any>(var key: K? = null, var value: T? = null)

/**
 * 工具卡片入场动画的调度器：决定哪些消息该播入场、以及各自错开多久。
 *
 * 判据是「本调度器存续期间新追加到尾部」，而不是「timestamp 距今 N 秒内」——
 * 后者在切页返回时会把仍在时间窗内的那批消息再判成新消息，动画重播一遍。
 * 首次调用时列表里已有的消息一律记为存量；向上翻页加载进来的历史比已见最大时间戳更旧，
 * 同样不入场。会话切换时整个调度器重建，新会话的存量消息也不入场。
 */
private class MessageEntryScheduler {
    private val seen = mutableSetOf<String>()
    private val delays = mutableMapOf<String, Long>()
    private var initialized = false
    private var maxSeenTimestamp = Long.MIN_VALUE

    /** 返回「消息 id → 入场延迟（ms）」；不在表内的消息直接显示。 */
    fun schedule(messages: List<AgentUIMessage>): Map<String, Long> {
        if (!initialized) {
            initialized = true
            messages.forEach { seen += it.id }
            maxSeenTimestamp = messages.maxOfOrNull { it.timestamp } ?: Long.MIN_VALUE
            return emptyMap()
        }
        var consecutive = 0
        for (message in messages) {
            if (message.id in seen) {
                consecutive = 0
                continue
            }
            seen += message.id
            val appendedAtTail = message.timestamp >= maxSeenTimestamp
            maxSeenTimestamp = maxOf(maxSeenTimestamp, message.timestamp)
            if (appendedAtTail && message.role == MessageRole.TOOL) {
                delays[message.id] = (consecutive * MESSAGE_ENTRY_STAGGER_MS)
                    .coerceAtMost(MESSAGE_ENTRY_MAX_STAGGER_MS)
                consecutive++
            } else {
                consecutive = 0
            }
        }
        return delays.toMap()
    }
}

/** 滚动到底部按钮：圆形，悬浮在输入框右上角，不在底部时显示。 */
@Composable
private fun ScrollToBottomButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalUIDensityTokens.current
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(t.scale(SCROLL_TO_BOTTOM_BORDER_DP), MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = t.elevationSm,
        modifier = modifier.size(t.scale(SCROLL_TO_BOTTOM_BTN_SIZE_DP))
    ) {
        // 按压反馈裁剪进圆形，不再方块溢出；点击区铺满整个圆形按钮。
        PressableSurface(
            onClick = onClick,
            shape = CircleShape,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = FeatherIcons.ArrowDown,
                    contentDescription = stringResource(R.string.common_scroll_to_bottom),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(t.scale(SCROLL_TO_BOTTOM_ICON_SIZE_DP))
                )
            }
        }
    }
}

/**
 * 消息导航时间线是否应列出该条消息：只保留「用户说的话」与「AI 的最终文本回答」。
 *
 * - 用户消息：排除系统注入的压缩分隔线（[isCompactionMarker]）与后台通知条（[isBackgroundNotification]）——
 *   它们不是用户真正说出的内容。
 * - 助手消息：排除系统卡片（压缩摘要 / 压缩失败等，见 [isSystemCardInTurn]）以及「只有思考、无正文」的
 *   消息（[reasoning] 是独立字段、不参与预览；content 无可见内容即无可视正文，不列）。
 * - 工具调用条目（[MessageRole.TOOL]）与思考过程一律不列。
 */
private fun AgentUIMessage.isTimelineEntry(): Boolean = when (role) {
    MessageRole.USER -> !isCompactionMarker && !isBackgroundNotification
    MessageRole.ASSISTANT -> !isSystemCardInTurn() && content.hasVisibleContent()
    MessageRole.TOOL -> false
}

/**
 * 当前会话的消息时间线浮窗（顶栏 ··· 菜单「消息导航」）。
 *
 * 按顺序列出当前会话各条消息，区分用户 / 助手 / 工具角色，每条取正文首行作预览；
 * 点某条关闭浮窗并滚动定位到该消息（[AIAgentViewModel.locateMessage] 登记待定位消息，
 * 聊天页在消息就绪后按 [findChatMessageIndex] 定位到对应渲染项）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageTimelineSheet(
    messages: List<AgentUIMessage>,
    onDismiss: () -> Unit,
    onSelectMessage: (AgentUIMessage) -> Unit,
) {
    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        // 只列用户消息 + AI 最终文本回答（过滤思考过程与工具调用，见 [isTimelineEntry]）。
        val timelineEntries = messages.filter { it.isTimelineEntry() }
        // 搜索关键词（边输边过滤，仅内存数据）与「仅用户消息」过滤开关。
        var searchQuery by rememberSaveable { mutableStateOf("") }
        var onlyUser by rememberSaveable { mutableStateOf(false) }
        val keyword = searchQuery.trim()
        val filteredEntries = timelineEntries.filter { message ->
            (!onlyUser || message.role == MessageRole.USER) &&
                (keyword.isEmpty() || message.content.contains(keyword, ignoreCase = true))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
        ) {
            Text(
                text = stringResource(R.string.chat_message_navigation),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.sm)
            )
            // 关键词搜索框：纯前端过滤当前会话消息，不触发任何数据请求。
            AppTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = stringResource(R.string.chat_message_nav_search_hint),
                singleLine = true,
                colors = appTextFieldColors(),
                leadingIcon = {
                    Icon(
                        imageVector = FeatherIcons.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = FeatherIcons.X,
                            contentDescription = stringResource(R.string.chat_message_nav_search_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clickable { searchQuery = "" }
                                .size(18.dp)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg)
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            // 「仅用户消息」过滤开关（FilterChip，风格同设置页筛选 chip）。
            FilterChip(
                selected = onlyUser,
                onClick = { onlyUser = !onlyUser },
                label = { Text(stringResource(R.string.chat_message_nav_only_user), fontSize = 13.sp) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.semanticColors.cardSurface,
                    labelColor = MaterialTheme.colorScheme.onSurface
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = onlyUser,
                    borderColor = MaterialTheme.semanticColors.subtleBorder,
                    selectedBorderColor = Color.Transparent
                ),
                modifier = Modifier.padding(horizontal = Spacing.lg)
            )
            if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (timelineEntries.isEmpty()) R.string.chat_message_timeline_empty
                            else R.string.chat_message_nav_no_match
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentPadding = PaddingValues(bottom = Spacing.lg)
                ) {
                    itemsIndexed(filteredEntries, key = { _, m -> m.id }) { _, message ->
                        MessageTimelineRow(
                            message = message,
                            highlightKeyword = keyword,
                            onClick = { onSelectMessage(message) }
                        )
                    }
                }
            }
        }
    }
}

/** 消息时间线里的一行：左侧角色图标 + 正文首行预览（单行省略），关键词命中的片段用主题色加粗标出。 */
@Composable
private fun MessageTimelineRow(
    message: AgentUIMessage,
    highlightKeyword: String,
    onClick: () -> Unit,
) {
    val (roleColor, roleIcon, roleLabelRes) = when (message.role) {
        MessageRole.USER -> Triple(
            MaterialTheme.colorScheme.primary,
            FeatherIcons.User,
            R.string.chat_role_user
        )
        MessageRole.ASSISTANT -> Triple(
            MaterialTheme.colorScheme.secondary,
            FeatherIcons.MessageCircle,
            R.string.chat_role_assistant
        )
        MessageRole.TOOL -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            FeatherIcons.Code,
            R.string.chat_role_tool
        )
    }
    val roleLabel = stringResource(roleLabelRes)
    val preview = remember(message.id, message.content) {
        message.content.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(120)
            ?: message.toolName
            ?: ""
    }
    // 预览正文（空则退化为角色名）。带关键词时把命中片段标为主题色加粗。
    val basePreview = preview.ifEmpty { roleLabel }
    val primary = MaterialTheme.colorScheme.primary
    val displayText = remember(basePreview, highlightKeyword, primary) {
        if (highlightKeyword.isEmpty()) {
            AnnotatedString(basePreview)
        } else {
            buildAnnotatedString {
                val lower = basePreview.lowercase()
                val keywordLower = highlightKeyword.lowercase()
                var cursor = 0
                while (true) {
                    val index = lower.indexOf(keywordLower, startIndex = cursor)
                    if (index < 0) break
                    append(basePreview.substring(cursor, index))
                    withStyle(SpanStyle(color = primary, fontWeight = FontWeight.Bold)) {
                        append(basePreview.substring(index, index + keywordLower.length))
                    }
                    cursor = index + keywordLower.length
                }
                append(basePreview.substring(cursor))
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.sm))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = roleColor.copy(alpha = 0.14f),
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = roleIcon,
                    contentDescription = roleLabel,
                    tint = roleColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


/**
 * 插件「待升级」提示条：与 [UploadingBanner] 同风格，挂在底部非阻塞悬浮层，
 * 不遮挡输入框。「去安装」用 primaryContainer 填充按钮，与周围中性按钮明显区分。
 */
@Composable
private fun PluginUpdateBanner(
    count: Int,
    onOpenPlugins: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(Radius.md),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(
                start = Spacing.md,
                end = Spacing.xs,
                top = Spacing.xs,
                bottom = Spacing.xs
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = FeatherIcons.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = stringResource(R.string.plugin_update_banner_text, count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onOpenPlugins,
                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs)
            ) {
                Text(text = stringResource(R.string.plugin_update_banner_action))
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = FeatherIcons.X,
                    contentDescription = stringResource(R.string.plugin_update_banner_dismiss),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/** 思考档位 → 中文/英文标签资源（与输入区选择器同一套文案）。 */
private fun reasoningEffortLabelRes(effort: ReasoningEffort): Int = when (effort) {
    ReasoningEffort.NONE -> R.string.chat_reasoning_effort_none
    ReasoningEffort.AUTO -> R.string.chat_reasoning_effort_auto
    ReasoningEffort.MINIMAL -> R.string.chat_reasoning_effort_minimal
    ReasoningEffort.LOW -> R.string.chat_reasoning_effort_low
    ReasoningEffort.MEDIUM -> R.string.chat_reasoning_effort_medium
    ReasoningEffort.HIGH -> R.string.chat_reasoning_effort_high
    ReasoningEffort.XHIGH -> R.string.chat_reasoning_effort_xhigh
    ReasoningEffort.MAX -> R.string.chat_reasoning_effort_max
}
