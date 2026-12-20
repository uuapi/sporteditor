package io.github.uuapi.sporteditor.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uuapi.apkuikit.ConfirmDialog
import com.uuapi.apkuikit.FolkDropdownRow
import com.uuapi.apkuikit.GroupCard
import com.uuapi.apkuikit.NoteText
import com.uuapi.apkuikit.PageColumn
import com.uuapi.apkuikit.Pill
import com.uuapi.apkuikit.RowDivider
import com.uuapi.apkuikit.SectionHeader
import com.uuapi.apkuikit.SettingsSwitchRow
import com.uuapi.apkuikit.StatusTag
import com.uuapi.apkuikit.StyleButton
import com.uuapi.apkuikit.StyleFilterChipRow
import com.uuapi.apkuikit.StyleIcon
import com.uuapi.apkuikit.StyleSearchField
import com.uuapi.apkuikit.WindowWidthClass
import com.uuapi.apkuikit.motion.ClickSparkBox
import com.uuapi.apkuikit.rememberWindowWidthClass
import com.uuapi.apkuikit.templates.ListDetailEntry
import com.uuapi.apkuikit.templates.ListDetailTemplate
import com.uuapi.apkuikit.theme.StatusLevel
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.SimulateMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepMode
import io.github.uuapi.sporteditor.target.HookStrategy
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.LocalToastHost
import io.github.uuapi.sporteditor.ui.SettingsRepository
import io.github.uuapi.sporteditor.ui.components.SliderRow
import io.github.uuapi.sporteditor.ui.components.StepperRow
import kotlin.math.roundToInt

private const val STEP_M = 10
private const val STEP_MAX = 5_000
private const val STEP_DAILY = 5_000
private const val STEP_JITTER = 10
private const val STEP_CADENCE = 10
private const val JITTER_STEPS = StepConfig.MAX_JITTER / STEP_JITTER - 1
private const val CADENCE_STEPS = StepConfig.MAX_CADENCE / STEP_CADENCE - 1
private const val END_HOUR_STEPS = 23

/**
 * Adaptive master-detail app list. Expanded windows show the list and the selected app's
 * settings side by side (apkuikit [ListDetailTemplate]); compact windows navigate between the
 * two. Search, strategy filter chips and the selection itself are hoisted to the root so the
 * scaffold title and navigation icon follow the selected app.
 */
@Composable
fun AppsScreen(
    repo: SettingsRepository,
    revision: Int,
    onRevision: () -> Unit,
    selectedPackage: String?,
    onSelectPackage: (String?) -> Unit,
    contentPadding: PaddingValues,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filterLabel by rememberSaveable { mutableStateOf("全部") }
    val keyword = query.trim()
    val window = rememberWindowWidthClass()
    val compactDetail = selectedPackage != null && !window.isAtLeast(WindowWidthClass.EXPANDED)

    val filterOptions = remember { listOf("全部") + HookStrategy.entries.map { it.label } }
    val strategyByPackage = remember { TargetCatalog.all.associate { it.packageName to it.strategy.label } }

    val allEntries = remember(revision, repo.serviceBound) {
        TargetCatalog.all.map { app ->
            val config = repo.configFor(app.packageName)
            val custom = repo.hasOverride(app.packageName)
            ListDetailEntry(
                id = app.packageName,
                title = app.label,
                subtitle = buildString {
                    append(app.packageName)
                    if (custom) append(" · 已自定义")
                    append(" · ")
                    append(config.summary())
                },
                badge = app.strategy.label,
            )
        }
    }
    val entries = remember(allEntries, keyword, filterLabel) {
        allEntries.filter { entry ->
            val matchesKeyword = keyword.isEmpty() ||
                entry.title.contains(keyword, ignoreCase = true) ||
                entry.id.contains(keyword, ignoreCase = true)
            val matchesFilter = filterLabel == "全部" || strategyByPackage[entry.id] == filterLabel
            matchesKeyword && matchesFilter
        }
    }

    // Keep the two-pane selection consistent with the current search / filter.
    LaunchedEffect(keyword, filterLabel) {
        if (selectedPackage != null && entries.none { it.id == selectedPackage }) onSelectPackage(null)
    }

    Column(Modifier.fillMaxSize()) {
        if (!compactDetail) {
            StyleSearchField(
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = "搜索应用名或包名",
                leadingIcon = { StyleIcon(R.drawable.ic_search, null) },
            )
            StyleFilterChipRow(
                options = filterOptions,
                selected = setOf(filterLabel),
                onSelectionChange = { selection -> filterLabel = selection.firstOrNull() ?: "全部" },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                multiSelect = false,
            )
            Spacer(Modifier.height(6.dp))
        }
        ListDetailTemplate(
            entries = entries,
            selectedId = selectedPackage,
            onSelect = onSelectPackage,
            detail = { entry ->
                if (entry != null) {
                    AppDetail(
                        repo = repo,
                        revision = revision,
                        packageName = entry.id,
                        onRevision = onRevision,
                        contentPadding = contentPadding,
                    )
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            title = "目标应用 · ${entries.size}",
            backLabel = "返回列表",
            emptyTitle = "没有匹配的应用",
            emptyDescription = "试试更短的关键词，或切换策略筛选查看全部 ${TargetCatalog.all.size} 个目标。",
            contentPadding = PaddingValues(bottom = 16.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppDetail(
    repo: SettingsRepository,
    revision: Int,
    packageName: String,
    onRevision: () -> Unit,
    contentPadding: PaddingValues,
) {
    val app = TargetCatalog.find(packageName) ?: return
    val toast = LocalToastHost.current
    val custom = remember(packageName, revision) { repo.hasOverride(packageName) }
    var draft by remember(packageName, revision) { mutableStateOf(repo.configFor(packageName)) }
    var showRestoreConfirm by remember(packageName) { mutableStateOf(false) }

    PageColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            FlowRow(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Pill(
                    text = app.strategy.label,
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                StatusTag(
                    text = if (custom) "已自定义" else "跟随默认",
                    level = if (custom) StatusLevel.INFO else StatusLevel.UNKNOWN,
                )
                StatusTag(
                    text = if (draft.enabled) "启用" else "停用",
                    level = if (draft.enabled) StatusLevel.OK else StatusLevel.WARN,
                )
            }
        }

        item { SectionHeader("编辑参数") }
        item {
            GroupCard {
                SettingsSwitchRow(
                    icon = R.drawable.ic_nav_status,
                    title = "启用此应用",
                    summary = "关闭后即使命中作用域也不改写步数",
                    checked = draft.enabled,
                    onChange = { draft = draft.copy(enabled = it) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "步数模式",
                    value = draft.mode.label,
                    summary = draft.mode.description,
                    icon = R.drawable.ic_refresh,
                    options = StepMode.entries.map { it.label },
                    selectedIndex = draft.mode.ordinal,
                    onSelect = { draft = draft.withMode(StepMode.entries[it]) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "接管方式",
                    value = draft.delivery.label,
                    summary = draft.delivery.description,
                    icon = R.drawable.ic_nav_status,
                    options = DeliveryMode.entries.map { it.label },
                    selectedIndex = draft.delivery.ordinal,
                    onSelect = { draft = draft.copy(delivery = DeliveryMode.entries[it]) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "传感器模拟",
                    value = draft.simulate.label,
                    summary = draft.simulate.description,
                    icon = R.drawable.ic_dashboard,
                    options = SimulateMode.entries.map { it.label },
                    selectedIndex = draft.simulate.ordinal,
                    onSelect = { draft = draft.copy(simulate = SimulateMode.entries[it]) },
                )
                RowDivider()
                StepperRow(
                    title = "步数基数 m",
                    summary = when (draft.mode) {
                        StepMode.MULTIPLY -> "放大步数增量的倍数"
                        StepMode.ADD -> "在原始步数增量上额外增加"
                        StepMode.AUTO -> "每个计步事件增加的步数"
                        StepMode.REPLACE -> "固定上报的目标步数"
                    },
                    value = draft.m,
                    min = StepConfig.MIN_M,
                    max = StepConfig.MAX_M,
                    step = STEP_M,
                    onValueChange = { draft = draft.copy(m = it) },
                )
                RowDivider()
                StepperRow(
                    title = "步数上限 max",
                    summary = "改写后的步数不会超过该值",
                    value = draft.max,
                    min = StepConfig.MIN_MAX,
                    max = StepConfig.MAX_MAX,
                    step = STEP_MAX,
                    onValueChange = { draft = draft.copy(max = it) },
                )
                RowDivider()
                StepperRow(
                    title = "每日预算",
                    summary = "当天对外上报的最大增量，跨天重新计算",
                    value = draft.dailyLimit,
                    min = StepConfig.MIN_DAILY_LIMIT,
                    max = StepConfig.MAX_MAX,
                    step = STEP_DAILY,
                    onValueChange = { draft = draft.copy(dailyLimit = it) },
                )
                RowDivider()
                SliderRow(
                    title = "每日抖动",
                    summary = "每天在预算上叠加 0..该值 的随机额度（0 关闭）",
                    valueText = "${draft.jitter}",
                    value = draft.jitter.toFloat(),
                    valueRange = 0f..StepConfig.MAX_JITTER.toFloat(),
                    steps = JITTER_STEPS,
                    onValueChange = { draft = draft.copy(jitter = it.roundToInt()) },
                )
                RowDivider()
                SliderRow(
                    title = "步频上限（接管模式）",
                    summary = "0 表示随活动节律在 46–104 步/分自动变化",
                    valueText = if (draft.cadence == 0) "自动" else "${draft.cadence} 步/分",
                    value = draft.cadence.toFloat(),
                    valueRange = 0f..StepConfig.MAX_CADENCE.toFloat(),
                    steps = CADENCE_STEPS,
                    onValueChange = { draft = draft.copy(cadence = it.roundToInt()) },
                )
                RowDivider()
                SettingsSwitchRow(
                    icon = R.drawable.ic_refresh,
                    title = "跨天归零",
                    summary = "开启后新的一天从 0 重新累计（默认关闭：延续昨日值不回跳）",
                    checked = draft.dailyReset,
                    onChange = { draft = draft.copy(dailyReset = it) },
                )
                RowDivider()
                SliderRow(
                    title = "截止时间",
                    summary = "当天该小时之后停止改写（24 表示全天）",
                    valueText = "${draft.endHour}:00",
                    value = draft.endHour.toFloat(),
                    valueRange = 0f..24f,
                    steps = END_HOUR_STEPS,
                    onValueChange = { draft = draft.copy(endHour = it.roundToInt()) },
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ClickSparkBox(modifier = Modifier.weight(1f)) {
                    StyleButton(
                        text = "保存并应用",
                        primary = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            repo.saveConfigFor(packageName, draft)
                            onRevision()
                            toast.success("已保存 ${app.label} 的配置")
                        },
                    )
                }
                StyleButton(
                    text = "恢复默认",
                    enabled = custom || draft != repo.defaultConfig(),
                    modifier = Modifier.weight(1f),
                    onClick = { showRestoreConfirm = true },
                )
            }
        }

        item { SectionHeader("Hook 策略") }
        item {
            GroupCard {
                GroupBlockColumn(Modifier.padding(16.dp)) {
                    Text(
                        text = app.strategy.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = app.strategy.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            NoteText(
                if (custom) {
                    "此应用使用独立配置；保存后会写入远程偏好并立即在目标进程生效。"
                } else {
                    "当前跟随默认参数；保存任意改动后会创建独立配置。"
                },
            )
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    ConfirmDialog(
        visible = showRestoreConfirm,
        title = "恢复默认配置？",
        message = "将移除 ${app.label}（${app.packageName}）的独立配置，改为跟随默认参数。",
        confirmLabel = "恢复默认",
        destructive = true,
        onConfirm = {
            showRestoreConfirm = false
            repo.clearOverride(packageName)
            onRevision()
            toast.info("${app.label} 已跟随默认")
        },
        onDismiss = { showRestoreConfirm = false },
    )
}

private fun StepConfig.summary(): String = when {
    !enabled -> "已停用"
    else -> buildString {
        append(mode.label)
        append(" · ")
        append(when (mode) {
            StepMode.MULTIPLY -> "×$m"
            StepMode.ADD -> "+$m"
            StepMode.AUTO -> "$m/事件"
            StepMode.REPLACE -> "$m"
        })
        append(" · 预算 $dailyLimit")
        append(" · ")
        append(delivery.label)
    }
}
