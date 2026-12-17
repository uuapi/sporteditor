package io.github.uuapi.sporteditor.ui.screens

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uuapi.uikit.FolkDropdownRow
import com.uuapi.uikit.GroupCard
import com.uuapi.uikit.NoteText
import com.uuapi.uikit.PageColumn
import com.uuapi.uikit.RowDivider
import com.uuapi.uikit.SectionHeader
import com.uuapi.uikit.SettingsSwitchRow
import com.uuapi.uikit.TopBarTitle
import com.uuapi.uikit.WaveChart
import com.uuapi.uikit.theme.LocalUiStyle
import com.uuapi.uikit.theme.UiStyle
import com.uuapi.uikit.theme.styleShapeLg
import com.uuapi.uikit.theme.styleSurface
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.SettingsRepository
import io.github.uuapi.sporteditor.ui.components.StatTile
import io.github.uuapi.sporteditor.ui.components.StepperRow

private const val STEP_M = 10
private const val STEP_MAX = 5_000

@Composable
fun OverviewScreen(
    repo: SettingsRepository,
    revision: Int,
    onRevision: () -> Unit,
) {
    val config = remember(revision) { repo.defaultConfig() }
    val active = remember(revision) { repo.activeCount() }
    val overrides = remember(revision) { repo.overrideCount() }
    val bound = repo.serviceBound
    val distribution = remember { TargetCatalog.grouped().values.map { it.size.toFloat() } }
    val style = LocalUiStyle.current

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
                    detail = if (config.auto) "自动阶梯 · 每步 +m" else "倍率放大 · ×${config.m}",
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "默认上限 max",
                    value = "${config.max}",
                    detail = "截止 ${config.endHour}:00",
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
                    summary = "未单独配置的目标应用都会跟随下面这组默认参数",
                    checked = config.enabled,
                    onChange = {
                        repo.saveDefault(config.copy(enabled = it))
                        onRevision()
                    },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "步数模式",
                    value = if (config.auto) "自动阶梯" else "倍率放大",
                    summary = if (config.auto) {
                        "第 n 个计步事件加上 m × n，触顶后阶梯归零"
                    } else {
                        "把上报步数直接乘以 m，超过上限则保持原值"
                    },
                    icon = R.drawable.ic_refresh,
                    options = listOf("自动阶梯", "倍率放大"),
                    selectedIndex = if (config.auto) 0 else 1,
                    onSelect = {
                        repo.saveDefault(config.copy(auto = it == 0))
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
                    summary = if (config.auto) "自动模式下每次阶梯叠加的基数" else "倍率模式下放大 reported 步数的倍数",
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
                    title = "步数上限 max",
                    summary = "改写后的步数不会超过该值",
                    value = "${config.max}",
                    canDecrease = config.max > StepConfig.MIN_MAX,
                    canIncrease = config.max < StepConfig.MAX_MAX,
                    onDecrease = {
                        repo.saveDefault(config.copy(max = (config.max - STEP_MAX).coerceAtLeast(StepConfig.MIN_MAX)))
                        onRevision()
                    },
                    onIncrease = {
                        repo.saveDefault(config.copy(max = (config.max + STEP_MAX).coerceAtMost(StepConfig.MAX_MAX)))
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

        item { SectionHeader("策略分布") }
        item {
            GroupCard {
                GroupBlock(Modifier.padding(18.dp)) {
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
