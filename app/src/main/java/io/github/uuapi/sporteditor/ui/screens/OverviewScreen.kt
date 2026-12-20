package io.github.uuapi.sporteditor.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.uuapi.uikit.FolkDropdownRow
import com.uuapi.uikit.GroupCard
import com.uuapi.uikit.NoteText
import com.uuapi.uikit.PageColumn
import com.uuapi.uikit.RowDivider
import com.uuapi.uikit.SectionHeader
import com.uuapi.uikit.SettingsActionRow
import com.uuapi.uikit.SettingsSwitchRow
import com.uuapi.uikit.TopBarTitle
import com.uuapi.uikit.WaveChart
import com.uuapi.uikit.theme.LocalUiStyle
import com.uuapi.uikit.theme.UiStyle
import com.uuapi.uikit.theme.styleShapeLg
import com.uuapi.uikit.theme.styleSurface
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.core.ConfigKeys
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepMode
import io.github.uuapi.sporteditor.health.HealthConnectWriter
import io.github.uuapi.sporteditor.module.Diagnostics
import io.github.uuapi.sporteditor.module.SecureConfigPublisher
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.SettingsRepository
import io.github.uuapi.sporteditor.ui.components.StatTile
import io.github.uuapi.sporteditor.ui.components.StepperRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STEP_M = 10
private const val STEP_MAX = 5_000
private const val STEP_DAILY = 5_000
private const val STEP_JITTER = 10

@Composable
fun OverviewScreen(
    repo: SettingsRepository,
    revision: Int,
    onRevision: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config = remember(revision) { repo.defaultConfig() }
    val active = remember(revision) { repo.activeCount() }
    val overrides = remember(revision) { repo.overrideCount() }
    val bound = repo.serviceBound
    val distribution = remember { TargetCatalog.grouped().values.map { it.size.toFloat() } }
    val style = LocalUiStyle.current
    var diagText by remember { mutableStateOf<String?>(null) }

    val writePermission = remember { HealthPermission.getWritePermission(StepsRecord::class) }
    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (granted.contains(writePermission)) {
            scope.launch {
                val total = HealthConnectWriter.targetSteps(repo.defaultConfig())
                val outcome = HealthConnectWriter.instance.applySteps(context.applicationContext, total)
                Toast.makeText(
                    context,
                    if (outcome.ok) {
                        "已写入 Health Connect：${outcome.written} 步（${outcome.sessions} 段" +
                            (outcome.readBack?.let { "，回读 $it 步" } ?: "") + "）"
                    } else {
                        "写入失败，请检查 Health Connect 状态"
                    },
                    Toast.LENGTH_SHORT,
                ).show()
            }
        } else {
            Toast.makeText(context, "未授予 Health Connect 写入权限", Toast.LENGTH_SHORT).show()
        }
    }

    PageColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp)) {
                TopBarTitle("运动修改器", "LSPosed 模块 · COUI / Miuix 双皮肤")
            }
        }
        item { HeroCard(bound = bound, style = style) }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatTile(
                    label = "支持应用",
                    value = "${TargetCatalog.all.size}",
                    detail = "作用域内目标包",
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "生效中",
                    value = "$active",
                    detail = if (overrides > 0) "$overrides 个已自定义" else "全部跟随默认",
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatTile(
                    label = "默认基数 m",
                    value = "${config.m}",
                    detail = config.mode.label,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "每日预算",
                    value = "${config.dailyLimit}",
                    detail = "抖动 +${config.jitter} · 截止 ${config.endHour}:00",
                    modifier = Modifier.weight(1f),
                )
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
                    value = "${config.m}",
                    canDecrease = config.m > StepConfig.MIN_M,
                    canIncrease = config.m < StepConfig.MAX_M,
                    onDecrease = {
                        repo.saveDefault(config.copy(m = (config.m - STEP_M).coerceAtLeast(StepConfig.MIN_M)))
                        onRevision()
                    },
                    onIncrease = {
                        repo.saveDefault(config.copy(m = (config.m + STEP_M).coerceAtMost(StepConfig.MAX_M)))
                        onRevision()
                    },
                )
                RowDivider()
                StepperRow(
                    title = "每日预算",
                    summary = "当天对外上报的最大增量，跨天重新计算且不回跳",
                    value = "${config.dailyLimit}",
                    canDecrease = config.dailyLimit > StepConfig.MIN_DAILY_LIMIT,
                    canIncrease = config.dailyLimit < StepConfig.MAX_MAX,
                    onDecrease = {
                        repo.saveDefault(config.copy(dailyLimit = (config.dailyLimit - STEP_DAILY).coerceAtLeast(StepConfig.MIN_DAILY_LIMIT)))
                        onRevision()
                    },
                    onIncrease = {
                        repo.saveDefault(config.copy(dailyLimit = (config.dailyLimit + STEP_DAILY).coerceAtMost(StepConfig.MAX_MAX)))
                        onRevision()
                    },
                )
                RowDivider()
                StepperRow(
                    title = "每日抖动",
                    summary = "每天在预算上叠加 0..该值 的随机额度（0 关闭）",
                    value = "${config.jitter}",
                    canDecrease = config.jitter > 0,
                    canIncrease = config.jitter < StepConfig.MAX_JITTER,
                    onDecrease = {
                        repo.saveDefault(config.copy(jitter = (config.jitter - STEP_JITTER).coerceAtLeast(0)))
                        onRevision()
                    },
                    onIncrease = {
                        repo.saveDefault(config.copy(jitter = (config.jitter + STEP_JITTER).coerceAtMost(StepConfig.MAX_JITTER)))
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
                StepperRow(
                    title = "截止时间",
                    summary = "当天该小时之后停止改写（24 表示全天）",
                    value = "${config.endHour}:00",
                    canDecrease = config.endHour > 0,
                    canIncrease = config.endHour < 24,
                    onDecrease = {
                        repo.saveDefault(config.copy(endHour = config.endHour - 1))
                        onRevision()
                    },
                    onIncrease = {
                        repo.saveDefault(config.copy(endHour = config.endHour + 1))
                        onRevision()
                    },
                )
            }
        }

        item { SectionHeader("配置通道") }
        item {
            GroupCard {
                SettingsActionRow(
                    icon = R.drawable.ic_code,
                    title = "发布配置到 Settings.Secure",
                    summary = "需 root：写入 sporteditor_config，重启或远程偏好未连接时目标应用仍可读取",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = {
                        scope.launch {
                            val appContext = context.applicationContext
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
                            Toast.makeText(
                                context,
                                if (result.ok) {
                                    "已发布到 Settings.Secure（${ConfigKeys.SECURE_CONFIG_KEY}）"
                                } else {
                                    "发布失败：${result.output.ifBlank { "请检查 root 授权" }}"
                                },
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
                RowDivider()
                SettingsActionRow(
                    icon = R.drawable.ic_nav_apps,
                    title = "复制配置 JSON",
                    summary = "把默认值与全部单应用覆盖导出到剪贴板，可用于备份或 Settings.Secure",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = {
                        copyToClipboard(context, "sporteditor-config", repo.configJson())
                        Toast.makeText(context, "配置 JSON 已复制到剪贴板", Toast.LENGTH_SHORT).show()
                    },
                )
                RowDivider()
                SettingsActionRow(
                    icon = R.drawable.ic_refresh,
                    title = "从剪贴板导入配置",
                    summary = "解析剪贴板中的配置 JSON，替换默认值与全部单应用覆盖并立即同步",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = {
                        val text = readClipboard(context)
                        if (text.isNullOrBlank()) {
                            Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                        } else if (repo.importConfigJson(text)) {
                            onRevision()
                            Toast.makeText(context, "配置已导入并同步", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "导入失败：JSON 无效或缺少 default", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
        item {
            NoteText("配置读取顺序：libxposed 远程偏好 → Settings.Secure（sporteditor_config，1 秒缓存）→ 内置默认值。")
        }

        item { SectionHeader("系统健康出口") }
        item {
            GroupCard {
                SettingsActionRow(
                    icon = R.drawable.ic_qs_tile,
                    title = "同步到 Health Connect",
                    summary = "按活动时段分片写入今日目标步数（默认预算 + 当日抖动，写后回读确认）",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = {
                        val appContext = context.applicationContext
                        if (HealthConnectWriter.instance.clientOrNull(appContext) == null) {
                            Toast.makeText(context, "设备未安装或未启用 Health Connect", Toast.LENGTH_SHORT).show()
                        } else {
                            scope.launch {
                                if (HealthConnectWriter.instance.hasWritePermission(appContext)) {
                                    val total = HealthConnectWriter.targetSteps(repo.defaultConfig())
                                    val outcome = HealthConnectWriter.instance.applySteps(appContext, total)
                                    Toast.makeText(
                                        context,
                                        if (outcome.ok) {
                                            "已写入 Health Connect：${outcome.written} 步（${outcome.sessions} 段" +
                                                (outcome.readBack?.let { "，回读 $it 步" } ?: "") + "）"
                                        } else {
                                            "写入失败，请检查权限"
                                        },
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    permissionLauncher.launch(setOf(writePermission))
                                }
                            }
                        }
                    },
                )
            }
        }

        item { SectionHeader("诊断") }
        item {
            GroupCard {
                SettingsActionRow(
                    icon = R.drawable.ic_dashboard,
                    title = "读取目标进程状态（root）",
                    summary = "读取已启用目标私有目录的 sporteditor_state，确认事件改写是否已生效",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = {
                        scope.launch {
                            val packages = TargetCatalog.all
                                .filter { repo.configFor(it.packageName).enabled }
                                .map { it.packageName }
                            diagText = withContext(Dispatchers.IO) {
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
                        }
                    },
                )
                RowDivider()
                SettingsActionRow(
                    icon = R.drawable.ic_code,
                    title = "复制模块日志（root）",
                    summary = "抓取 logcat -s SportEditor 最近日志到剪贴板，便于排查 Hook 装载与配置来源",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = {
                        scope.launch {
                            val logs = withContext(Dispatchers.IO) { Diagnostics.readLogs() }
                            if (logs.isBlank()) {
                                Toast.makeText(context, "未读取到日志（需要 root 或最近没有模块日志）", Toast.LENGTH_SHORT).show()
                            } else {
                                copyToClipboard(context, "sporteditor-log", logs)
                                Toast.makeText(context, "已复制 ${logs.lines().size} 行模块日志", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
            }
        }
        diagText?.let { text ->
            item { NoteText(text) }
        }

        item { SectionHeader("策略分布") }
        item {
            GroupCard {
                androidx.compose.foundation.layout.Box(Modifier.padding(18.dp)) {
                    WaveChart(
                        label = "按 Hook 策略统计 · ${TargetCatalog.all.size} 个目标",
                        value = "${TargetCatalog.grouped().size} 类策略",
                        samples = distribution,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        item {
            NoteText(
                if (bound) {
                    "已连接 LSPosed 服务：每次修改都会同步到远程偏好，目标应用进程内立即生效。"
                } else {
                    "尚未连接 LSPosed 服务：当前只修改本地配置；在 LSPosed 管理器中启用模块并勾选作用域后会自动同步。"
                },
            )
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun HeroCard(bound: Boolean, style: UiStyle) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .styleSurface(
                shape = styleShapeLg(style),
                containerColor = MaterialTheme.colorScheme.surfaceBright,
                style = style,
            ),
    ) {
        Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_status_filled),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (bound) "模块已连接 LSPosed" else "等待 LSPosed 连接",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (bound) {
                        "步骤配置已同步到远程偏好，目标应用内立即生效。"
                    } else {
                        "先在 LSPosed 中启用本模块并勾选作用域；连接成功后配置会自动推送。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
