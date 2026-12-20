package io.github.uuapi.sporteditor.ui

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.uuapi.apkuikit.ApkUiScaffold
import com.uuapi.apkuikit.FirstRunGuide
import com.uuapi.apkuikit.FloatingCapsuleBar
import com.uuapi.apkuikit.FloatingNavItem
import com.uuapi.apkuikit.GuideStep
import com.uuapi.apkuikit.LocalBottomContentInset
import com.uuapi.apkuikit.StyleIcon
import com.uuapi.apkuikit.ToastHost
import com.uuapi.apkuikit.isRealTimeBlurAvailable
import com.uuapi.apkuikit.liquefiableBackdrop
import com.uuapi.apkuikit.rememberBottomBarVisibility
import com.uuapi.apkuikit.rememberGlassLiquidState
import com.uuapi.apkuikit.rememberToastHostState
import com.uuapi.apkuikit.theme.ApkUiKitTheme
import com.uuapi.apkuikit.theme.ApkUiStyle
import com.uuapi.apkuikit.theme.AppearanceSettings
import com.uuapi.apkuikit.theme.ColorMode
import com.uuapi.apkuikit.theme.ColorSpecOption
import com.uuapi.apkuikit.theme.ContrastOption
import com.uuapi.apkuikit.theme.KeyColors
import com.uuapi.apkuikit.theme.LocalAppDark
import com.uuapi.apkuikit.theme.PaletteStyleOption
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.screens.AboutScreen
import io.github.uuapi.sporteditor.ui.screens.AppearanceScreen
import io.github.uuapi.sporteditor.ui.screens.AppsScreen
import io.github.uuapi.sporteditor.ui.screens.OverviewScreen

private val AppearanceSaver = listSaver<AppearanceSettings, Any>(
    save = {
        listOf(
            it.apkUiStyle.key,
            it.colorMode.key,
            it.keyColor,
            it.paletteStyle.key,
            it.colorSpec.key,
            it.contrast.key,
        )
    },
    restore = {
        AppearanceSettings(
            apkUiStyle = ApkUiStyle.from(it[0] as String),
            colorMode = ColorMode.from(it[1] as String),
            keyColor = it[2] as Int,
            paletteStyle = PaletteStyleOption.from(it[3] as String),
            colorSpec = ColorSpecOption.from(it[4] as String),
            contrast = ContrastOption.from(it[5] as String),
        )
    },
)

private val guideSteps = listOf(
    GuideStep(
        icon = R.drawable.ic_nav_status,
        title = "欢迎使用运动修改器",
        lines = listOf(
            "基于 LSPosed libxposed API 102 的计步改装模块，支持 31 个目标应用。",
            "在 LSPosed 管理器中启用模块并勾选作用域；目标应用默认关闭，需在应用页或概览页开启。",
        ),
    ),
    GuideStep(
        icon = R.drawable.ic_nav_apps,
        title = "四类 Hook 策略",
        lines = listOf(
            "传感器改写 / 接管：按活动节律与每日预算改写或合成计步与 IMU 事件。",
            "微信计步文件、支付宝计步 SDK 及悦动圈 / 华为 / OPPO 专属 Hook。",
        ),
    ),
    GuideStep(
        icon = R.drawable.ic_palette,
        title = "四套组件皮肤 · apkuikit",
        lines = listOf(
            "COUI（ColorOS）、MIUIX（HyperOS）、Mochi（iOS 26 液态玻璃）与 Material 3 一键切换。",
            "应用页为自适应列表 / 详情双栏，概览页带聚光主卡、活动节律动效与工具面板。",
        ),
    ),
)

class MainActivity : ComponentActivity() {

    private val serviceState = mutableStateOf<XposedService?>(null)
    private lateinit var repo: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repo = SettingsRepository(applicationContext)
        bindXposedService()
        setContent {
            SportEditorRoot(repo = repo, serviceConnected = serviceState.value != null)
        }
    }

    private fun bindXposedService() {
        runCatching {
            XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(service: XposedService) {
                    repo.attachService(service)
                    runOnUiThread { serviceState.value = service }
                }

                override fun onServiceDied(service: XposedService) {
                    repo.attachService(null)
                    runOnUiThread { serviceState.value = null }
                }
            })
        }
    }
}

@Composable
private fun SportEditorRoot(repo: SettingsRepository, serviceConnected: Boolean) {
    val context = LocalContext.current.applicationContext
    var appearance by rememberSaveable(stateSaver = AppearanceSaver) {
        mutableStateOf(AppearancePrefs.load(context))
    }
    var frosted by rememberSaveable { mutableStateOf(AppearancePrefs.loadFrosted(context)) }
    var revision by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(serviceConnected) { revision++ }
    LaunchedEffect(appearance, frosted) {
        AppearancePrefs.save(context, appearance)
        AppearancePrefs.saveFrosted(context, frosted)
    }

    ApkUiKitTheme(appearance = appearance) {
        val dark = LocalAppDark.current
        val view = LocalView.current
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }

        var tab by rememberSaveable { mutableIntStateOf(0) }
        var selectedPackage by rememberSaveable { mutableStateOf<String?>(null) }
        var showAbout by rememberSaveable { mutableStateOf(false) }
        var showGuide by rememberSaveable { mutableStateOf(!AppearancePrefs.loadGuideSeen(context)) }
        val barVisibility = rememberBottomBarVisibility()
        val liquidState = rememberGlassLiquidState()
        val liquidAvailable = isRealTimeBlurAvailable()
        val toast = rememberToastHostState()

        LaunchedEffect(tab) {
            barVisibility.reset()
            if (tab != 2) showAbout = false
        }

        val defaultConfig = remember(revision, serviceConnected) { repo.defaultConfig() }
        val activeCount = remember(revision, serviceConnected) { repo.activeCount() }
        val selectedApp = selectedPackage?.let { TargetCatalog.find(it) }

        // System back: leave the About page, or deselect the app on wide two-pane layouts
        // (ListDetailTemplate registers its own handler for compact layouts).
        BackHandler(enabled = (tab == 2 && showAbout) || (tab == 1 && selectedPackage != null)) {
            when {
                tab == 2 && showAbout -> showAbout = false
                tab == 1 && selectedPackage != null -> selectedPackage = null
            }
        }

        val title: String
        val subtitle: String
        val onBack: (() -> Unit)?
        when {
            tab == 0 -> {
                title = "运动修改器"
                subtitle = "LSPosed 模块 · 四套组件皮肤"
                onBack = null
            }
            tab == 1 -> {
                val app = selectedApp
                if (app != null) {
                    title = app.label
                    subtitle = app.packageName
                    onBack = { selectedPackage = null }
                } else {
                    title = "目标应用"
                    subtitle = "支持 ${TargetCatalog.all.size} 个应用 · 点击配置单个应用"
                    onBack = null
                }
            }
            showAbout -> {
                title = "关于"
                subtitle = "源码来源、组件致谢与许可"
                onBack = { showAbout = false }
            }
            else -> {
                title = "外观"
                subtitle = "${AppearancePrefs.supportedSkins.size} 套组件皮肤 · apkuikit 配色管线"
                onBack = null
            }
        }

        val items = remember(activeCount) {
            listOf(
                FloatingNavItem(R.drawable.ic_nav_status, "概览", R.drawable.ic_nav_status_filled),
                FloatingNavItem(R.drawable.ic_nav_apps, "应用", badge = activeCount),
                FloatingNavItem(R.drawable.ic_palette, "外观"),
            )
        }

        CompositionLocalProvider(
            LocalToastHost provides toast,
            LocalBottomContentInset provides 92.dp,
        ) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                ApkUiScaffold(
                    title = title,
                    subtitle = subtitle,
                    navigationIcon = if (onBack != null) {
                        {
                            IconButton(onClick = onBack) {
                                StyleIcon(R.drawable.ic_arrow_back, "返回")
                            }
                        }
                    } else {
                        null
                    },
                    actions = {
                        if (tab == 0) {
                            // Quick toggle for the default enable switch (same as the overview row).
                            IconButton(
                                onClick = {
                                    val next = !defaultConfig.enabled
                                    repo.saveDefault(defaultConfig.copy(enabled = next))
                                    revision++
                                    if (next) toast.success("默认启用已开启") else toast.info("默认启用已关闭")
                                },
                            ) {
                                StyleIcon(
                                    icon = if (defaultConfig.enabled) R.drawable.ic_nav_status_filled else R.drawable.ic_nav_status,
                                    contentDescription = if (defaultConfig.enabled) "关闭默认启用" else "开启默认启用",
                                    tint = if (defaultConfig.enabled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    },
                    bottomBar = {
                        AnimatedVisibility(
                            visible = barVisibility.visible,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            enter = slideInVertically(tween(240)) { it } + fadeIn(tween(200)),
                            exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160)),
                        ) {
                            FloatingCapsuleBar(
                                items = items,
                                selectedIndex = tab,
                                onSelect = { tab = it },
                                frosted = frosted,
                                liquidState = if (liquidAvailable) liquidState else null,
                            )
                        }
                    },
                ) { padding ->
                    val pagePadding = PaddingValues(bottom = padding.calculateBottomPadding() + 116.dp)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .liquefiableBackdrop(if (frosted && liquidAvailable) liquidState else null)
                            .nestedScroll(barVisibility.connection),
                    ) {
                        AnimatedContent(
                            targetState = tab,
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = {
                                val forward = targetState >= initialState
                                (
                                    slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { full ->
                                        if (forward) full / 3 else -full / 3
                                    } + fadeIn(tween(220))
                                    ) togetherWith (
                                    slideOutHorizontally(tween(180)) { full ->
                                        if (forward) -full / 4 else full / 4
                                    } + fadeOut(tween(150))
                                    )
                            },
                            label = "sportEditorTab",
                        ) { current ->
                            when (current) {
                                0 -> OverviewScreen(
                                    repo = repo,
                                    revision = revision,
                                    onRevision = { revision++ },
                                    onOpenTab = { tab = it },
                                    contentPadding = pagePadding,
                                )
                                1 -> AppsScreen(
                                    repo = repo,
                                    revision = revision,
                                    onRevision = { revision++ },
                                    selectedPackage = selectedPackage,
                                    onSelectPackage = { selectedPackage = it },
                                    contentPadding = pagePadding,
                                )
                                else -> if (showAbout) {
                                    AboutScreen(contentPadding = pagePadding)
                                } else {
                                    AppearanceScreen(
                                        appearance = appearance,
                                        onAppearanceChange = { appearance = it },
                                        frosted = frosted,
                                        onFrostedChange = { frosted = it },
                                        onOpenAbout = { showAbout = true },
                                    )
                                }
                            }
                        }
                    }
                }

                // Skin-aware in-app toast above the floating tab bar and system navigation bar.
                ToastHost(
                    state = toast,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 900.dp)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                )
            }

            if (showGuide) {
                FirstRunGuide(
                    steps = guideSteps,
                    onDismiss = {
                        AppearancePrefs.markGuideSeen(context)
                        showGuide = false
                    },
                )
            }
        }
    }
}
