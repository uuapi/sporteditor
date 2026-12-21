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
import androidx.compose.ui.res.stringResource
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

    val guideSteps = listOf(
        GuideStep(
            icon = R.drawable.ic_nav_status,
            title = stringResource(R.string.guide_welcome_title),
            lines = listOf(
                stringResource(R.string.guide_welcome_line1),
                stringResource(R.string.guide_welcome_line2),
            ),
        ),
        GuideStep(
            icon = R.drawable.ic_nav_apps,
            title = stringResource(R.string.guide_config_title),
            lines = listOf(
                stringResource(R.string.guide_config_line1),
                stringResource(R.string.guide_config_line2),
            ),
        ),
    )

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
                title = stringResource(R.string.title_overview)
                subtitle = stringResource(R.string.subtitle_overview)
                onBack = null
            }
            tab == 1 -> {
                val app = selectedApp
                if (app != null) {
                    title = app.label
                    subtitle = app.packageName
                    onBack = { selectedPackage = null }
                } else {
                    title = stringResource(R.string.title_apps)
                    subtitle = stringResource(R.string.subtitle_apps, TargetCatalog.all.size)
                    onBack = null
                }
            }
            showAbout -> {
                title = stringResource(R.string.title_about)
                subtitle = stringResource(R.string.subtitle_about)
                onBack = { showAbout = false }
            }
            else -> {
                title = stringResource(R.string.title_appearance)
                subtitle = stringResource(R.string.subtitle_appearance)
                onBack = null
            }
        }

        val items = listOf(
            FloatingNavItem(R.drawable.ic_nav_status, stringResource(R.string.nav_overview), R.drawable.ic_nav_status_filled),
            FloatingNavItem(R.drawable.ic_nav_apps, stringResource(R.string.nav_apps), badge = activeCount),
            FloatingNavItem(R.drawable.ic_palette, stringResource(R.string.nav_appearance)),
        )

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
                                StyleIcon(R.drawable.ic_arrow_back, stringResource(R.string.content_desc_back))
                            }
                        }
                    } else {
                        null
                    },
                    actions = {
                        if (tab == 0) {
                            val enableDesc = stringResource(
                                if (defaultConfig.enabled) R.string.content_desc_disable_default
                                else R.string.content_desc_enable_default,
                            )
                            IconButton(
                                onClick = {
                                    val next = !defaultConfig.enabled
                                    repo.saveDefault(defaultConfig.copy(enabled = next))
                                    revision++
                                    if (next) {
                                        toast.success(context.getString(R.string.toast_default_enabled_on))
                                    } else {
                                        toast.info(context.getString(R.string.toast_default_enabled_off))
                                    }
                                },
                            ) {
                                StyleIcon(
                                    icon = if (defaultConfig.enabled) R.drawable.ic_nav_status_filled else R.drawable.ic_nav_status,
                                    contentDescription = enableDesc,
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
