package com.aiverse

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import compose.icons.FeatherIcons
import compose.icons.feathericons.AlertCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import com.aiverse.core.security.SignatureGuard
import kotlin.system.exitProcess
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aiverse.core.theme.AIEditorTheme
import com.aiverse.core.theme.AppThemePreset
import com.aiverse.core.theme.FileTreeDisplayPrefs
import com.aiverse.core.theme.LocalChatPanelOpacity
import com.aiverse.core.theme.pluginDrawerBackground
import com.aiverse.core.theme.UIDensity
import com.aiverse.core.ui.BetaWatermark
import com.aiverse.core.ui.ImageSource
import com.aiverse.core.ui.ImageViewerHost
import com.aiverse.core.ui.ImageViewerRequest
import com.aiverse.core.ui.LocalImageViewer
import com.aiverse.core.ui.MediaKind
import com.aiverse.core.ui.MediaPlayerHost
import com.aiverse.core.ui.MediaSource
import com.aiverse.core.ui.MediaViewerRequest
import com.aiverse.core.ui.PAGE_MOTION_MS
import com.aiverse.core.ui.PdfSource
import com.aiverse.core.ui.PdfViewerHost
import com.aiverse.core.ui.PdfViewerRequest
import com.aiverse.core.ui.ViewerOrigin
import com.aiverse.core.ui.openFileExternal
import com.aiverse.core.ui.VerticalSplitHandle
import com.aiverse.core.ui.appImageLoader
import com.aiverse.core.ui.drawerWidth
import com.aiverse.core.ui.isExpandedWidth
import com.aiverse.core.ui.mediaKindOf
import com.aiverse.core.ui.pageEnter
import com.aiverse.core.ui.pageExit
import com.aiverse.core.ui.rememberImageViewerState
import com.aiverse.core.ui.rememberMediaViewerState
import com.aiverse.core.ui.rememberPdfViewerState
import com.aiverse.core.ui.rememberViewerDecodeSpec
import com.aiverse.core.ui.isPdfFile
import com.aiverse.core.ui.pdfFileResolver
import com.aiverse.core.util.ApkInstaller
import com.aiverse.core.util.AppLocale
import com.aiverse.core.util.FileLogger
import com.aiverse.core.util.extToMimeType
import com.aiverse.feature.agent.presentation.AIAgentViewModel
import com.aiverse.feature.agent.presentation.AgentAttachment
import com.aiverse.feature.agent.presentation.RoleSwitcherViewModel
import com.aiverse.feature.agent.presentation.component.AIChatPanel
import com.aiverse.feature.agent.presentation.component.ChatDrawerContent
import com.aiverse.feature.agent.presentation.component.LocalChatAnimationsEnabled
import com.aiverse.feature.agent.presentation.component.chatImageLoader
import com.aiverse.feature.agent.presentation.component.motionAwarePeek
import com.aiverse.feature.agent.presentation.component.mediaFileResolver
import com.aiverse.feature.agent.presentation.component.openSentAttachment
import com.aiverse.feature.agent.presentation.component.loadDirectoryInfoSync
import com.aiverse.feature.launch.presentation.LaunchGate
import com.aiverse.feature.editor.presentation.CodeEditorScreen
import com.aiverse.feature.editor.presentation.EditorLeaveGuard
import com.aiverse.feature.browser.presentation.BrowserScreen
import com.aiverse.feature.git.presentation.GitViewModel
import com.aiverse.feature.credentials.presentation.component.CredentialScreen
import com.aiverse.feature.git.presentation.component.GitScreen
import com.aiverse.feature.onboarding.domain.OnboardingCoordinator
import com.aiverse.feature.onboarding.domain.OnboardingStateHolder
import com.aiverse.feature.onboarding.domain.OnboardingStep
import com.aiverse.feature.onboarding.presentation.LocalOnboardingTargetRegistry
import com.aiverse.feature.onboarding.presentation.OnboardingOverlay
import com.aiverse.feature.onboarding.presentation.OnboardingTargetRegistry
import com.aiverse.feature.settings.data.repository.KeepaliveSettingsRepository
import com.aiverse.feature.settings.data.repository.AppearanceSettingsRepository
import com.aiverse.feature.settings.data.repository.AppThemeMode
import com.aiverse.feature.agent.presentation.component.ChatBackground
import com.aiverse.feature.settings.data.repository.BackgroundMode
import com.aiverse.feature.settings.data.repository.BackgroundSettingsRepository
import com.aiverse.feature.settings.data.repository.ScreenOnSettingsRepository
import com.aiverse.feature.settings.data.repository.ThemeSettingsRepository
import com.aiverse.feature.settings.presentation.SettingsViewModel
import com.aiverse.feature.settings.presentation.FetchState
import com.aiverse.feature.settings.presentation.UpdateCheckUiState
import com.aiverse.feature.settings.presentation.component.githubReleaseUrl
import com.aiverse.feature.settings.presentation.component.SettingsScreen
import com.aiverse.feature.settings.presentation.component.UpdateCheckDialog
import com.aiverse.feature.settings.presentation.component.openUrl
import com.aiverse.feature.settings.presentation.component.settingsPageBackground
import com.aiverse.feature.terminal.domain.TerminalKeepaliveService
import com.aiverse.feature.terminal.presentation.TerminalViewModel
import com.aiverse.feature.terminal.presentation.component.TerminalScreen
import com.aiverse.feature.workspace.domain.WorkspacePathMapper
import com.aiverse.feature.workspace.presentation.WorkspaceViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import com.aiverse.R

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** 诊断 #462：在最顶层派发处记录控制键，判断回车/退格是否到达 Activity、落在哪个持焦组件。 */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (event.action == KeyEvent.ACTION_DOWN && (
                code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                    code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_DPAD_LEFT ||
                    code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_UP ||
                    code == KeyEvent.KEYCODE_DPAD_DOWN)
        ) {
            val owner = currentFocus
            FileLogger.i("ActivityKey", "dispatchKeyEvent code=$code action=${event.action} device=${event.deviceId} focus=${owner?.javaClass?.simpleName ?: "null"}")
        }
        return super.dispatchKeyEvent(event)
    }

    /** 用于冷启动时在前台恢复常驻保活通知（App.onCreate 的启动可能被后台 FGS 限制挡掉）。 */
    @Inject
    lateinit var keepaliveSettings: KeepaliveSettingsRepository

    @Inject
    lateinit var themeSettings: ThemeSettingsRepository

    @Inject
    lateinit var backgroundSettings: BackgroundSettingsRepository

    /** 外观设置（聊天/输入框字号、界面缩放），启动时注入并在此收集三档值注入全局主题。 */
    @Inject
    lateinit var appearanceSettings: AppearanceSettingsRepository

    /** 屏幕常亮开关：只在 App 前台约束屏幕，切后台由系统自动失效。 */
    @Inject
    lateinit var screenOnSettings: ScreenOnSettingsRepository

    /** 语言偏好：attachBaseContext 时同步读取以应用 locale，变化时 recreate。 */
    @Inject
    lateinit var languageSettings: com.aiverse.feature.settings.data.repository.LanguageSettingsRepository

    /** App 回到前台时，远程模式下若 SSH 断了触发重连。 */
    @Inject
    lateinit var remoteSshConnection: com.aiverse.feature.agent.domain.container.RemoteSshConnection

    @Inject
    lateinit var executionModeHolder: com.aiverse.feature.settings.data.repository.ExecutionModeHolder

    /** 本地容器引擎：新手引导步骤二用它校验环境安装是否完成（读容器 /.provisioned 标记）。 */
    @Inject
    lateinit var linuxContainerEngine: com.aiverse.feature.agent.domain.container.LinuxContainerEngine

    /** 三端（UI/AI Bash/交互终端）git 缺凭据统一弹窗桥：在 AIEditorApp 启动后监听 helper 的文件 IPC 请求。 */
    @Inject
    lateinit var credentialRequestBridge: com.aiverse.feature.credentials.data.CredentialRequestBridge

    /** 首次启动引导的进度持久化。 */
    @Inject
    lateinit var onboardingRepository: com.aiverse.feature.onboarding.data.OnboardingRepository

    /** 启动欢迎向导（协议 / 权限 / 外观 / 测试版导入 / 点星）的完成状态。 */
    @Inject
    lateinit var launchWizardRepository: com.aiverse.feature.launch.data.LaunchWizardRepository

    @Inject
    lateinit var agreementRepository: com.aiverse.feature.agreement.data.AgreementRepository

    /** 测试版与正式版并存时的数据接引导（beta 侧引导卡，issue #97）。 */
    @Inject
    lateinit var betaHandoffRepository: com.aiverse.feature.backup.data.BetaHandoffRepository

    @Inject
    lateinit var browserManager: com.aiverse.feature.agent.domain.tool.browser.BrowserManager

    /** Web 发消息桥：注册 ViewModel 的发送回调，供 Web 服务器转发网页端消息。 */
    @Inject
    lateinit var webMessageBridge: com.aiverse.feature.web.WebMessageBridge

    /** 插件「待升级」提示：App 启动时静默检查一次，结果对整个 App 可见。 */
    @Inject
    lateinit var pluginUpdateNotifier: com.aiverse.feature.plugins.domain.PluginUpdateNotifier

    /** 插件宿主：收集已启用插件的外观令牌声明，叠加成全局外观覆盖层（插件 > 用户设置 > 默认）。 */
    @Inject
    lateinit var pluginManager: com.aiverse.feature.plugins.domain.PluginManager

    /** 环境安装是否成功：本地容器读 /.provisioned 标记（版本匹配才算完成）；远程模式用户自装，恒 true。 */
    private fun isContainerProvisioned(): Boolean =
        if (executionModeHolder.currentMode() == com.aiverse.feature.settings.data.repository.ExecutionMode.REMOTE_SSH) true
        else runCatching { linuxContainerEngine.isProvisioned() }.getOrDefault(false)

    override fun attachBaseContext(newBase: android.content.Context) {
        // 在 Activity 创建前同步应用用户选择的语言，确保冷启动也生效。
        // Hilt 尚未注入，直接从 SharedPreferences 同步读取。
        val tag = AppLocale.storedTag(newBase)
        AppLocale.syncDefault(tag)
        val context = if (tag.isNullOrBlank()) {
            newBase
        } else {
            val config = android.content.res.Configuration(newBase.resources.configuration)
            config.setLocale(java.util.Locale.forLanguageTag(tag))
            newBase.createConfigurationContext(config)
        }
        super.attachBaseContext(context)
    }

    @Suppress("DEPRECATION") // 全局更新 application resources locale，createConfigurationContext 无法替代
    override fun onCreate(savedInstanceState: Bundle?) {
        // 从冷启动闪屏主题恢复为应用主主题
        setTheme(R.style.Theme_AICode)
        // 绘制到系统状态栏/导航栏之下，让应用背景与系统栏融为一体（消除割裂的色块）。
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // 挂载离屏 WebView 隐藏宿主，确保后台/离屏状态下 WebView 也能触发 onAttachedToWindow 完成首帧真实光栅化渲染
        val hiddenHost = android.widget.FrameLayout(this).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(1, 1)
            alpha = 0.001f
            translationX = -10000f
        }
        findViewById<android.view.ViewGroup>(android.R.id.content)?.addView(hiddenHost)
        browserManager.attachHiddenHost(hiddenHost)
        // 监听语言偏好变化，更新 Application/Activity locale 后重建。
        lifecycleScope.launch {
            languageSettings.languageFlow.drop(1).distinctUntilChanged().collect { tag ->
                // 先同步 JVM 默认 Locale：清单多语言文本等读取 Locale.getDefault() 的链路
                // 不会随 Resources 配置更新，不同步会出现切回原语言后文案仍停留在旧语言。
                AppLocale.syncDefault(tag)
                // 同步更新 Application context 的 Configuration，确保非 Activity 来源的
                // Resources（如 ViewModel 中 context.getString）也能拿到正确 locale。
                val app = applicationContext
                if (tag.isNullOrBlank()) {
                    // 跟随系统：重置为系统默认 Configuration
                    val sysConfig = android.content.res.Configuration(resources.configuration)
                    sysConfig.setLocale(java.util.Locale.getDefault())
                    app.resources.updateConfiguration(sysConfig, app.resources.displayMetrics)
                } else {
                    val config = android.content.res.Configuration(app.resources.configuration)
                    config.setLocale(java.util.Locale.forLanguageTag(tag))
                    app.resources.updateConfiguration(config, app.resources.displayMetrics)
                }
                recreate()
            }
        }
        // 屏幕常亮：窗口标志只在 Activity 可见时约束屏幕，退到后台系统自动放开，无需手动释放。
        lifecycleScope.launch {
            screenOnSettings.enabledFlow.collect { enabled ->
                if (enabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
        // API 30+：全局切到 ADJUST_NOTHING，由 rememberImeBottomInset() 接管键盘内边距。
        // 必须在 Activity 级别统一设置，不能在每个 composable 里各自 save/restore——
        // NavHost 过渡动画期间新旧页面共存，旧页面 dispose 恢复 softInputMode 会触发窗口重布局导致白屏。
        if (Build.VERSION.SDK_INT >= 30) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }
        // 新手引导步骤二校验容器环境安装：onCreate 作用域捕获 this，供 setContent 内 onNextStep 调用
        // （setContent 的 lambda receiver 可能遮蔽 this，直接用成员函数会 unresolved）。
        val isContainerReady: () -> Boolean = { isContainerProvisioned() }
        setContent {
            // 启动签名校验：构建期从 keystore 注入的随机分片（BuildConfig）合并出期望指纹，
            // 与当前 APK 签名证书比对，不一致说明包被替换/篡改，全屏阻断并提示去正规平台下载。
            val signatureInvalid = remember { !SignatureGuard.verify(this@MainActivity) }
            if (signatureInvalid) {
                SignatureMismatchScreen(
                    onOpenRepo = {
                        val ctx = this@MainActivity
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(ctx.getString(R.string.sig_invalid_repo_url)))
                        )
                    },
                    onOpenGithub = {
                        val ctx = this@MainActivity
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(ctx.getString(R.string.sig_invalid_github_url)))
                        )
                    },
                    onExit = { finishAffinity(); exitProcess(0) }
                )
                return@setContent
            }
            // 聊天区用户/AI 两侧独立气泡样式：复用 Activity 作用域 SettingsViewModel（与 AppNavigation 内共享同一实例）。
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val userBubbleStyle by settingsViewModel.userBubbleStyle.collectAsStateWithLifecycle()
            val assistantBubbleStyle by settingsViewModel.assistantBubbleStyle.collectAsStateWithLifecycle()
            val themeMode by themeSettings.themeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.AUTO)
            val themePresetId by themeSettings.themePresetIdFlow.collectAsStateWithLifecycle(initialValue = null)
            val dynamicColor by themeSettings.dynamicColorFlow.collectAsStateWithLifecycle(initialValue = false)
            val iconColorful by themeSettings.iconColorFlow.collectAsStateWithLifecycle(initialValue = true)
            val chatFontSizeSp by appearanceSettings.chatFontSizeSpFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_CHAT_FONT_SIZE_SP)
            val inputFontSizeSp by appearanceSettings.inputFontSizeSpFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_INPUT_FONT_SIZE_SP)
            val codeFontSizeSp by appearanceSettings.codeFontSizeSpFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_CODE_FONT_SIZE_SP)
            val codeWrapEnabled by appearanceSettings.codeWrapEnabledFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_CODE_WRAP_ENABLED)
            val codeAutoFoldEnabled by appearanceSettings.codeAutoFoldEnabledFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_CODE_AUTO_FOLD_ENABLED)
            val codeShowLineNumber by appearanceSettings.codeShowLineNumberFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_CODE_SHOW_LINE_NUMBER)
            val userBubbleOpacity by appearanceSettings.userBubbleOpacityFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_BUBBLE_OPACITY)
            val assistantBubbleOpacity by appearanceSettings.assistantBubbleOpacityFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_BUBBLE_OPACITY)
            val chatPanelOpacity by appearanceSettings.chatPanelOpacityFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_PANEL_OPACITY)
            val uiFontScale by appearanceSettings.uiFontScaleFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_UI_FONT_SCALE)
            val uiFontPath by appearanceSettings.uiFontPathFlow.collectAsStateWithLifecycle(initialValue = "")
            val uiDensity by appearanceSettings.uiDensityFlow.collectAsStateWithLifecycle(initialValue = UIDensity.STANDARD)
            val cardCorner by appearanceSettings.cardCornerFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_CARD_CORNER)
            val buttonCorner by appearanceSettings.buttonCornerFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_BUTTON_CORNER)
            val fieldCorner by appearanceSettings.fieldCornerFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_FIELD_CORNER)
            val bubbleCorner by appearanceSettings.bubbleCornerFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_BUBBLE_CORNER)
            val imageCorner by appearanceSettings.imageCornerFlow.collectAsStateWithLifecycle(initialValue = AppearanceSettingsRepository.DEFAULT_IMAGE_CORNER)
            // 已启用插件的外观令牌：按插件 id 排序后合并（字段取第一个非 null 声明者），保证结果稳定可复现。
            val installedPlugins by pluginManager.plugins.collectAsStateWithLifecycle()
            val pluginStyleTokens = remember(installedPlugins) {
                val merged = com.aiverse.feature.plugins.domain.PluginStyleTokensRef.mergeStyleTokens(
                    installedPlugins
                        .asSequence()
                        .filter { it.isActive }
                        .sortedBy { it.id }
                        .map { it.manifest?.styleTokens }
                        .toList()
                )
                com.aiverse.core.theme.PluginStyleOverride(
                    cardRadius = merged.cardRadius,
                    buttonRadius = merged.buttonRadius,
                    // 插件 chatInputRadius 只通过 chatInput.cornerRadius 作用输入框，不再连带覆盖用户通用 fieldRadius。
                    fieldRadius = merged.fieldRadius,
                    bubbleRadius = merged.bubbleRadius,
                    imageRadius = merged.imageRadius,
                    userBubbleOpacity = merged.userBubbleOpacity,
                    assistantBubbleOpacity = merged.assistantBubbleOpacity,
                    chatPanelOpacity = merged.chatPanelOpacity,
                    topBarOpacity = merged.topBarOpacity,
                    drawerOpacity = merged.drawerOpacity,
                    bubbleUserColor = merged.bubbleUserColor,
                    bubbleUserTextColor = merged.bubbleUserTextColor,
                    topBarColor = merged.topBarColor,
                    topBarTextColor = merged.topBarTextColor,
                    drawerColor = merged.drawerColor,
                    drawerTextColor = merged.drawerTextColor,
                    iconColor = merged.iconColor,
                    chatInput = com.aiverse.core.theme.ChatInputStyleOverride(
                        minHeight = merged.chatInputMinHeight,
                        cornerRadius = merged.chatInputRadius,
                        shadow = merged.chatInputShadow
                    )
                )
            }
            // 最终生效外观值：插件 > 用户设置 > 默认（默认值已由 collect 初值 / forDensity 兼底）。
            val effectiveCardCorner = pluginStyleTokens.cardRadius ?: cardCorner
            val effectiveButtonCorner = pluginStyleTokens.buttonRadius ?: buttonCorner
            val effectiveFieldCorner = pluginStyleTokens.fieldRadius ?: fieldCorner
            val effectiveBubbleCorner = pluginStyleTokens.bubbleRadius ?: bubbleCorner
            val effectiveImageCorner = pluginStyleTokens.imageRadius ?: imageCorner
            val effectiveUserBubbleOpacity = pluginStyleTokens.userBubbleOpacity ?: userBubbleOpacity
            val effectiveAssistantBubbleOpacity = pluginStyleTokens.assistantBubbleOpacity ?: assistantBubbleOpacity
            val effectiveChatPanelOpacity = pluginStyleTokens.chatPanelOpacity ?: chatPanelOpacity
            val fileTreeDisplayPrefs by appearanceSettings.fileTreeDisplayPrefsFlow.collectAsStateWithLifecycle(initialValue = FileTreeDisplayPrefs.Default)
            val systemDarkTheme = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                AppThemeMode.AUTO -> systemDarkTheme
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }
            val view = LocalView.current
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }

            LaunchedEffect(darkTheme) {
                browserManager.setAppDarkTheme(darkTheme)
            }

            AIEditorTheme(
                darkTheme = darkTheme,
                preset = AppThemePreset.findById(themePresetId),
                dynamicColor = dynamicColor,
                iconColorful = iconColorful,
                userBubbleStyle = userBubbleStyle,
                assistantBubbleStyle = assistantBubbleStyle,
                chatFontSizeSp = chatFontSizeSp,
                inputFontSizeSp = inputFontSizeSp,
                codeFontSizeSp = codeFontSizeSp,
                codeWrapEnabled = codeWrapEnabled,
                codeAutoFoldEnabled = codeAutoFoldEnabled,
                codeShowLineNumber = codeShowLineNumber,
                userBubbleOpacity = effectiveUserBubbleOpacity,
                assistantBubbleOpacity = effectiveAssistantBubbleOpacity,
                uiFontScale = uiFontScale,
                uiFontPath = uiFontPath,
                uiDensity = uiDensity,
                cardCornerDp = effectiveCardCorner,
                buttonCornerDp = effectiveButtonCorner,
                fieldCornerDp = effectiveFieldCorner,
                bubbleCornerDp = effectiveBubbleCorner,
                imageCornerDp = effectiveImageCorner,
                pluginStyleTokens = pluginStyleTokens
            ) {
                // 启动向导结束后的引导选择；由 LaunchGate 写入，下面 LaunchedEffect 消费。
                var startOnboardingAfterWizard by remember { mutableStateOf<Boolean?>(null) }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // 启动向导：首次启动走完 4/5 页欢迎向导后才进主界面，
                        // 取代以前协议弹窗 + 测试版导入弹窗 + Star 弹窗层层叠加的写法。
                        LaunchGate(
                            launchRepository = launchWizardRepository,
                            agreementRepository = agreementRepository,
                            themeSettings = themeSettings,
                            betaHandoffRepository = betaHandoffRepository,
                            onExit = {
                                finishAffinity()
                                exitProcess(0)
                            },
                            onFinished = { start -> startOnboardingAfterWizard = start }
                        ) {
                            AppNavigation(
                                onboardingRepository = onboardingRepository,
                                agreementAccepted = true,
                                startOnboardingAfterWizard = startOnboardingAfterWizard,
                                onStartOnboardingConsumed = { startOnboardingAfterWizard = null },
                                chatPanelOpacity = effectiveChatPanelOpacity,
                                isContainerReady = isContainerReady,
                                webMessageBridge = this@MainActivity.webMessageBridge,
                                pluginUpdateNotifier = this@MainActivity.pluginUpdateNotifier,
                                fileTreeDisplayPrefs = fileTreeDisplayPrefs
                            )
                            // 全局凭据弹窗：覆盖所有页面，命令行 git 缺凭据在任意页面都能弹。
                            com.aiverse.feature.credentials.presentation.component.GlobalCredentialDialogHost(
                                bridge = credentialRequestBridge
                            )
                        }
                        // beta 包全局水印，置于最上层，不拦截触摸。
                        BetaWatermark()
                    }
                }
            }
        }

        // 此时处于前台，启动前台服务一定被允许：若用户曾开启常驻保活，补上通知。
        lifecycleScope.launch {
            if (keepaliveSettings.isEnabled()) {
                TerminalKeepaliveService.enablePersistent(this@MainActivity)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 远程模式回到前台时，若 SSH 断了立即触发重连，不等 supervisor 轮询
        if (executionModeHolder.currentMode() == com.aiverse.feature.settings.data.repository.ExecutionMode.REMOTE_SSH) {
            lifecycleScope.launch {
                runCatching { remoteSshConnection.tryReconnectIfDisconnected() }
            }
        }
    }

    override fun onDestroy() {
        browserManager.detachHiddenHost()
        super.onDestroy()
    }

}

/** 大屏右栏默认占宽比，以及拖拽分栏的上下限——两边都至少留 30% 宽度。 */
private const val DEFAULT_PANE_SPLIT = 0.5f
private const val MIN_PANE_SPLIT = 0.3f
private const val MAX_PANE_SPLIT = 0.7f

/**
 * 根导航容器。
 *
 * [ModalNavigationDrawer] 放在 [NavHost] **外面**，使 Drawer 的生命周期独立于页面切换。
 *
 * 页面过渡统一走 [pageEnter] / [pageExit]。
 *
 * **注意**：终端页承载的是原生 TerminalView，历史上启用过渡曾导致「退出终端后立即点侧边栏白屏」——
 * 当时过渡期间新旧页面共存，旧页 dispose 把 softInputMode 切回 adjustResize 触发窗口重布局，
 * 与 Drawer 打开动画叠加后渲染管线中断。该路径已由 onCreate 统一设置 softInputMode 与
 * `rememberImeBottomInset` 的空 onDispose 兜住；若白屏复现，先把终端路由的过渡降级为 None 排除嫌疑。
 *
 * ViewModel 提升到这一层创建，以便 Drawer 内容和 AIChatPanel 共享同一实例。
 */
@Composable
fun AppNavigation(
    onboardingRepository: com.aiverse.feature.onboarding.data.OnboardingRepository,
    agreementAccepted: Boolean,
    /** 启动向导结束后的选择：true 进入聚光灯引导，false 跳过；null 表示尚未选择。 */
    startOnboardingAfterWizard: Boolean? = null,
    onStartOnboardingConsumed: () -> Unit = {},
    chatPanelOpacity: Int = 100,
    isContainerReady: () -> Boolean,
    webMessageBridge: com.aiverse.feature.web.WebMessageBridge,
    pluginUpdateNotifier: com.aiverse.feature.plugins.domain.PluginUpdateNotifier,
    fileTreeDisplayPrefs: FileTreeDisplayPrefs
) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    // 用于判断当前路由：仅在聊天页允许 Drawer 手势。
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route

    // 记录当前路由到全局，崩溃报告用它定位崩溃页面。
    LaunchedEffect(currentRoute) {
        AIEditorApp.currentRoute = currentRoute
    }

    // Activity 级别的 ViewModel——Drawer 和 AIChatPanel 共享同一个实例。
    val agentViewModel: AIAgentViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val workspaceViewModel: WorkspaceViewModel = hiltViewModel()

    // Web 发消息桥：注册 ViewModel 的发送回调，Activity 销毁时解绑。
    DisposableEffect(agentViewModel) {
        val unbind = webMessageBridge.registerSender { sessionId, content ->
            agentViewModel.enqueueAgentRequest(
                request = content,
                targetSessionId = sessionId
            )
            true
        }
        onDispose { unbind() }
    }

    // ── 首次启动引导 ──
    val onboardingStateHolder = remember { OnboardingStateHolder() }
    val onboardingUiState by onboardingStateHolder.state.collectAsStateWithLifecycle()
    val onboardingRegistry = remember { OnboardingTargetRegistry() }
    var showBackConfirm by remember { mutableStateOf(false) }

    // 点星提示已并入启动欢迎向导（最后一页），启动时不再额外弹窗，
    // 避免「向导 + Star 弹窗 + 更新弹窗」同时叠加。
    // 步骤二容器环境就绪（provision 完成）：就绪前不显示「按左上角返回」引导，避免用户被引导去返回却装不完。
    var containerReady by remember { mutableStateOf(isContainerReady()) }
    LaunchedEffect(onboardingUiState.active) {
        while (onboardingUiState.active && !containerReady) {
            delay(1000)
            containerReady = isContainerReady()
        }
    }
    val onboardingScope = rememberCoroutineScope()
    val onboardingCoordinator = remember {
        OnboardingCoordinator(
            stateHolder = onboardingStateHolder,
            onPersist = { status ->
                onboardingRepository.markStatus(status)
            },
            scope = onboardingScope
        )
    }
    // 启动向导结束后再决定是否进入聚光灯引导：用户选「进入」才启动，选「先不用」持久化为跳过。
    LaunchedEffect(startOnboardingAfterWizard) {
        val start = startOnboardingAfterWizard ?: return@LaunchedEffect
        onStartOnboardingConsumed()
        if (start) {
            onboardingCoordinator.resetAndStart()
        } else {
            onboardingCoordinator.skip()
        }
    }

    // 自动检查更新：进入主页时异步检测（开关开启，失败静默）
    LaunchedEffect(agreementAccepted) {
        if (agreementAccepted) settingsViewModel.checkUpdate(manual = false)
    }

    // 启动时后台静默检查插件更新（与 APP 自身更新检查互不干扰，失败静默，不打扰使用者）
    LaunchedEffect(agreementAccepted) {
        if (agreementAccepted) pluginUpdateNotifier.refresh()
    }

    // 侧边栏打开时，系统返回键先收起侧边栏。
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    // 侧边栏需要的数据。
    val currentWorkspace by workspaceViewModel.current.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(currentWorkspace) {
        // 远程模式连接未就绪时 currentWorkspace 为 null，不触发 setWorkspace，避免空路径点燃 session 加载
        val path = currentWorkspace?.path ?: return@LaunchedEffect
        agentViewModel.setWorkspace(path)
    }

    val sessions by agentViewModel.sessions.collectAsStateWithLifecycle()
    val currentSessionId by agentViewModel.currentSessionId.collectAsStateWithLifecycle()
    val agentStates by agentViewModel.agentStates.collectAsStateWithLifecycle()
    val awaitingPermissionSessionIds by agentViewModel.awaitingPermissionSessionIds.collectAsStateWithLifecycle()
    val awaitingQuestionSessionIds by agentViewModel.awaitingQuestionSessionIds.collectAsStateWithLifecycle()
    val subSessionsByParent by agentViewModel.subSessionsByParent.collectAsStateWithLifecycle()
    val expandedPaths by agentViewModel.expandedPaths.collectAsStateWithLifecycle()
    val expandingPath by agentViewModel.expandingPath.collectAsStateWithLifecycle()
    val fileOpPaths by agentViewModel.fileOpPaths.collectAsStateWithLifecycle()
    val browseState by agentViewModel.browseState.collectAsStateWithLifecycle()
    val browseSortMode by agentViewModel.browseSortMode.collectAsStateWithLifecycle()
    val browseClipboard by agentViewModel.browseClipboard.collectAsStateWithLifecycle()
    val pasteConflict by agentViewModel.pasteConflict.collectAsStateWithLifecycle()
    val chatSearchQuery by agentViewModel.chatSearchQuery.collectAsStateWithLifecycle()
    val chatSearchState by agentViewModel.chatSearchState.collectAsStateWithLifecycle()
    val activePluginSession by agentViewModel.activePluginSession.collectAsStateWithLifecycle()
    val pluginSessionGroups by agentViewModel.pluginSessionGroups.collectAsStateWithLifecycle()

    // ── 导出会话：SAF 保存文件 ──
    var pendingExportSessionId by remember { mutableStateOf<String?>(null) }
    var pendingExportSessionIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val sessionExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val sessionId = pendingExportSessionId
        if (uri != null && sessionId != null) {
            scope.launch {
                val os = withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri) }
                if (os != null) {
                    agentViewModel.exportSession(sessionId, os) { success ->
                        Toast.makeText(
                            context,
                            context.getString(if (success) R.string.chat_export_session_done else R.string.chat_export_session_failed),
                            if (success) Toast.LENGTH_SHORT else Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    Toast.makeText(context, context.getString(R.string.chat_export_session_failed), Toast.LENGTH_LONG).show()
                }
                pendingExportSessionId = null
            }
        } else {
            pendingExportSessionId = null
        }
    }

    // 批量导出：一次 SAF 选位置，打包 zip（包内每条为单条导出的 tar.gz）。
    val sessionsExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val ids = pendingExportSessionIds
        if (uri != null && ids.isNotEmpty()) {
            scope.launch {
                val os = withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri) }
                if (os != null) {
                    agentViewModel.exportSessions(ids, os) { success ->
                        Toast.makeText(
                            context,
                            context.getString(
                                if (success) R.string.chat_export_sessions_done else R.string.chat_export_sessions_failed,
                                ids.size
                            ),
                            if (success) Toast.LENGTH_SHORT else Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    Toast.makeText(context, context.getString(R.string.chat_export_sessions_failed), Toast.LENGTH_LONG).show()
                }
                pendingExportSessionIds = emptySet()
            }
        } else {
            pendingExportSessionIds = emptySet()
        }
    }

    // ── 大屏（平板横屏及以上）布局 ──
    val expanded = isExpandedWidth()
    // 大屏侧栏默认常驻，但允许用左上角按钮收起，把整幅宽度让给对话；收起状态跨旋转 / 重建保留。
    // 只在聊天页生效：终端 / 编辑器 / 设置都是全屏页，被侧栏挤窄反而难用，它们本身也不渲染侧栏。
    // 右栏工作台与内嵌页面仍按 expanded 判断，不随侧栏收起退回单栏。
    var sidebarCollapsed by rememberSaveable { mutableStateOf(false) }
    val permanentDrawer = expanded && !sidebarCollapsed
    // 用 modal 抽屉的只有两档：窄窗，以及大屏（平板横屏）把侧栏收起之后。
    // 中等宽度（平板竖屏）本就没有常驻侧栏，之前 `!permanentDrawer` 在这种窗口下一律为真，
    // 点侧栏项时会去 close 一个从未打开过的抽屉；这里只在实际开着时才关。
    val modalDrawerInUse = !expanded || sidebarCollapsed
    val modalDrawerOpen = modalDrawerInUse && drawerState.isOpen

    // 侧栏出现时刷一次文件列表：本地模式兼顾 inotify 漏事件，远程模式无 inotify 则完全靠它。
    // 不能直接盯 drawerState.isOpen：大屏常驻侧栏不走 ModalNavigationDrawer，drawerState 永远是 Closed；
    // 也不能只看「停在聊天页」：大屏侧栏收起后同样要能刷新。
    // 窄窗等抽屉开合动画停下来再刷，免得每次拉开 / 收起各触发一轮目录扫描。
    val drawerSettled = drawerState.currentValue == drawerState.targetValue
    val sidebarVisible = if (expanded) {
        currentRoute == "chat" && permanentDrawer
    } else {
        drawerSettled && drawerState.currentValue == DrawerValue.Open
    }

    // 侧栏动作的统一时序：移动端先把抽屉完整收回去，再执行切页/切会话等重活；
    // 否则内容重建会占住主线程，抽屉会在半途卡一下再继续。大屏侧栏常驻，直接执行。
    // 见 issue #413。
    fun closeDrawerThen(action: () -> Unit) {
        if (permanentDrawer) {
            action()
            return
        }
        scope.launch {
            drawerState.close()
            action()
        }
    }

    fun closeDrawerThenNavigate(route: String) = closeDrawerThen { navController.navigate(route) }

    // 普通侧栏菜单（收藏/设置）与浏览器一致：导航和收抽屉并行，避免先等抽屉完全收好
    // 再切页的两段式节奏；切会话这类会重建内容的操作仍走 closeDrawerThen。
    // 见 issue #426。
    fun navigateFromDrawer(route: String) {
        navController.navigate(route)
        if (modalDrawerOpen) scope.launch { drawerState.close() }
    }
    LaunchedEffect(sidebarVisible) {
        if (sidebarVisible) agentViewModel.refreshBrowse()
    }

    // 右栏工作台：大屏下编辑器 / 终端 / Git 与聊天并排，窄窗仍走全屏路由。
    var paneKind by rememberSaveable { mutableStateOf(WorkbenchPaneKind.NONE) }
    var paneEditorPath by rememberSaveable { mutableStateOf("") }
    var paneEditorLine by rememberSaveable { mutableIntStateOf(0) }
    // 附件「应用内预览」从右栏进入时直接开预览；文件树正常打开则回源码模式。
    var paneEditorPreview by rememberSaveable { mutableStateOf(false) }
    var paneSplit by rememberSaveable { mutableFloatStateOf(DEFAULT_PANE_SPLIT) }
    // 右栏编辑器有未保存修改时，换文件前先弹保存提示（窄窗全屏编辑器由返回键拦截，不经过这里）。
    val editorLeaveGuard = remember { EditorLeaveGuard() }

    // 右栏打开时返回键先收起它。限定聊天页：其他页面右栏不渲染，不能在那里吞掉返回事件。
    BackHandler(
        enabled = expanded && currentRoute == "chat" &&
            paneKind != WorkbenchPaneKind.NONE && !drawerState.isOpen
    ) {
        paneKind = WorkbenchPaneKind.NONE
    }

    // 大屏常驻侧栏展开时，返回键先收起侧栏而不是直接退出应用（与窄窗抽屉的返回键行为对齐）。
    BackHandler(enabled = permanentDrawer && currentRoute == "chat") {
        sidebarCollapsed = true
    }

    // 打开文件：大屏进右栏，窄窗跳全屏编辑器页。
    val openFile: (String, Int, Boolean) -> Unit = { filePath, line, fromDrawer ->
        if (expanded) {
            val apply = {
                paneEditorPath = filePath
                paneEditorLine = line
                paneEditorPreview = false
                paneKind = WorkbenchPaneKind.EDITOR
            }
            // 重复点同一个文件：内容不换，只是重新走到目标行（交给编辑器的行定位 effect），
            // 不必问「要不要保存」——保存与否都不影响结果。
            if (paneKind == WorkbenchPaneKind.EDITOR && paneEditorPath == filePath) {
                apply()
            } else {
                // 编辑器里有未保存修改时，由编辑器先弹保存提示，确认后再换。
                editorLeaveGuard.requestLeave(apply)
            }
            // 常驻侧栏不需要关；平板竖屏等仍用 modal 抽屉的情况下选完文件要收起。
            if (modalDrawerOpen) scope.launch { drawerState.close() }
        } else {
            scope.launch { drawerState.close() }
            navController.navigate(
                "editor?path=${android.net.Uri.encode(filePath)}&line=$line&drawer=$fromDrawer"
            )
        }
    }

    // 附件「应用内预览」：大屏进右栏编辑器并直接进预览模式，窄窗跳全屏编辑器预览页。
    val openFilePreview: (String) -> Unit = { filePath ->
        if (expanded) {
            val apply = {
                paneEditorPath = filePath
                paneEditorLine = 0
                paneEditorPreview = true
                paneKind = WorkbenchPaneKind.EDITOR
            }
            // 与 openFile 一致：右栏编辑器有未保存修改时先弹保存提示，确认后再切换。
            if (paneKind == WorkbenchPaneKind.EDITOR && paneEditorPath == filePath) {
                apply()
            } else {
                editorLeaveGuard.requestLeave(apply)
            }
            if (modalDrawerOpen) scope.launch { drawerState.close() }
        } else {
            scope.launch { drawerState.close() }
            navController.navigate(
                "editor?path=${android.net.Uri.encode(filePath)}&line=0&drawer=false&preview=true"
            )
        }
    }

    // 文件树里点文件：图片进内置全屏查看器、音视频进应用内播放器、APK 走系统安装器，其余仍进编辑器。
    val drawerImageViewerState = rememberImageViewerState()
    val drawerDecodeSpec = rememberViewerDecodeSpec()
    val drawerImageContext = LocalContext.current
    val drawerImageLoader = drawerImageContext.appImageLoader
    val drawerImageLoad = remember(agentViewModel.fileAccess, drawerDecodeSpec, drawerImageLoader) {
        chatImageLoader(
            drawerImageContext,
            drawerImageLoader,
            agentViewModel.fileAccess,
            drawerDecodeSpec.maxEdge,
            drawerDecodeSpec.maxPixels
        )
    }
    // 应用内音视频播放器（issue #91）：取源统一走 copyToLocal，远程 SSH 先整份下载。
    val drawerMediaViewerState = rememberMediaViewerState()
    val drawerMediaResolve = remember(agentViewModel.fileAccess) { mediaFileResolver(agentViewModel.fileAccess) }
    // 应用内 PDF 查看器（issue #176）：取源同走 copyToLocal，远程 SSH 先整份下载。
    val drawerPdfViewerState = rememberPdfViewerState()
    val drawerPdfResolve = remember(agentViewModel.fileAccess) { pdfFileResolver(agentViewModel.fileAccess) }
    // 按文件类型打开路径：图片进内置查看器、音视频进播放器、APK 走系统安装器，其余进编辑器。
    // 图片/音视频/APK 分支忽略 line，仅编辑器分支用它定位到目标行；fromDrawer 只影响窄窗下
    // 编辑器返回时是否重新展开侧栏（侧边栏入口 true，聊天区链接 false）。
    val openPathByType: (String, Int, Boolean) -> Unit = { path, line, fromDrawer ->
        val name = path.trimEnd('/').substringAfterLast('/')
        val ext = name.substringAfterLast('.', "").lowercase()
        val mediaKind = mediaKindOf(name)
        when {
            ext in PREVIEWABLE_IMAGE_EXTS -> drawerImageViewerState.show(
                ImageViewerRequest(listOf(ImageSource.ContainerPath(path)), name, ViewerOrigin.FILE_TREE)
            )
            mediaKind != null -> drawerMediaViewerState.show(
                MediaViewerRequest(
                    sources = listOf(MediaSource.ContainerPath(path)),
                    title = name,
                    kind = mediaKind,
                    origin = ViewerOrigin.FILE_TREE
                )
            )
            isPdfFile(name) -> drawerPdfViewerState.show(
                PdfViewerRequest(sources = listOf(PdfSource.ContainerPath(path)), title = name, origin = ViewerOrigin.FILE_TREE)
            )
            ext in INSTALLABLE_APK_EXTS -> scope.launch {
                openSentAttachment(
                    context,
                    AgentAttachment(
                        fileName = name,
                        containerPath = path,
                        localPath = "",
                        mimeType = ApkInstaller.APK_MIME_TYPE,
                        sizeBytes = 0L,
                        isImage = false
                    ),
                    agentViewModel.fileAccess
                )
            }
            else -> openFile(path, line, fromDrawer)
        }
    }
    val openTreeEntry: (String) -> Unit = { path ->
        openPathByType(path, 0, true)
    }

    // 终端 / Git：大屏在右栏内开合切换，窄窗跳全屏页。
    val openWorkbench: (WorkbenchPaneKind) -> Unit = { target ->
        if (expanded) {
            val next = if (paneKind == target) WorkbenchPaneKind.NONE else target
            // 从编辑器切走（含再点一次图标收起）同样会丢掉未保存的修改，走同一套确认。
            if (paneKind == WorkbenchPaneKind.EDITOR && next != WorkbenchPaneKind.EDITOR) {
                editorLeaveGuard.requestLeave { paneKind = next }
            } else {
                paneKind = next
            }
        } else {
            val route = when (target) {
                WorkbenchPaneKind.TERMINAL -> "terminal"
                WorkbenchPaneKind.GIT -> "git"
                WorkbenchPaneKind.BROWSER -> "browser"
                else -> "chat"
            }
            navController.navigate(route)
        }
    }

    // issue #271：侧栏底部的角色入口复用聊天页同一个角色切换抽屉，这里只递增信号。
    var roleSwitcherSignal by remember { mutableIntStateOf(0) }

    // 侧栏内容：modal 抽屉与大屏常驻栏共用同一份，不在两处重复几十行参数。
    val drawerBody: @Composable (Boolean) -> Unit = { animationsEnabled ->
        val roleSwitcherViewModel: RoleSwitcherViewModel = hiltViewModel()
        val drawerRoles by roleSwitcherViewModel.sheetRoles.collectAsStateWithLifecycle()
        val drawerRoleId = sessions.firstOrNull { it.id == currentSessionId }?.roleId
        val drawerRole = remember(drawerRoles, drawerRoleId) {
            roleSwitcherViewModel.resolveCurrentRole(drawerRoleId, drawerRoles)
        }
        CompositionLocalProvider(LocalChatAnimationsEnabled provides animationsEnabled) {
        ChatDrawerContent(
            sessions = sessions,
            currentSessionId = currentSessionId,
            pluginSessionGroups = pluginSessionGroups,
            currentPluginSessionId = activePluginSession?.id,
            onSelectPluginSession = { session ->
                closeDrawerThen { agentViewModel.openPluginSession(session) }
            },
            agentStates = agentStates,
            awaitingPermissionSessionIds = awaitingPermissionSessionIds,
            awaitingQuestionSessionIds = awaitingQuestionSessionIds,
            subSessionsByParent = subSessionsByParent,
            browseState = browseState,
            fileTreePrefs = fileTreeDisplayPrefs,
            browseSort = browseSortMode,
            onBrowseSortChange = { agentViewModel.setBrowseSortMode(it) },
            onCollapseToPath = { agentViewModel.collapseBrowseTo(it) },
            onToggleShowHiddenFiles = { settingsViewModel.setShowHiddenFiles(it) },
            expandedPaths = expandedPaths,
            expandingPath = expandingPath,
            fileOpPaths = fileOpPaths,
            clipboard = browseClipboard,
            pasteConflict = pasteConflict,
            onToggleExpand = { agentViewModel.toggleExpand(it) },
            onOpenFile = openTreeEntry,
            onOpenWith = { path ->
                // 交给系统应用打开（远程先整份下载到宿主再授权分享），不限文件类型。
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        runCatching { agentViewModel.fileAccess.copyToLocal(path) }.getOrNull()
                    }
                    if (file == null || !file.isFile) {
                        toastFileOpFailed(context, R.string.chat_open_file_missing)
                    } else {
                        openFileExternal(context, file, extToMimeType(path) ?: "")
                    }
                }
            },
            onRefreshBrowse = { agentViewModel.refreshBrowse() },
            onCreateFile = { parent, name ->
                agentViewModel.createBrowseFile(parent, name) { ok ->
                    if (!ok) toastFileOpFailed(context, R.string.file_browser_create_failed)
                }
            },
            onCreateFolder = { parent, name ->
                agentViewModel.createBrowseFolder(parent, name) { ok ->
                    if (!ok) toastFileOpFailed(context, R.string.file_browser_create_failed)
                }
            },
            onSearchFiles = { scope, query, onResult ->
                agentViewModel.searchRemoteFiles(scope, query, onResult)
            },
            onRenameEntry = { path, newName ->
                agentViewModel.renameBrowseEntry(path, newName) { ok ->
                    if (!ok) toastFileOpFailed(context, R.string.file_browser_rename_failed)
                }
            },
            onDeleteEntry = { path ->
                agentViewModel.deleteBrowseEntry(path) { ok ->
                    if (!ok) toastFileOpFailed(context, R.string.file_browser_delete_failed)
                }
            },
            onCopyEntry = { path, name ->
                agentViewModel.copyBrowseEntry(path, name)
            },
            onCutEntry = { path, name ->
                agentViewModel.cutBrowseEntry(path, name)
            },
            onPasteEntry = { targetDir, onResult ->
                agentViewModel.pasteBrowseEntry(targetDir, onResult)
            },
            onClearClipboard = { agentViewModel.clearBrowseClipboard() },
            onLoadDirectoryInfo = { path, onResult ->
                // 目录大小在 IO 后台递归统计（不侵入 FileAccessProvider 接口），完成后回主线程回填。
                scope.launch {
                    val info = withContext(Dispatchers.IO) {
                        runCatching { loadDirectoryInfoSync(agentViewModel.fileAccess, path) }.getOrNull()
                    }
                    onResult(info)
                }
            },
            workspaceName = currentWorkspace?.displayLabel.orEmpty(),
            currentRole = drawerRole,
            onOpenRoleSwitcher = { roleSwitcherSignal++ },
            onAddLocalFolder = { uri ->
                agentViewModel.addLocalFolder(uri) { ok ->
                    if (!ok) toastFileOpFailed(context, R.string.file_browser_add_folder_failed)
                }
            },
            onRemoveLocalFolder = { hostPath -> agentViewModel.removeLocalFolder(hostPath) },
            onUploadFiles = { dir, uris ->
                agentViewModel.uploadBrowseFiles(dir, uris) { ok ->
                    if (!ok) toastFileOpFailed(context, R.string.file_browser_upload_failed)
                }
            },
            onUploadFolder = { dir, uri ->
                agentViewModel.uploadBrowseFolder(dir, uri) { ok ->
                    if (!ok) toastFileOpFailed(context, R.string.file_browser_upload_failed)
                }
            },
            onShareEntries = { agentViewModel.shareEntries(it) },
            onSendSelectionToChat = { paths ->
                // 把选中容器路径转成 @引用 文本（工作区相对路径或容器绝对路径，单空格分隔、末尾一个空格），
                // 追加进当前会话输入框；本机文件夹等不可引用条目跳过（#330），容器系统绝对路径保留（#338）。
                val text = paths.mapNotNull { WorkspacePathMapper.toChatReference(it) }
                    .joinToString(" ") { "@$it" }.let { if (it.isEmpty()) "" else "$it " }
                // 聊天页在前台时插到输入框光标/选区处，不在前台退回末尾追加（#641）。
                if (text.isNotEmpty()) agentViewModel.insertInputDraft(text)
                if (modalDrawerOpen) scope.launch { drawerState.close() }
            },
            onExportEntries = { paths, uri ->
                agentViewModel.exportEntries(paths, uri) { ok ->
                    if (!ok) toastFileOpFailed(context, R.string.file_browser_export_failed)
                }
            },
            onImportFiles = { uris, dir ->
                agentViewModel.importFiles(uris, dir) { count ->
                    if (count > 0) {
                        android.widget.Toast.makeText(
                            context,
                            context.getString(R.string.file_browser_import_success, count),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        toastFileOpFailed(context, R.string.file_browser_import_failed)
                    }
                }
            },
            onCopyEntries = { agentViewModel.copyEntries(it) },
            onCutEntries = { agentViewModel.cutEntries(it) },
            onPasteEntries = {
                agentViewModel.pasteEntries(it) { ok ->
                    if (!ok) toastFileOpFailed(context, R.string.file_browser_paste_failed)
                }
            },
            batchCut = agentViewModel.browseBatchCut.collectAsStateWithLifecycle().value,
            onClearBatchCut = { agentViewModel.clearBatchCut() },
            onPasteOverwrite = { agentViewModel.pasteBrowseEntryOverwrite() },
            onCancelPasteOverwrite = { agentViewModel.clearPasteConflict() },
            onSelect = {
                val targetSessionId = it.id
                // 先收完抽屉再切会话：会话切换会重建整页消息，和收起动画抢主线程时
                // 抽屉会关到一半卡住、再突然补完（issue #413 回归）。
                closeDrawerThen {
                    agentViewModel.selectSession(targetSessionId)
                    // 从设置/其它页选会话时跳回聊天页，否则会留在原页（如设置页）
                    if (currentRoute != "chat") {
                        navController.navigate("chat") { popUpTo("chat") { inclusive = false } }
                    }
                }
            },
            onDelete = { agentViewModel.deleteSession(it.id) },
            onDeleteSessions = { agentViewModel.deleteSessions(it) },
            onRename = { session, title -> agentViewModel.renameSession(session.id, title) },
            onTogglePin = { agentViewModel.togglePinSession(it.id) },
            onExport = { session ->
                pendingExportSessionId = session.id
                val safeTitle = session.title.replace(Regex("[^\\w\\u4e00-\\u9fa5\\-]"), "_")
                sessionExportLauncher.launch("AiVerse-session-$safeTitle-${System.currentTimeMillis()}.tar.gz")
            },
            onExportSessions = { ids ->
                pendingExportSessionIds = ids
                sessionsExportLauncher.launch("AiVerse-sessions-${System.currentTimeMillis()}.zip")
            },
            onNavigateToBrowser = {
                if (expanded) {
                    openWorkbench(WorkbenchPaneKind.BROWSER)
                } else {
                    navigateFromDrawer("browser")
                }
            },
            onOpenFavorites = {
                navigateFromDrawer("favorites")
            },
            onNavigateToSettings = {
                navigateFromDrawer("settings")
            },
            searchQuery = chatSearchQuery,
            searchState = chatSearchState,
            onSearchQueryChange = { agentViewModel.updateChatSearchQuery(it) },
            onClearSearch = { agentViewModel.clearChatSearch() },
            onNewChat = {
                closeDrawerThen { agentViewModel.newSession() }
            },
            onOpenSearchHit = { hit ->
                closeDrawerThen { agentViewModel.openChatSearchHit(hit) }
            }
        )
        }
    }

    // 页面主体（NavHost）：大屏放进 Row 的右侧，窄窗放进 modal 抽屉容器里。
    val navBody: @Composable () -> Unit = {
        NavHost(
            navController = navController,
            startDestination = "chat",
            // 过渡期间退场页会向左移出自身区域，大屏下不夹住会画到左侧常驻会话侧栏上。
            modifier = Modifier.fillMaxSize().clipToBounds(),
            enterTransition = { pageEnter(forward = true) },
            exitTransition = { pageExit(forward = true) },
            popEnterTransition = { pageEnter(forward = false) },
            popExitTransition = { pageExit(forward = false) }
        ) {
            composable("chat") {
                // 聊天区内覆盖 LocalUriHandler：Markdown 链接点击默认经此 handler 派发。
                // 文件路径类链接（无 scheme 或 file://）拦下来跳编辑器，其余（http/https 等）仍走系统浏览器。
                val defaultUriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                // 导出产物的「分享」链接走系统分享面板；文件先取到宿主本地再交 FileProvider 授权。
                val shareExport = androidx.compose.ui.platform.LocalContext.current
                val fileShareExport = com.aiverse.core.ui.rememberFileShareExport()
                val shareFileByPath: (String) -> Unit = { path ->
                    scope.launch {
                        val ok = runCatching {
                            val local = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                agentViewModel.fileAccess.copyToLocal(path)
                            }
                            local to (local.name.substringAfterLast('.', "").lowercase())
                        }.getOrNull()
                        if (ok == null) {
                            Toast.makeText(
                                shareExport,
                                shareExport.getString(R.string.chat_export_share_failed),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            val (file, ext) = ok
                            val mime = if (ext == "md" || ext == "markdown") "text/markdown" else "application/octet-stream"
                            fileShareExport.shareFile(
                                file = file,
                                mimeType = mime,
                                chooserTitle = shareExport.getString(R.string.chat_export_share_chooser),
                                onResult = { success ->
                                    if (!success) {
                                        Toast.makeText(
                                            shareExport,
                                            shareExport.getString(R.string.chat_export_share_failed),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                    }
                }
                // 用 rememberUpdatedState 持有分享回调，避免 remember 闭包捕获陈旧 lambda。
                val currentShareFile by androidx.compose.runtime.rememberUpdatedState(shareFileByPath)
                val fileUriHandler = remember(defaultUriHandler, expanded) {
                    FileAwareUriHandler(
                        delegate = defaultUriHandler,
                        onOpenFile = { filePath, line -> openPathByType(filePath, line, false) },
                        onShareFile = { path -> currentShareFile(path) }
                    )
                }
                val paneOpen = expanded && paneKind != WorkbenchPaneKind.NONE
                // 拖动把手时要把位移像素换算成分栏比例，所以记下容器实测宽度与左栏宽度。
                var rowWidthPx by remember { mutableIntStateOf(0) }
                var leftPaneWidthPx by remember { mutableIntStateOf(0) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .onSizeChanged { rowWidthPx = it.width }
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(if (paneOpen) paneSplit else 1f)
                                .onSizeChanged { leftPaneWidthPx = it.width }
                        ) {
                            // 聊天页底图：仅聊天路由挂载，置于内容（AIChatPanel）之下。
                            // 先声明即在下层，且 bgPath 为 null 时 ChatBackground 不绘制任何东西。
                            // 注意：navBody 在顶层 AppNavigation 内，只能用 settingsViewModel，拿不到 Activity 的 repository 成员。
                            val chatBgPath by settingsViewModel.backgroundImagePath.collectAsStateWithLifecycle()
                            val chatBgMask by settingsViewModel.backgroundAlpha.collectAsStateWithLifecycle()
                            val chatBgMode by settingsViewModel.backgroundMode.collectAsStateWithLifecycle()
                            val chatBgPortraitHeight by settingsViewModel.backgroundPortraitHeight.collectAsStateWithLifecycle()
                            val chatBgThemeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
                            val chatBgDarkTheme = when (chatBgThemeMode) {
                                AppThemeMode.AUTO -> isSystemInDarkTheme()
                                AppThemeMode.DARK -> true
                                AppThemeMode.LIGHT -> false
                            }
                            ChatBackground(
                                backgroundPath = chatBgPath,
                                mask = chatBgMask,
                                mode = chatBgMode,
                                portraitHeight = chatBgPortraitHeight,
                                isDarkTheme = chatBgDarkTheme
                            )
                            // 插件「待升级」提示条数据源：进程级单例，启动时已在 onCreate 触发 refresh()。
                            val pendingPluginUpdates by pluginUpdateNotifier.pending.collectAsStateWithLifecycle()
                            CompositionLocalProvider(
                                androidx.compose.ui.platform.LocalUriHandler provides fileUriHandler,
                                LocalChatPanelOpacity provides (chatPanelOpacity / 100f).coerceIn(0.1f, 1f)
                            ) {
                                AIChatPanel(
                                    viewModel = agentViewModel,
                                    settingsViewModel = settingsViewModel,
                                    workspaceViewModel = workspaceViewModel,
                                    openRoleSwitcherSignal = roleSwitcherSignal,
                                    onRoleSwitcherSignalConsumed = { roleSwitcherSignal = 0 },
                                    // 窄窗拉开 modal 抽屉；大屏则始终是常驻侧栏的开关：展开时收起，收起时展开。
                                    onOpenDrawer = {
                                        if (expanded) sidebarCollapsed = !sidebarCollapsed
                                        else scope.launch { drawerState.open() }
                                    },
                                    showMenuButton = true,
                                    onNavigateToTerminal = {
                                        openWorkbench(WorkbenchPaneKind.TERMINAL)
                                        // 引导第 1 步：终端入口现在收在「···」菜单里，
                                        // 用户从菜单点「终端」也要算完成该步，不能卡住不动。
                                        if (onboardingUiState.active &&
                                            onboardingUiState.step == OnboardingStep.OPEN_TERMINAL
                                        ) {
                                            onboardingCoordinator.nextStep()
                                        }
                                    },
                                    onNavigateToGit = { openWorkbench(WorkbenchPaneKind.GIT) },
                                    onNavigateToBrowser = { openWorkbench(WorkbenchPaneKind.BROWSER) },
                                    onNavigateToHistory = { navController.navigate("history") },
                                    terminalActive = paneOpen && paneKind == WorkbenchPaneKind.TERMINAL,
                                    gitActive = paneOpen && paneKind == WorkbenchPaneKind.GIT,
                                    browserActive = paneOpen && paneKind == WorkbenchPaneKind.BROWSER,
                                    onboardingStep = if (onboardingUiState.active) onboardingUiState.step else null,
                                    onSelectModelInOnboarding = {
                                        if (onboardingUiState.active && onboardingUiState.step == OnboardingStep.SIMULATE_CHOOSE_MODEL) {
                                            onboardingCoordinator.nextStep()
                                        }
                                    },
                                    onDismissModelSheetInOnboarding = {
                                        if (onboardingUiState.active && onboardingUiState.step == OnboardingStep.SIMULATE_CHOOSE_MODEL) {
                                            onboardingCoordinator.goToStep(OnboardingStep.OPEN_MODEL_PICKER)
                                        }
                                    },
                                    onOpenProviders = {
                                        navController.navigate("settings?section=providers&from=chat")
                                        if (modalDrawerOpen) scope.launch { drawerState.close() }
                                    },
                                    onOpenSearchProviders = {
                                        navController.navigate("settings?section=search_provider&from=chat")
                                        if (modalDrawerOpen) scope.launch { drawerState.close() }
                                    },
                                    onOpenMcp = {
                                        navController.navigate("settings?section=mcp&from=chat")
                                        if (modalDrawerOpen) scope.launch { drawerState.close() }
                                    },
                                    onOpenSkills = {
                                        navController.navigate("settings?section=skills&from=chat")
                                        if (modalDrawerOpen) scope.launch { drawerState.close() }
                                    },
                                    onOpenOptimizeModelSettings = {
                                        navController.navigate("settings?section=default_models&from=chat")
                                        if (modalDrawerOpen) scope.launch { drawerState.close() }
                                    },
                                    onOpenRoles = {
                                        navController.navigate("settings?section=roles&from=chat")
                                        // 从角色抽屉点「管理」跳设置页时收起侧栏，避免设置页背后还压着一层抽屉。
                                        if (modalDrawerOpen) scope.launch { drawerState.close() }
                                    },
                                    pluginUpdateCount = pendingPluginUpdates.size,
                                    onOpenPlugins = {
                                        navController.navigate("settings?section=plugins&from=chat&tab=installed")
                                        if (modalDrawerOpen) scope.launch { drawerState.close() }
                                    },
                                    onDismissPluginUpdate = { pluginUpdateNotifier.dismiss() },
                                    onOpenInEditor = openFilePreview
                                )
                            }
                        }
                        if (paneOpen) {
                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            WorkbenchPaneContent(
                                kind = paneKind,
                                editorPath = paneEditorPath,
                                editorLine = paneEditorLine,
                                editorPreview = paneEditorPreview,
                                onClose = { paneKind = WorkbenchPaneKind.NONE },
                                onOpenFile = { path -> openFile(path, 0, false) },
                                onAskAgent = { prompt ->
                                    agentViewModel.appendInputDraftCreatingSession(prompt)
                                },
                                // rc5 的平板右栏脏状态确认：主分支把调用重构进了 if (paneOpen)，
                                // 故把该参数落在这里，而不是保留旧位置那份重复调用
                                editorLeaveGuard = editorLeaveGuard,
                                modifier = Modifier.weight(1f - paneSplit)
                            )
                        }
                    }
                    if (paneOpen && leftPaneWidthPx > 0) {
                        VerticalSplitHandle(
                            anchorX = leftPaneWidthPx,
                            onDragDelta = { dx ->
                                if (rowWidthPx > 0) {
                                    paneSplit = (paneSplit + dx / rowWidthPx)
                                        .coerceIn(MIN_PANE_SPLIT, MAX_PANE_SPLIT)
                                }
                            }
                        )
                    }
                }
            }
            composable(
                route = "settings?section={section}&from={from}&tab={tab}",
                arguments = listOf(
                    navArgument("section") { type = NavType.StringType; defaultValue = "" },
                    navArgument("from") { type = NavType.StringType; defaultValue = "" },
                    navArgument("tab") { type = NavType.StringType; defaultValue = "" }
                )
            ) { backStackEntry ->
                val sectionArg = backStackEntry.arguments?.getString("section").orEmpty()
                val fromChat = backStackEntry.arguments?.getString("from") == "chat"
                val pluginTabArg = backStackEntry.arguments?.getString("tab").orEmpty()
                // 设置页主菜单按系统返回：与顶栏返回一致（回聊天页；聊天快捷入口进来的直接回聊天不弹抽屉）。
                // 子 section 的返回由 SettingsScreen 内部 BackHandler 优先处理（回父菜单）。
                BackHandler {
                    navController.popBackStack()
                    if (!expanded && !fromChat) scope.launch { drawerState.open() }
                }
                // 复用 Activity 级 settingsViewModel（MainActivity 顶部已创建并 init），
                // 避免进入设置页时再建一个 NavBackStackEntry 级实例、重复跑 init 与 9 路 flow 订阅，
                // 这是侧边栏点设置「卡一下」的主因。
                SettingsScreen(
                    viewModel = settingsViewModel,
                    initialSection = sectionArg,
                    fromChat = fromChat,
                    initialPluginTab = pluginTabArg,
                    onNavigateBack = {
                        navController.popBackStack()
                        // 从聊天快捷入口进设置页时，返回直接回聊天页，不弹抽屉。
                        if (!expanded && !fromChat) scope.launch { drawerState.open() }
                    },
                    onStopAllAndCloseTerminal = { agentViewModel.stopAllAndCloseTerminal() },
                    onRerunOnboarding = {
                        // 从设置页「重新运行引导」：清状态回 in_progress、激活引导并回聊天页。
                        scope.launch {
                            onboardingRepository.resetToInProgress()
                            onboardingCoordinator.resetAndStart()
                            navController.navigate("chat") {
                                popUpTo("chat") { inclusive = false }
                            }
                        }
                    },
                    onboardingStep = onboardingUiState.step.takeIf { onboardingUiState.active },
                    onOnboardingModelAdded = {
                        if (onboardingUiState.active && onboardingUiState.step == OnboardingStep.SIMULATE_FETCH_DIALOG) {
                            navController.popBackStack()
                            onboardingCoordinator.nextStep()
                        }
                    },
                    onOnboardingDismissFetchDialog = {
                        if (onboardingUiState.active && onboardingUiState.step == OnboardingStep.SIMULATE_FETCH_DIALOG) {
                            onboardingCoordinator.goToStep(OnboardingStep.PROVIDER_FETCH_MODELS)
                        }
                    },
                    onOpenSessionInChat = { sessionId ->
                        agentViewModel.selectSession(sessionId)
                        // 从会话管理页跳回聊天页并选中该会话；已在聊天页时无需导航。
                        if (currentRoute != "chat") {
                            navController.navigate("chat") { popUpTo("chat") { inclusive = false } }
                        }
                    },
                    // 会话列表由 DAO Flow（getRootSessionsByWorkspace）派生，增删改自动刷新聊天侧，无需手动重建。
                    onSessionsMutated = { }
                )
            }
            composable("favorites") {
                val favoriteViewModel: com.aiverse.feature.agent.presentation.FavoriteViewModel =
                    androidx.hilt.navigation.compose.hiltViewModel()
                com.aiverse.feature.agent.presentation.FavoritesScreen(
                    viewModel = favoriteViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenDetail = { id -> navController.navigate("favorites/$id") }
                )
            }
            composable("history") {
                com.aiverse.feature.agent.presentation.HistoryScreen(
                    viewModel = agentViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenSession = { sessionId ->
                        agentViewModel.selectSession(sessionId)
                        navController.popBackStack()
                    },
                    onOpenSearch = { navController.navigate("chatSearch") }
                )
            }
            composable("chatSearch") {
                com.aiverse.feature.agent.presentation.ChatSearchScreen(
                    viewModel = agentViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenHit = { hit ->
                        agentViewModel.openChatSearchHit(hit)
                        // 命中后直接回到聊天页查看定位高亮（搜索页由历史记录页进入，栈为 chat/history/chatSearch）。
                        navController.popBackStack(route = "chat", inclusive = false)
                    }
                )
            }
            composable(
                route = "favorites/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { entry ->
                val favoriteId = entry.arguments?.getString("id")
                val favoriteViewModel: com.aiverse.feature.agent.presentation.FavoriteViewModel =
                    androidx.hilt.navigation.compose.hiltViewModel()
                com.aiverse.feature.agent.presentation.FavoritesDetailScreen(
                    viewModel = favoriteViewModel,
                    favoriteId = favoriteId,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable("terminal") { entry ->
                val terminalViewModel: TerminalViewModel = hiltViewModel()
                TerminalScreen(
                    viewModel = terminalViewModel,
                    onNavigateBack = {
                        // 退场期间仍可能收到点击，不能弹出已经成为当前页的聊天首页。
                        if (navController.currentBackStackEntry === entry) {
                            navController.popBackStack()
                        }
                    }
                )
            }
            composable("browser") {
                val browserViewModel: com.aiverse.feature.browser.presentation.BrowserViewModel = hiltViewModel()
                BrowserScreen(
                    browserManager = browserViewModel.browserManager,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable("git") {
                val gitViewModel: GitViewModel = hiltViewModel()
                GitScreen(
                    viewModel = gitViewModel,
                    onNavigateToCredentials = { navController.navigate("credentials") },
                    onNavigateBack = { navController.popBackStack() },
                    onOpenFile = { path -> openFile(path, 0, false) },
                    onAskAgent = { prompt ->
                        agentViewModel.appendInputDraftCreatingSession(prompt)
                        navController.popBackStack()
                    }
                )
            }
            composable("credentials") {
                val credentialViewModel: com.aiverse.feature.credentials.presentation.CredentialViewModel = hiltViewModel()
                CredentialScreen(
                    viewModel = credentialViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(
                route = "editor?path={path}&line={line}&drawer={drawer}&preview={preview}",
                arguments = listOf(
                    navArgument("path") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("line") {
                        type = NavType.IntType
                        defaultValue = 0
                    },
                    navArgument("drawer") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument("preview") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { entry ->
                // 从侧边栏文件页进入时返回要重新弹出抽屉（否则看完一个文件就得重新拉开抽屉进目录）；
                // 从聊天区链接进入时返回应回到聊天，不弹抽屉。
                val openDrawerOnBack = entry.arguments?.getBoolean("drawer") ?: false
                CodeEditorScreen(
                    path = entry.arguments?.getString("path").orEmpty(),
                    initialLine = entry.arguments?.getInt("line") ?: 0,
                    startInPreview = entry.arguments?.getBoolean("preview") ?: false,
                    onBack = {
                        navController.popBackStack()
                        if (openDrawerOnBack && !expanded) scope.launch { drawerState.open() }
                    }
                )
            }
        }
    }

    CompositionLocalProvider(
        LocalOnboardingTargetRegistry provides onboardingRegistry,
        LocalImageViewer provides drawerImageViewerState
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
    // 文件树里点开的图片/音视频走这个查看器/播放器；聊天面板自带一套，两层互不影响。
    // 三个宿主都注入文件操作菜单 slot：仅当请求 origin == FILE_TREE 时右上三点才弹出（聊天/Markdown 不受影响）。
    // slot 内部弹 ViewerFileActionSheet，复用 agentViewModel 的文件操作回调；动作只关 sheet，
    // 仅删除在确认成功后才 onDismissViewer 退出预览回文件树。
    ImageViewerHost(
        state = drawerImageViewerState,
        load = drawerImageLoad,
        peek = motionAwarePeek(agentViewModel.fileAccess),
        actions = { request, onDismissViewer ->
            val path = request.sources.filterIsInstance<ImageSource.ContainerPath>().firstOrNull()?.path
            if (path != null) {
                ViewerFileActionSheet(path, request.title, agentViewModel, scope, onDismissViewer)
            }
        }
    )
    MediaPlayerHost(
        state = drawerMediaViewerState,
        resolve = drawerMediaResolve,
        actions = { request, onDismissViewer ->
            val path = request.sources.filterIsInstance<MediaSource.ContainerPath>().firstOrNull()?.path
            if (path != null) {
                ViewerFileActionSheet(path, request.title, agentViewModel, scope, onDismissViewer)
            }
        }
    )
    PdfViewerHost(
        state = drawerPdfViewerState,
        resolve = drawerPdfResolve,
        actions = { request, onDismissViewer ->
            val path = request.sources.filterIsInstance<PdfSource.ContainerPath>().firstOrNull()?.path
            if (path != null) {
                ViewerFileActionSheet(path, request.title, agentViewModel, scope, onDismissViewer)
            }
        }
    )
    if (expanded) {
        // 大屏不套 ModalNavigationDrawer：侧栏常驻在左，抽屉那套 scrim / 手势 / 锚点在这里完全用不上。
        // 侧栏只在聊天页展开：设置页自己就是「菜单 + 详情」两栏，外面再套一层会话侧栏就成了三栏。
        // 宽度走补间而不是直接增删，否则右侧区域宽度突变，切页时会明显闪一下；
        // 时长与页面过渡取同一个值，两段动画同时收尾。
        val sidebarWidth by animateDpAsState(
            targetValue = if (currentRoute == "chat" && !sidebarCollapsed) drawerWidth() else 0.dp,
            animationSpec = tween(durationMillis = PAGE_MOTION_MS),
            label = "sidebar-width"
        )
        // 侧栏完全收起后整棵子树离开组合，要拿 SaveableStateHolder 接住内部状态，
        // 否则每次从设置页回来 tab 都跳回「会话」、文件树滚动位置也丢。
        val sidebarStateHolder = rememberSaveableStateHolder()
        Row(modifier = Modifier.fillMaxSize()) {
            if (sidebarWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .width(sidebarWidth)
                        .fillMaxHeight()
                        .clipToBounds()
                ) {
                    // 内容按完整宽度渲染再裁剪：收起过程中不去重排侧栏内部布局。
                    Box(
                        modifier = Modifier
                            .width(drawerWidth())
                            .fillMaxHeight()
                    ) {
                        sidebarStateHolder.SaveableStateProvider("chat-sidebar") {
                            drawerBody(currentRoute == "chat" && sidebarWidth > 0.dp)
                        }
                    }
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Box(modifier = Modifier.weight(1f)) {
                navBody()
            }
        }
    } else {
        ModalNavigationDrawer(
            drawerState = drawerState,
            // 抽屉自带的 scrim 是半透明黑，开合动画期间会盖在右侧聊天区上，
            // 造成「点 ☰ 打开 / 按返回收起时聊天区先变黑再恢复」的闪黑（用户反馈 bug）。
            // 这里显式设为透明：聊天区在抽屉开合时保持原色，不再被 scrim 扫黑；
            // 抽屉与内容的层次仍由 drawerContainerColor（pageBackground）与抽屉内容自身区分。
            scrimColor = Color.Transparent,
            // 仅在聊天页启用手势滑出；其他页面禁止（但已打开时始终可关闭）。
            gesturesEnabled = currentRoute == "chat" || drawerState.isOpen,
            drawerContent = {
                ModalDrawerSheet(
                    drawerShape = RectangleShape,
                    // 外层 sheet 优先跟随插件声明的 drawerColor：带透明度时半透明效果不会被外层不透明底色盖住；
                    // 无插件声明时回退页面背景。内层抽屉内容取色与这里保持一致。
                    drawerContainerColor = pluginDrawerBackground(settingsPageBackground()),
                    drawerTonalElevation = 0.dp,
                    // 底部导航栏留白已由抽屉内容的 imeInset 垫一次（ChatDrawer.kt），sheet 默认
                    // windowInsets（Vertical + Start）再垫一份会让侧栏底部空出两份导航栏高度；
                    // 这里只摘掉 Bottom，Top 与 Start 保持默认口径。
                    windowInsets = WindowInsets.systemBars.only(
                        WindowInsetsSides.Start + WindowInsetsSides.Top
                    ),
                    // 不在 sheet 上叠 .shadow(clip=false)：这层 RenderNode 图形修饰会干扰 ModalNavigationDrawer
                    // 自带 scrim 的合成（表现为手势滑出不变暗、点 ☰ 暗一下即恢复）。抽屉层次感交给
                    // drawerTonalElevation / drawerContainerColor（scrim 已在上方显式透明，不再参与层次），宽度仍走 drawerWidth()。
                    modifier = Modifier.width(drawerWidth())
                ) {
                    drawerBody(
                        drawerState.currentValue == DrawerValue.Open ||
                            drawerState.targetValue == DrawerValue.Open
                    )
                }
            }
        ) {
            navBody()
        }
    }

    // 检查更新弹窗（全局宿主：自动检测与关于页手动检查共用，覆盖所有页面）
    val updateCheckState by settingsViewModel.updateCheckState.collectAsStateWithLifecycle()
    val updateCheckVisible by settingsViewModel.updateCheckVisible.collectAsStateWithLifecycle()
    if (agreementAccepted && updateCheckVisible && updateCheckState != UpdateCheckUiState.Idle) {
        val version = remember {
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
            }.getOrDefault("unknown")
        }
        UpdateCheckDialog(
            state = updateCheckState,
            currentVersion = version,
            canInstallInApp = settingsViewModel.inAppInstallSupported,
            onDismiss = { settingsViewModel.dismissUpdateCheck() },
            onOpenRelease = { tag ->
                openUrl(context, githubReleaseUrl(tag))
                settingsViewModel.dismissUpdateCheck()
            },
            onDownload = { settingsViewModel.downloadAndInstall() }
        )
    }

    // 首次启动引导覆层（覆盖所有路由之上，全程常驻顶层，页面切换平滑过渡绝不闪烁）。
    if (agreementAccepted && onboardingUiState.active) {
        // 步骤二（从终端返回）：容器环境安装完成前不显示引导（终端页展示安装进度），完成后才提示按左上角返回。
        val backStep = onboardingStateHolder.state.value.step
        if (backStep != OnboardingStep.BACK_FROM_TERMINAL || containerReady) {
        OnboardingOverlay(
            stateHolder = onboardingStateHolder,
            coordinator = onboardingCoordinator,
            registry = onboardingRegistry,
            onNextStep = {
                val step = onboardingStateHolder.state.value.step
                when (step) {
                    OnboardingStep.OPEN_TERMINAL -> {
                        navController.navigate("terminal")
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.BACK_FROM_TERMINAL -> {
                        if (isContainerReady()) {
                            navController.popBackStack()
                            onboardingCoordinator.nextStep()
                        } else {
                            showBackConfirm = true
                        }
                    }
                    OnboardingStep.OPEN_SIDEBAR -> {
                        // 大屏侧栏本来就常驻，这里相当于「确保它展开」，不能再往 modal 抽屉里叠一层；
                        // 窄窗才真正拉开抽屉。
                        if (expanded) sidebarCollapsed = false else scope.launch { drawerState.open() }
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.ENTER_SETTINGS -> {
                        closeDrawerThenNavigate("settings")
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.CONFIG_PROVIDER -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.PROVIDER_ADD -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.PROVIDER_CONFIG_INFO -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.PROVIDER_FETCH_MODELS -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.SIMULATE_FETCH_DIALOG -> {
                        val current = settingsViewModel.providers.value.firstOrNull()
                        if (current != null && current.models.isEmpty()) {
                            settingsViewModel.saveProvider(current.copy(models = listOf("deepseek-v4-flash")))
                        }
                        navController.popBackStack()
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.OPEN_MODEL_PICKER -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.SIMULATE_CHOOSE_MODEL -> {
                        val current = settingsViewModel.providers.value.firstOrNull()
                        if (current != null && current.models.isNotEmpty()) {
                            agentViewModel.setSessionProviderModel(current.id, current.effectiveModel.ifEmpty { current.models.firstOrNull().orEmpty() })
                        }
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.SEND_MESSAGE -> {
                        onboardingCoordinator.complete()
                    }
                }
            },
            onTargetClick = {
                val step = onboardingStateHolder.state.value.step
                when (step) {
                    OnboardingStep.OPEN_TERMINAL -> {
                        navController.navigate("terminal")
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.BACK_FROM_TERMINAL -> {
                        if (isContainerReady()) {
                            navController.popBackStack()
                            onboardingCoordinator.nextStep()
                        } else {
                            showBackConfirm = true
                        }
                    }
                    OnboardingStep.OPEN_SIDEBAR -> {
                        // 大屏侧栏本来就常驻，这里相当于「确保它展开」，不能再往 modal 抽屉里叠一层；
                        // 窄窗才真正拉开抽屉。
                        if (expanded) sidebarCollapsed = false else scope.launch { drawerState.open() }
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.ENTER_SETTINGS -> {
                        closeDrawerThenNavigate("settings")
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.CONFIG_PROVIDER -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.PROVIDER_ADD -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.PROVIDER_CONFIG_INFO -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.PROVIDER_FETCH_MODELS -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.SIMULATE_FETCH_DIALOG -> {
                        val current = settingsViewModel.providers.value.firstOrNull()
                        if (current != null && current.models.isEmpty()) {
                            settingsViewModel.saveProvider(current.copy(models = listOf("deepseek-v4-flash")))
                        }
                        navController.popBackStack()
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.OPEN_MODEL_PICKER -> {
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.SIMULATE_CHOOSE_MODEL -> {
                        val current = settingsViewModel.providers.value.firstOrNull()
                        if (current != null && current.models.isNotEmpty()) {
                            agentViewModel.setSessionProviderModel(current.id, current.effectiveModel.ifEmpty { current.models.firstOrNull().orEmpty() })
                        }
                        onboardingCoordinator.nextStep()
                    }
                    OnboardingStep.SEND_MESSAGE -> {
                        onboardingCoordinator.complete()
                    }
                }
            }
        )
        }
        if (showBackConfirm) {
            AlertDialog(
                onDismissRequest = { showBackConfirm = false },
                title = { Text(context.getString(R.string.onboarding_back_confirm_title)) },
                text = { Text(context.getString(R.string.onboarding_back_confirm_message)) },
                confirmButton = {
                    TextButton(onClick = {
                        showBackConfirm = false
                        navController.popBackStack()
                        onboardingCoordinator.nextStep()
                    }) { Text(context.getString(R.string.onboarding_back_confirm_leave)) }
                },
                dismissButton = {
                    TextButton(onClick = { showBackConfirm = false }) {
                        Text(context.getString(R.string.onboarding_back_confirm_wait))
                    }
                }
            )
        }

    }
    }
    }
}

/** 侧边栏文件页写操作失败提示（新建 / 重命名 / 删除共用）。 */
private fun toastFileOpFailed(context: android.content.Context, messageRes: Int) {
    Toast.makeText(context, context.getString(messageRes), Toast.LENGTH_SHORT).show()
}

/**
 * 聊天区 Markdown 链接处理：把「容器文件路径」链接拦下来交给 [onOpenFile] 打开编辑器，
 * 其余（http/https/mailto 等网址）委托给系统默认 [delegate]（浏览器）。
 *
 * 另外识别 `share:` 前缀（如 `share:.aiverse/export/session-x.md`）：交给 [onShareFile] 走系统分享面板，
 * 供 /export 导出产物拉第三方应用打开；普通 md 链接没有这个前缀，仍进内置编辑器。
 *
 * 约定：AI 用 `[显示文本](路径)` 输出可点击路径，路径可带 `:行号` 后缀（如 `~/workspace/a.kt:42`）。
 */
private class FileAwareUriHandler(
    private val delegate: androidx.compose.ui.platform.UriHandler,
    private val onOpenFile: (path: String, line: Int) -> Unit,
    private val onShareFile: (path: String) -> Unit = {}
) : androidx.compose.ui.platform.UriHandler {
    override fun openUri(uri: String) {
        // 分享链接：`share:` 后接相对/容器路径，只由 /export 提示生成，不影响普通文件链接。
        if (uri.startsWith(SHARE_LINK_SCHEME, ignoreCase = true)) {
            val target = uri.substring(SHARE_LINK_SCHEME.length).trim()
            if (target.isNotBlank()) onShareFile(splitPathAndLine(target).first)
            return
        }
        val filePath = asChatFilePath(uri)
        if (filePath == null) {
            delegate.openUri(normalizeBrowserUri(uri))
            return
        }
        val (path, line) = splitPathAndLine(filePath)
        onOpenFile(path, line)
    }
}

/** 导出提示里的「分享」链接前缀：与普通文件链接区分，避免所有 md 都变成分享。 */
private const val SHARE_LINK_SCHEME = "share:"

/** 带 `//` 的层级式 scheme：`http://`、`https://`、`file://`、`content://` 等。 */
private val HIERARCHICAL_SCHEME = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://")

/**
 * 不带 `//` 的网址型 scheme 只能白名单枚举：scheme 语法允许 `.`，因此工作区根目录下的
 * 文件链接 `notes.md:12` 与 `mailto:x` 在语法上无从区分，按「有冒号即网址」判定会让
 * 这类链接被丢给浏览器而点不开。
 */
private val OPAQUE_URL_SCHEME = Regex(
    "^(mailto|tel|sms|smsto|geo|data|market|intent|about|javascript):",
    RegexOption.IGNORE_CASE
)

/**
 * 常见网页顶级域名。GFM 会把裸写的 `www.example.com` 自动识别成链接，但这类链接没有
 * `http(s)://` scheme；若直接当文件路径，就会打开一个不存在的空文件（用户反馈的误判）。
 * `.md`/`.sh`/`.py` 等同时是国家级域名却更常作为源码后缀，统一排除，避免把 `README.md`
 * 当成网址。列表覆盖常见站点后缀，未收录的新 TLD 仍可按显式 scheme 正常打开。
 */
private val WEB_TLDS = setOf(
    "com", "cn", "net", "org", "io", "dev", "app", "ai", "info", "biz",
    "me", "co", "uk", "us", "jp", "hk", "tw", "sg", "de", "fr", "ru", "au", "ca", "in",
    "edu", "gov", "mil", "top", "xyz", "site", "tech", "online", "cloud", "store", "shop",
    "art", "blog", "wiki", "news", "live", "tv", "cc", "vip", "pro", "work", "world",
    "space", "website", "fun", "science", "group", "club", "design", "studio", "link",
    "host", "zone", "email", "network", "digital", "agency", "media", "ltd", "plus"
)

/** 同时是网页 TLD、但更常作为文件后缀的尾缀，必须优先按文件处理。 */
private val FILE_EXTENSIONS_THAT_ARE_TLDS = setOf(
    "md", "markdown", "sh", "bash", "zsh", "py", "rs", "kt", "kts", "ts", "tsx",
    "js", "jsx", "java", "go", "rb", "php", "cs", "c", "h", "cpp", "hpp", "swift",
    "json", "jsonc", "yaml", "yml", "toml", "ini", "conf", "cfg", "properties", "xml",
    "html", "htm", "css", "txt", "text", "log", "csv", "sql", "gradle", "env",
    "gitignore", "lock", "png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "ico",
    "pdf", "apk", "zip", "tar", "gz", "rar", "7z", "mp3", "mp4", "mov", "webm"
)

/**
 * 裸写网址判定：无 scheme、host 至少两段、末段是常见网页 TLD（或显式 `www.` 开头）。
 * 带路径的 `example.com/docs` 也按网址；真正的相对文件路径通常首段不带域名后缀，
 * 不会命中。`.md` 等源码后缀优先判文件，避免误伤 `README.md`、`script.sh`。
 */
private fun looksLikeBareWebUrl(uri: String): Boolean {
    if (HIERARCHICAL_SCHEME.containsMatchIn(uri) || OPAQUE_URL_SCHEME.containsMatchIn(uri)) return false
    val authority = uri.substringBefore('/').substringBefore('?').substringBefore('#')
    if (authority.isBlank() || authority.contains(' ')) return false
    val host = authority.substringBefore(':')
    val labels = host.split('.')
    if (labels.size < 2 || labels.any { it.isBlank() }) return false
    val tld = labels.last().lowercase()
    if (tld in FILE_EXTENSIONS_THAT_ARE_TLDS) return false
    return host.startsWith("www.", ignoreCase = true) || tld in WEB_TLDS
}

/** 裸写网址补成 https，交给系统浏览器；已有 scheme 的链接原样返回。 */
internal fun normalizeBrowserUri(uri: String): String =
    if (looksLikeBareWebUrl(uri)) "https://$uri" else uri

private val TRAILING_LINE = Regex("^(.*):(\\d+)$")

/** 文件树里点击即在内置查看器预览的图片格式（与 sendFile 的图片判定一致）。 */
private val PREVIEWABLE_IMAGE_EXTS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg")

/** 文件树里点击即调系统安装器的安装包格式。 */
private val INSTALLABLE_APK_EXTS = setOf("apk", "apks", "xapk")

/** 聊天区链接目标 → 归一化后的文件路径；判定为网址（非 `file` scheme）时返回 null。 */
internal fun asChatFilePath(uri: String): String? {
    val hierarchical = HIERARCHICAL_SCHEME.find(uri)?.groupValues?.get(1)?.lowercase()
    return when {
        hierarchical == "file" -> android.net.Uri.decode(uri.removePrefix("file://"))
        hierarchical != null -> null // http/https/content 等交给系统
        OPAQUE_URL_SCHEME.containsMatchIn(uri) -> null // mailto/tel 等
        looksLikeBareWebUrl(uri) -> null // GFM 自动链接的裸域名（如 www.baidu.com）交给浏览器
        else -> uri // 容器绝对路径或相对工作区路径，含 `notes.md:12` 这种纯文件名
    }
}

/** 拆出可选的 `:行号` 后缀；无则行号为 0。 */
internal fun splitPathAndLine(path: String): Pair<String, Int> {
    val cleaned = path.substringBefore('#').trim()
    val m = TRAILING_LINE.find(cleaned) ?: return cleaned to 0
    return m.groupValues[1] to (m.groupValues[2].toIntOrNull() ?: 0)
}

/**
 * 签名校验失败全屏页：霸屏覆盖整个 Activity，红色警告底色，居中展示标题/消息/仓库链接，
 * 下方「前往官网」按钮打开浏览器跳转仓库，「退出应用」按钮关闭进程。
 */
@Composable
private fun SignatureMismatchScreen(
    onOpenRepo: () -> Unit,
    onOpenGithub: () -> Unit,
    onExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                imageVector = FeatherIcons.AlertCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(96.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.sig_invalid_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.sig_invalid_message),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.sig_invalid_repo_url),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = onOpenRepo,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.sig_invalid_button))
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onOpenGithub,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.sig_invalid_github_button))
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onExit,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.sig_invalid_exit))
            }
        }
    }
}

/** GitHub 仓库地址：启动 Star 弹窗跳转用。 */
private const val GITHUB_REPO_URL = "https://github.com/yhdmgf/AiVerse"
