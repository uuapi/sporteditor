package io.github.uuapi.sporteditor.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uuapi.uikit.EmptyState
import com.uuapi.uikit.FolkDropdownRow
import com.uuapi.uikit.GroupCard
import com.uuapi.uikit.NoteText
import com.uuapi.uikit.PageColumn
import com.uuapi.uikit.Pill
import com.uuapi.uikit.RowDivider
import com.uuapi.uikit.SectionHeader
import com.uuapi.uikit.SettingsActionRow
import com.uuapi.uikit.SettingsSwitchRow
import com.uuapi.uikit.StatusTag
import com.uuapi.uikit.StyleButton
import com.uuapi.uikit.TopBarTitle
import com.uuapi.uikit.theme.StatusLevel
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.SimulateMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepMode
import io.github.uuapi.sporteditor.target.HookStrategy
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.SettingsRepository
import io.github.uuapi.sporteditor.ui.components.StepperRow

private const val STEP_M = 10
private const val STEP_MAX = 5_000
private const val STEP_DAILY = 5_000
private const val STEP_JITTER = 10
private const val STEP_CADENCE = 10

@Composable
fun AppsScreen(
    repo: SettingsRepository,
    revision: Int,
    onRevision: () -> Unit,
) {
    var selectedPackage by rememberSaveable { mutableStateOf<String?>(null) }
    val packageName = selectedPackage
    if (packageName == null) {
        AppList(repo = repo, revision = revision, onSelect = { selectedPackage = it })
    } else {
        AppDetail(
            repo = repo,
            revision = revision,
            packageName = packageName,
            onBack = { selectedPackage = null },
            onRevision = onRevision,
        )
    }
}

@Composable
private fun AppList(repo: SettingsRepository, revision: Int, onSelect: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val keyword = query.trim()
    val sections = remember(revision, keyword) {
        TargetCatalog.grouped()
            .mapValues { (_, apps) ->
                apps.filter {
                    keyword.isEmpty() ||
                        it.label.contains(keyword, ignoreCase = true) ||
                        it.packageName.contains(keyword, ignoreCase = true)
                }
            }
            .filterValues { it.isNotEmpty() }
    }

    PageColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp)) {
                TopBarTitle("目标应用", "支持 ${TargetCatalog.all.size} 个应用 · 点击配置单个应用")
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("搜索应用名或包名") },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_search), contentDescription = null)
                },
            )
        }
        if (sections.isEmpty()) {
            item {
                GroupCard {
                    EmptyState(
                        icon = R.drawable.ic_search,
                        title = "没有匹配的应用",
                        description = "试试更短的关键词，或清除搜索条件查看全部 ${TargetCatalog.all.size} 个目标。",
                        actionLabel = "清除搜索",
                        onAction = { query = "" },
                    )
                }
            }
        }
        sections.forEach { (strategy, apps) ->
            item { SectionHeader("${strategy.label} · ${apps.size}") }
            item {
                GroupCard {
                    apps.forEachIndexed { index, app ->
                        val config = repo.configFor(app.packageName)
                        val custom = repo.hasOverride(app.packageName)
                        SettingsActionRow(
                            icon = strategyIcon(strategy),
                            title = app.label,
                            summary = buildString {
                                append(app.packageName)
                                if (custom) append(" · 已自定义")
                                append(" · ")
                                append(config.summary())
                            },
                            trailingIcon = R.drawable.ic_chevron_right,
                            onClick = { onSelect(app.packageName) },
                        )
                        if (index != apps.lastIndex) RowDivider()
                    }
                }
            }
        }
        item {
            NoteText("策略说明：传感器 Hook 覆盖绝大多数目标；微信与支付宝使用各自专属链路。")
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun AppDetail(
    repo: SettingsRepository,
    revision: Int,
    packageName: String,
    onBack: () -> Unit,
    onRevision: () -> Unit,
) {
    val app = TargetCatalog.find(packageName)
    if (app == null) {
        onBack()
        return
    }
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val custom = remember(packageName, revision) { repo.hasOverride(packageName) }
    var draft by remember(packageName, revision) { mutableStateOf(repo.configFor(packageName)) }

    PageColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp)) {
                TopBarTitle(app.label, app.packageName)
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                StyleButton(
                    text = "返回列表",
                    onClick = onBack,
                    icon = R.drawable.ic_arrow_back,
                )
            }
        }
        item {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    value = "${draft.m}",
                    canDecrease = draft.m > StepConfig.MIN_M,
                    canIncrease = draft.m < StepConfig.MAX_M,
                    onDecrease = { draft = draft.copy(m = (draft.m - STEP_M).coerceAtLeast(StepConfig.MIN_M)) },
                    onIncrease = { draft = draft.copy(m = (draft.m + STEP_M).coerceAtMost(StepConfig.MAX_M)) },
                )
                RowDivider()
                StepperRow(
                    title = "步数上限 max",
                    summary = "改写后的步数不会超过该值",
                    value = "${draft.max}",
                    canDecrease = draft.max > StepConfig.MIN_MAX,
                    canIncrease = draft.max < StepConfig.MAX_MAX,
                    onDecrease = { draft = draft.copy(max = (draft.max - STEP_MAX).coerceAtLeast(StepConfig.MIN_MAX)) },
                    onIncrease = { draft = draft.copy(max = (draft.max + STEP_MAX).coerceAtMost(StepConfig.MAX_MAX)) },
                )
                RowDivider()
                StepperRow(
                    title = "每日预算",
                    summary = "当天对外上报的最大增量，跨天重新计算",
                    value = "${draft.dailyLimit}",
                    canDecrease = draft.dailyLimit > StepConfig.MIN_DAILY_LIMIT,
                    canIncrease = draft.dailyLimit < StepConfig.MAX_MAX,
                    onDecrease = { draft = draft.copy(dailyLimit = (draft.dailyLimit - STEP_DAILY).coerceAtLeast(StepConfig.MIN_DAILY_LIMIT)) },
                    onIncrease = { draft = draft.copy(dailyLimit = (draft.dailyLimit + STEP_DAILY).coerceAtMost(StepConfig.MAX_MAX)) },
                )
                RowDivider()
                StepperRow(
                    title = "每日抖动",
                    summary = "每天在预算上叠加 0..该值 的随机额度（0 关闭）",
                    value = "${draft.jitter}",
                    canDecrease = draft.jitter > 0,
                    canIncrease = draft.jitter < StepConfig.MAX_JITTER,
                    onDecrease = { draft = draft.copy(jitter = (draft.jitter - STEP_JITTER).coerceAtLeast(0)) },
                    onIncrease = { draft = draft.copy(jitter = (draft.jitter + STEP_JITTER).coerceAtMost(StepConfig.MAX_JITTER)) },
                )
                RowDivider()
                StepperRow(
                    title = "步频上限（接管模式）",
                    summary = "接管事件源时的步频上限（步/分钟）；0 表示随活动节律在 46–104 间自动变化",
                    value = "${draft.cadence}",
                    canDecrease = draft.cadence > 0,
                    canIncrease = draft.cadence < StepConfig.MAX_CADENCE,
                    onDecrease = { draft = draft.copy(cadence = (draft.cadence - STEP_CADENCE).coerceAtLeast(0)) },
                    onIncrease = { draft = draft.copy(cadence = (draft.cadence + STEP_CADENCE).coerceAtMost(StepConfig.MAX_CADENCE)) },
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
                StepperRow(
                    title = "截止时间",
                    summary = "当天该小时之后停止改写（24 表示全天）",
                    value = "${draft.endHour}:00",
                    canDecrease = draft.endHour > 0,
                    canIncrease = draft.endHour < 24,
                    onDecrease = { draft = draft.copy(endHour = draft.endHour - 1) },
                    onIncrease = { draft = draft.copy(endHour = draft.endHour + 1) },
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StyleButton(
                    text = "保存并应用",
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        repo.saveConfigFor(packageName, draft)
                        onRevision()
                        Toast.makeText(context, "已保存 ${app.label} 的配置", Toast.LENGTH_SHORT).show()
                    },
                )
                StyleButton(
                    text = "恢复默认",
                    enabled = custom || draft != repo.defaultConfig(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        repo.clearOverride(packageName)
                        onRevision()
                        Toast.makeText(context, "${app.label} 已跟随默认", Toast.LENGTH_SHORT).show()
                    },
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
}

private fun strategyIcon(strategy: HookStrategy): Int = when (strategy) {
    HookStrategy.SENSOR -> R.drawable.ic_nav_apps
    HookStrategy.SENSOR_LISTENER -> R.drawable.ic_refresh
    HookStrategy.WECHAT -> R.drawable.ic_notifications
    HookStrategy.ALIPAY -> R.drawable.ic_qs_tile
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
