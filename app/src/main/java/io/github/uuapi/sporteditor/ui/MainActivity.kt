package io.github.uuapi.sporteditor.ui

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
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
import com.uuapi.uikit.FirstRunGuide
import com.uuapi.uikit.FloatingCapsuleBar
import com.uuapi.uikit.FloatingNavItem
import com.uuapi.uikit.GuideStep
import com.uuapi.uikit.LocalBottomContentInset
import com.uuapi.uikit.isRealTimeBlurAvailable
import com.uuapi.uikit.liquefiableBackdrop
import com.uuapi.uikit.rememberBottomBarVisibility
import com.uuapi.uikit.rememberGlassLiquidState
import com.uuapi.uikit.theme.AppearanceSettings
import com.uuapi.uikit.theme.ColorMode
import com.uuapi.uikit.theme.ColorSpecOption
import com.uuapi.uikit.theme.ContrastOption
import com.uuapi.uikit.theme.KeyColors
import com.uuapi.uikit.theme.LocalAppDark
import com.uuapi.uikit.theme.PaletteStyleOption
import com.uuapi.uikit.theme.UiKitTheme
import com.uuapi.uikit.theme.UiStyle
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.ui.screens.AppearanceScreen
import io.github.uuapi.sporteditor.ui.screens.AppsScreen
import io.github.uuapi.sporteditor.ui.screens.OverviewScreen

private val AppearanceSaver = listSaver<AppearanceSettings, Any>(
    save = {
        listOf(
            it.uiStyle.key,
            it.colorMode.key,
            it.keyColor,
            it.paletteStyle.key,
            it.colorSpec.key,
            it.contrast.key,
        )
    },
    restore = {
        AppearanceSettings(
            uiStyle = UiStyle.from(it[0] as String),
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
            "基于 LSPosed libxposed API 102 的计步改装模块，支持 29 个目标应用。",
            "在 LSPosed 管理器中启用模块并勾选作用域，打开本页即可自动推送配置。",
        ),
    ),
    GuideStep(
        icon = R.drawable.ic_nav_apps,
        title = "三套 Hook 策略",
        lines = listOf(
            "传感器 Hook：改写 dispatchSensorEvent 的加速度计 / 计步器事件。",
            "微信改写 MicroMsg 下的 stepcounter 文件；支付宝直接 Hook 计步 SDK。",
        ),
    ),
    GuideStep(
        icon = R.drawable.ic_palette,
        title = "COUI / Miuix 双皮肤",
        lines = listOf(
            "设置页可在外观页签切换 ColorOS 风格 COUI 与 HyperOS 风格 Miuix。",
            "两种皮肤都接入真实原生组件库，配色由 MaterialKolor 统一生成。",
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

    UiKitTheme(appearance = appearance) {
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
        var showGuide by rememberSaveable { mutableStateOf(!AppearancePrefs.loadGuideSeen(context)) }
        val barVisibility = rememberBottomBarVisibility()
        val liquidState = rememberGlassLiquidState()
        val liquidAvailable = isRealTimeBlurAvailable()
        LaunchedEffect(tab) { barVisibility.reset() }

        val items = remember {
            listOf(
                FloatingNavItem(R.drawable.ic_nav_status, "概览", R.drawable.ic_nav_status_filled),
                FloatingNavItem(R.drawable.ic_nav_apps, "应用"),
                FloatingNavItem(R.drawable.ic_palette, "外观"),
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                )
                .nestedScroll(barVisibility.connection),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .liquefiableBackdrop(if (frosted && liquidAvailable) liquidState else null),
            ) {
                CompositionLocalProvider(LocalBottomContentInset provides 92.dp) {
                    AnimatedContent(
                        targetState = tab,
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
                            )
                            1 -> AppsScreen(
                                repo = repo,
                                revision = revision,
                                onRevision = { revision++ },
                            )
                            else -> AppearanceScreen(
                                appearance = appearance,
                                onAppearanceChange = { appearance = it },
                                frosted = frosted,
                                onFrostedChange = { frosted = it },
                            )
                        }
                    }
                }
            }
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
