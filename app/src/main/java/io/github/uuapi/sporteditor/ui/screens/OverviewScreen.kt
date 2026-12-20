package io.github.uuapi.sporteditor.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import com.uuapi.apkuikit.ActionBottomSheet
import com.uuapi.apkuikit.ApkUiAvatar
import com.uuapi.apkuikit.ApkUiNotice
import com.uuapi.apkuikit.ApkUiPullRefresh
import com.uuapi.apkuikit.ApkUiState
import com.uuapi.apkuikit.AsyncContent
import com.uuapi.apkuikit.ConfirmDialog
import com.uuapi.apkuikit.FolkDropdownRow
import com.uuapi.apkuikit.GroupCard
import com.uuapi.apkuikit.NoteText
import com.uuapi.apkuikit.NoticeTone
import com.uuapi.apkuikit.PageColumn
import com.uuapi.apkuikit.Pill
import com.uuapi.apkuikit.RowDivider
import com.uuapi.apkuikit.SectionHeader
import com.uuapi.apkuikit.SegmentedTabs
import com.uuapi.apkuikit.SettingsActionRow
import com.uuapi.apkuikit.SettingsCategoryEntry
import com.uuapi.apkuikit.SettingsCategoryGrid
import com.uuapi.apkuikit.SettingsSwitchRow
import com.uuapi.apkuikit.SheetAction
import com.uuapi.apkuikit.SkeletonList
import com.uuapi.apkuikit.StatusTag
import com.uuapi.apkuikit.WaveChart
import com.uuapi.apkuikit.WindowWidthClass
import com.uuapi.apkuikit.motion.AuroraBackground
import com.uuapi.apkuikit.motion.ClickSparkBox
import com.uuapi.apkuikit.motion.DotGridBackground
import com.uuapi.apkuikit.motion.GradientText
import com.uuapi.apkuikit.motion.ShimmerText
import com.uuapi.apkuikit.motion.SpotlightCard
import com.uuapi.apkuikit.rememberWindowWidthClass
import com.uuapi.apkuikit.theme.ApkUiStyle
import com.uuapi.apkuikit.theme.LocalApkUiStyle
import com.uuapi.apkuikit.theme.StatusLevel
import com.uuapi.apkuikit.theme.styleShapeLg
import com.uuapi.apkuikit.theme.styleShapeTile
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.core.ConfigKeys
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepMode
import io.github.uuapi.sporteditor.health.HealthConnectWriter
import io.github.uuapi.sporteditor.module.Diagnostics
import io.github.uuapi.sporteditor.module.SecureConfigPublisher
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.LocalToastHost
import io.github.uuapi.sporteditor.ui.SettingsRepository
import io.github.uuapi.sporteditor.ui.components.SliderRow
import io.github.uuapi.sporteditor.ui.components.StatTile
import io.github.uuapi.sporteditor.ui.components.StepperRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val STEP_M = 10
private const val STEP_DAILY = 5_000
private const val STEP_JITTER = 10
private const val JITTER_STEPS = StepConfig.MAX_JITTER / STEP_JITTER - 1
private const val END_HOUR_STEPS = 23

private data class StatSpec(val label: String, val value: Float, val detail: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
    repo: SettingsRepository,
    revision: Int,
    onRevision: () -> Unit,
    onOpenTab: (Int) -> Unit,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val toast = LocalToastHost.current
    val config = remember(revision) { repo.defaultConfig() }
    val active = remember(revision) { repo.activeCount() }
    val overrides = remember(revision) { repo.overrideCount() }
    val bound = repo.serviceBound
    val total = TargetCatalog.all.size
    val grouped = remember { TargetCatalog.grouped() }
    val distribution = remember { grouped.values.map { it.size.toFloat() } }
    val wide = rememberWindowWidthClass().isAtLeast(WindowWidthClass.EXPANDED)
    val style = LocalApkUiStyle.current

    var showTools by rememberSaveable { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var diagState by remember { mutableStateOf<ApkUiState<String>?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var chartMode by rememberSaveable { mutableIntStateOf(0) }

    // Slider drafts commit on release so a drag does not write preferences on every tick.
    var jitterDraft by remember(config.jitter) { mutableFloatStateOf(config.jitter.toFloat()) }
    var endHourDraft by remember(config.endHour) { mutableFloatStateOf(config.endHour.toFloat()) }

    // ---------- Health Connect ----------
    val writePermission = remember { HealthPermission.getWritePermission(StepsRecord::class) }
    val doHealthWrite: () -> Unit = {
        scope.launch {
            val steps = HealthConnectWriter.targetSteps(repo.defaultConfig())
            val outcome = HealthConnectWriter.instance.applySteps(appContext, steps)
            if (outcome.ok) {
                toast.success(
                    "已写入 Health Connect：${outcome.written} 步（${outcome.sessions} 段" +
                        (outcome.readBack?.let { "，回读 $it 步" } ?: "") + "）",
                )
            } else {
                toast.error("写入失败，请检查 Health Connect 状态")
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (granted.contains(writePermission)) doHealthWrite() else toast.warning("未授予 Health Connect 写入权限")
    }
    val launchHealth: () -> Unit = {
        scope.launch {
            if (HealthConnectWriter.instance.clientOrNull(appContext) == null) {
                toast.warning("设备未安装或未启用 Health Connect")
            } else if (HealthConnectWriter.instance.hasWritePermission(appContext)) {
                doHealthWrite()
            } else {
                permissionLauncher.launch(setOf(writePermission))
            }
        }
    }

    // ---------- Diagnostics ----------
    val loadDiagnostics: () -> Unit = {
        diagState = ApkUiState.Loading
        scope.launch {
            val packages = TargetCatalog.all
                .filter { repo.configFor(it.packageName).enabled }
                .map { it.packageName }
            val result = withContext(Dispatchers.IO) {
                if (packages.isEmpty()) {
                    "没有已启用的目标应用（默认开关与单应用开关均为关闭）"
                } else {
                    val states = Diagnostics.readTargetStates(packages)
                    if (states.isEmpty()) {
                        "未读取到状态文件（目标应用可能尚未启动、未触发计步事件，或未授予 root 权限）"
                    } else {
                        states.take(8).joinToString("\n") { st ->
                            val values = st.lastReported.entries.joinToString(", ") { (type, v) ->
                                val tag = when (type) {
                                    -2 -> "统一"
                                    -1 -> "合成"
                                    else -> type.toString()
                                }
                                "$tag=" + "%.1f".format(v)
                            }.ifEmpty { "暂无上报值" }
                            "${st.packageName}: $values"
                        } + if (states.size > 8) "\n… 共 ${states.size} 个目标有状态文件" else ""
                    }
                }
            }
            diagState = ApkUiState.Content(result)
        }
    }

    // ---------- Pull to refresh: re-push local config to remote preferences ----------
    val refresh: () -> Unit = {
        if (!refreshing) {
            refreshing = true
            scope.launch {
                withContext(Dispatchers.IO) { repo.pushAll() }
                delay(350)
                refreshing = false
                onRevision()
                if (repo.serviceBound) {
                    toast.success("已重新推送配置到远程偏好")
                } else {
                    toast.info("已刷新本地配置（未连接 LSPosed）")
                }
            }
        }
    }

    // ---------- Tools sheet ----------
    val tools = listOf(
        SheetAction(
            icon = R.drawable.ic_code,
            label = "发布到 Settings.Secure",
            description = "需 root；重启后远程偏好未连接时兜底",
            primary = true,
            onClick = {
                showTools = false
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        val json = repo.configJson()
                        val published = SecureConfigPublisher.publish(json)
                        if (!published.ok) {
                            published
                        } else {
                            val stored = runCatching {
                                Settings.Secure.getString(appContext.contentResolver, ConfigKeys.SECURE_CONFIG_KEY)
                            }.getOrNull()
                            SecureConfigPublisher.Result(stored == json, published.output)
                        }
                    }
                    if (result.ok) {
                        toast.success("已发布到 Settings.Secure（${ConfigKeys.SECURE_CONFIG_KEY}）")
                    } else {
                        toast.error("发布失败：${result.output.ifBlank { "请检查 root 授权" }}")
                    }
                }
            },
        ),
        SheetAction(
            icon = R.drawable.ic_nav_apps,
            label = "复制配置 JSON",
            description = "导出默认值与全部单应用覆盖",
            onClick = {
                showTools = false
                copyToClipboard(context, "sporteditor-config", repo.configJson())
                toast.success("配置 JSON 已复制到剪贴板")
            },
        ),
        SheetAction(
            icon = R.drawable.ic_refresh,
            label = "导入配置 JSON",
            description = "读取剪贴板并整体覆盖",
            onClick = {
                showTools = false
                val text = readClipboard(context)
                if (text.isNullOrBlank()) toast.warning("剪贴板为空") else pendingImport = text
            },
        ),
        SheetAction(
            icon = R.drawable.ic_qs_tile,
            label = "同步到 Health Connect",
            description = "按活动时段分片写入今日步数",
            onClick = {
                showTools = false
                launchHealth()
            },
        ),
        SheetAction(
            icon = R.drawable.ic_dashboard,
            label = "读取目标状态",
            description = "root 查看各目标最近上报值",
            onClick = {
                showTools = false
                loadDiagnostics()
            },
        ),
        SheetAction(
            icon = R.drawable.ic_notifications,
            label = "复制模块日志",
            description = "root 抓取 logcat -s SportEditor",
            onClick = {
                showTools = false
                scope.launch {
                    val logs = withContext(Dispatchers.IO) { Diagnostics.readLogs() }
                    if (logs.isBlank()) {
                        toast.warning("未读取到日志（需要 root 或最近没有模块日志）")
                    } else {
                        copyToClipboard(context, "sporteditor-log", logs)
                        toast.success("已复制 ${logs.lines().size} 行模块日志")
                    }
                }
            },
        ),
    )

    val quickEntries = remember {
        listOf(
            SettingsCategoryEntry("apps", "目标应用", R.drawable.ic_nav_apps),
            SettingsCategoryEntry("appearance", "外观皮肤", R.drawable.ic_palette),
            SettingsCategoryEntry("tools", "配置工具", R.drawable.ic_code),
            SettingsCategoryEntry("health", "健康同步", R.drawable.ic_qs_tile),
        )
    }

    val stats = listOf(
        StatSpec("支持应用", total.toFloat(), "作用域内目标包"),
        StatSpec("生效中", active.toFloat(), if (overrides > 0) "$overrides 个已自定义" else "全部跟随默认"),
        StatSpec("默认基数 m", config.m.toFloat(), config.mode.label),
        StatSpec("每日预算", config.dailyLimit.toFloat(), "抖动 +${config.jitter} · 截止 ${config.endHour}:00"),
    )

    ApkUiPullRefresh(
        isRefreshing = refreshing,
        onRefresh = refresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        PageColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            item { HeroCard(bound = bound, style = style) }

            item { SectionHeader("快捷入口") }
            item {
                SettingsCategoryGrid(
                    entries = quickEntries,
                    onOpen = { entry ->
                        when (entry.key) {
                            "apps" -> onOpenTab(1)
                            "appearance" -> onOpenTab(2)
                            "tools" -> showTools = true
                            "health" -> launchHealth()
                        }
                    },
                )
            }

            if (wide) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        stats.forEach { spec ->
                            StatTile(
                                label = spec.label,
                                value = spec.value,
                                detail = spec.detail,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            } else {
                stats.chunked(2).forEach { rowSpecs ->
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowSpecs.forEach { spec ->
                                StatTile(
                                    label = spec.label,
                                    value = spec.value,
                                    detail = spec.detail,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            item { SectionHeader("默认策略") }
            item {
                GroupCard {
                    SettingsSwitchRow(
                        icon = R.drawable.ic_nav_status,
                        title = "默认启用",
                        summary = "默认关闭；开启后，未单独配置的目标应用才会跟随下面这组默认参数",
                        checked = config.enabled,
                        onChange = {
                            repo.saveDefault(config.copy(enabled = it))
                            onRevision()
                        },
                    )
                    RowDivider()
                    FolkDropdownRow(
                        title = "步数模式",
                        value = config.mode.label,
                        summary = config.mode.description,
                        icon = R.drawable.ic_refresh,
                        options = StepMode.entries.map { it.label },
                        selectedIndex = config.mode.ordinal,
                        onSelect = {
                            repo.saveDefault(config.withMode(StepMode.entries[it]))
                            onRevision()
                        },
                    )
                }
            }

            item { SectionHeader("默认数值") }
            item {
                GroupCard {
                    StepperRow(
                        title = "步数基数 m",
                        summary = when (config.mode) {
                            StepMode.MULTIPLY -> "放大步数增量的倍数"
                            StepMode.ADD -> "在原始步数增量上额外增加"
                            StepMode.AUTO -> "每个计步事件增加的步数"
                            StepMode.REPLACE -> "固定上报的目标步数"
                        },
                        value = config.m,
                        min = StepConfig.MIN_M,
                        max = StepConfig.MAX_M,
                        step = STEP_M,
                        onValueChange = {
                            repo.saveDefault(config.copy(m = it))
                            onRevision()
                        },
                    )
                    RowDivider()
                    StepperRow(
                        title = "每日预算",
                        summary = "当天对外上报的最大增量，跨天重新计算且不回跳",
                        value = config.dailyLimit,
                        min = StepConfig.MIN_DAILY_LIMIT,
                        max = StepConfig.MAX_MAX,
                        step = STEP_DAILY,
                        onValueChange = {
                            repo.saveDefault(config.copy(dailyLimit = it))
                            onRevision()
                        },
                    )
                    RowDivider()
                    SliderRow(
                        title = "每日抖动",
                        summary = "每天在预算上叠加 0..该值 的随机额度（0 关闭）",
                        valueText = "${jitterDraft.roundToInt()}",
                        value = jitterDraft,
                        valueRange = 0f..StepConfig.MAX_JITTER.toFloat(),
                        steps = JITTER_STEPS,
                        onValueChange = { jitterDraft = it },
                        onValueChangeFinished = {
                            repo.saveDefault(config.copy(jitter = jitterDraft.roundToInt()))
                            onRevision()
                        },
                    )
                    RowDivider()
                    SettingsSwitchRow(
                        icon = R.drawable.ic_refresh,
                        title = "跨天归零",
                        summary = "默认关闭：新的一天延续昨日上报值不回跳；开启后每天从 0 重新累计",
                        checked = config.dailyReset,
                        onChange = {
                            repo.saveDefault(config.copy(dailyReset = it))
                            onRevision()
                        },
                    )
                    RowDivider()
                    SliderRow(
                        title = "截止时间",
                        summary = "当天该小时之后停止改写（24 表示全天）",
                        valueText = "${endHourDraft.roundToInt()}:00",
                        value = endHourDraft,
                        valueRange = 0f..24f,
                        steps = END_HOUR_STEPS,
                        onValueChange = { endHourDraft = it },
                        onValueChangeFinished = {
                            repo.saveDefault(config.copy(endHour = endHourDraft.roundToInt()))
                            onRevision()
                        },
                    )
                }
            }

            item { SectionHeader("工具") }
            item {
                GroupCard {
                    SettingsActionRow(
                        icon = R.drawable.ic_code,
                        title = "配置、健康与诊断",
                        summary = "发布 / 导入导出配置 · Health Connect · 诊断与日志",
                        trailingIcon = R.drawable.ic_chevron_right,
                        onClick = { showTools = true },
                    )
                }
            }
            diagState?.let { state ->
                item {
                    AsyncContent(
                        state = state,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        onRetry = loadDiagnostics,
                        loading = {
                            SkeletonList(rows = 2, modifier = Modifier.padding(vertical = 4.dp))
                        },
                    ) { text ->
                        ApkUiNotice(
                            message = text,
                            title = "目标进程状态",
                            tone = NoticeTone.INFO,
                            onDismiss = { diagState = null },
                            dismissLabel = "关闭",
                        )
                    }
                }
            }
            item {
                NoteText("配置读取顺序：libxposed 远程偏好 → Settings.Secure（sporteditor_config，1 秒缓存）→ 内置默认值。下拉可重新推送配置。")
            }

            item { SectionHeader("分布统计") }
            item {
                GroupCard {
                    GroupBlockColumn(Modifier.padding(18.dp)) {
                            SegmentedTabs(
                                options = listOf("按 Hook 策略", "按启用状态"),
                                selectedIndex = chartMode,
                                onSelect = { chartMode = it },
                            )
                            Spacer(Modifier.height(12.dp))
                            DotGridBackground(
                                modifier = Modifier.fillMaxWidth().clip(styleShapeTile(style)),
                            ) {
                                // Keep the chart labels on a clean skin panel; the animated dot grid frames it.
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                        .clip(styleShapeTile(style))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    WaveChart(
                                        label = if (chartMode == 0) {
                                            "按 Hook 策略统计 · $total 个目标"
                                        } else {
                                            "按启用状态统计 · $total 个目标"
                                        },
                                        value = if (chartMode == 0) {
                                            "${grouped.size} 类策略"
                                        } else {
                                            "$active 启用 · ${total - active} 停用"
                                        },
                                        samples = if (chartMode == 0) {
                                            distribution
                                        } else {
                                            listOf(active.toFloat(), (total - active).toFloat())
                                        },
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (chartMode == 0) {
                                    grouped.forEach { (strategy, apps) ->
                                        Pill(
                                            text = "${strategy.label} · ${apps.size}",
                                            container = MaterialTheme.colorScheme.secondaryContainer,
                                            content = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                } else {
                                    Pill(
                                        text = "启用 · $active",
                                        container = MaterialTheme.colorScheme.secondaryContainer,
                                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    Pill(
                                        text = "停用 · ${total - active}",
                                        container = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                    }
                }
            }

            item {
                if (bound) {
                    NoteText("已连接 LSPosed 服务：每次修改都会同步到远程偏好，目标应用进程内立即生效。")
                } else {
                    ApkUiNotice(
                        message = "当前只修改本地配置；在 LSPosed 管理器中启用模块并勾选作用域后会自动同步。",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        title = "尚未连接 LSPosed 服务",
                        tone = NoticeTone.WARNING,
                    )
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showTools) {
        ActionBottomSheet(
            title = "配置、健康与诊断",
            actions = tools,
            onDismiss = { showTools = false },
        )
    }

    val importCandidate = pendingImport
    if (importCandidate != null) {
        ConfirmDialog(
            visible = true,
            title = "导入配置 JSON？",
            message = "将用剪贴板中的配置整体替换默认值与全部单应用覆盖，并立即同步到远程偏好。",
            confirmLabel = "导入并覆盖",
            destructive = true,
            onConfirm = {
                pendingImport = null
                if (repo.importConfigJson(importCandidate)) {
                    onRevision()
                    toast.success("配置已导入并同步")
                } else {
                    toast.error("导入失败：JSON 无效或缺少 default")
                }
            },
            onDismiss = { pendingImport = null },
        )
    }
}

@Composable
private fun HeroCard(bound: Boolean, style: ApkUiStyle) {
    // apkuikit motion stack: click sparks + pointer spotlight + animated aurora backdrop,
    // with a gradient headline, shimmer subtitle and status/skin tags.
    ClickSparkBox(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        SpotlightCard(
            modifier = Modifier.fillMaxWidth(),
            shape = styleShapeLg(style),
            containerColor = MaterialTheme.colorScheme.surfaceBright,
            spotlightColor = MaterialTheme.colorScheme.primary,
        ) {
            AuroraBackground(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ApkUiAvatar(
                        name = "SportEditor",
                        size = 56.dp,
                        image = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_nav_status_filled),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        },
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        GradientText(
                            text = if (bound) "模块已连接 LSPosed" else "等待 LSPosed 连接",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Spacer(Modifier.height(4.dp))
                        ShimmerText(
                            text = if (bound) {
                                "步骤配置已同步到远程偏好，目标应用内立即生效。"
                            } else {
                                "先在 LSPosed 中启用本模块并勾选作用域；连接成功后配置会自动推送。"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            baseColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusTag(
                                text = if (bound) "已连接" else "未连接",
                                level = if (bound) StatusLevel.OK else StatusLevel.WARN,
                            )
                            Pill(
                                text = style.label,
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                content = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun readClipboard(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}
