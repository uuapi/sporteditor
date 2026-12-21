package io.github.uuapi.sporteditor.ui.screens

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uuapi.apkuikit.ActionBottomSheet
import com.uuapi.apkuikit.ApkUiAvatar
import com.uuapi.apkuikit.ApkUiNotice
import com.uuapi.apkuikit.ApkUiPullRefresh
import com.uuapi.apkuikit.AsyncContent
import com.uuapi.apkuikit.ConfirmDialog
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
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.SettingsRepository
import io.github.uuapi.sporteditor.ui.components.StatTile
import io.github.uuapi.sporteditor.ui.components.StepConfigEditor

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
    val config = remember(revision) { repo.defaultConfig() }
    val active = remember(revision) { repo.activeCount() }
    val overrides = remember(revision) { repo.overrideCount() }
    val bound = repo.serviceBound
    val total = TargetCatalog.all.size
    val grouped = remember { TargetCatalog.grouped() }
    val distribution = remember { grouped.values.map { it.size.toFloat() } }
    val wide = rememberWindowWidthClass().isAtLeast(WindowWidthClass.EXPANDED)
    val style = LocalApkUiStyle.current
    val actions = rememberOverviewController(repo = repo, onRevision = onRevision)
    var chartMode by rememberSaveable { mutableIntStateOf(0) }

    val quickEntries = listOf(
        SettingsCategoryEntry("apps", stringResource(R.string.quick_apps), R.drawable.ic_nav_apps),
        SettingsCategoryEntry("appearance", stringResource(R.string.quick_appearance), R.drawable.ic_palette),
        SettingsCategoryEntry("tools", stringResource(R.string.quick_tools), R.drawable.ic_code),
        SettingsCategoryEntry("health", stringResource(R.string.quick_health), R.drawable.ic_qs_tile),
    )

    val stats = listOf(
        StatSpec(stringResource(R.string.stat_supported_label), total.toFloat(), stringResource(R.string.stat_supported_detail)),
        StatSpec(
            label = stringResource(R.string.stat_active_label),
            value = active.toFloat(),
            detail = if (overrides > 0) stringResource(R.string.stat_active_overrides, overrides) else stringResource(R.string.stat_active_default),
        ),
        StatSpec(stringResource(R.string.stat_default_m_label), config.m.toFloat(), stringResource(config.mode.labelRes)),
        StatSpec(
            label = stringResource(R.string.stat_daily_limit_label),
            value = config.dailyLimit.toFloat(),
            detail = stringResource(R.string.stat_daily_limit_detail, config.jitter, config.endHour),
        ),
    )

    ApkUiPullRefresh(
        isRefreshing = actions.refreshing,
        onRefresh = { actions.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        PageColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            item { HeroCard(bound = bound, style = style) }

            item { SectionHeader(stringResource(R.string.section_quick_entries)) }
            item {
                SettingsCategoryGrid(
                    entries = quickEntries,
                    onOpen = { entry ->
                        when (entry.key) {
                            "apps" -> onOpenTab(1)
                            "appearance" -> onOpenTab(2)
                            "tools" -> actions.showTools = true
                            "health" -> actions.launchHealth?.invoke()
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

            item { SectionHeader(stringResource(R.string.section_default_policy)) }
            item {
                GroupCard {
                    SettingsSwitchRow(
                        icon = R.drawable.ic_nav_status,
                        title = stringResource(R.string.default_enable_title),
                        summary = stringResource(R.string.default_enable_summary),
                        checked = config.enabled,
                        onChange = {
                            repo.saveDefault(config.copy(enabled = it))
                            onRevision()
                        },
                    )
                    RowDivider()
                    StepConfigEditor(
                        config = config,
                        onChange = {
                            repo.saveDefault(it)
                            onRevision()
                        },
                        dailyResetSummary = R.string.daily_reset_summary_default,
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.section_tools)) }
            item {
                GroupCard {
                    SettingsActionRow(
                        icon = R.drawable.ic_code,
                        title = stringResource(R.string.tools_entry_title),
                        summary = stringResource(R.string.tools_entry_summary),
                        trailingIcon = R.drawable.ic_chevron_right,
                        onClick = { actions.showTools = true },
                    )
                }
            }
            actions.diagState?.let { state ->
                item {
                    AsyncContent(
                        state = state,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        onRetry = { actions.loadDiagnostics() },
                        loading = {
                            SkeletonList(rows = 2, modifier = Modifier.padding(vertical = 4.dp))
                        },
                    ) { text ->
                        ApkUiNotice(
                            message = text,
                            title = stringResource(R.string.diag_notice_title),
                            tone = NoticeTone.INFO,
                            onDismiss = { actions.dismissDiagnostics() },
                            dismissLabel = stringResource(R.string.dialog_close),
                        )
                    }
                }
            }
            item { NoteText(stringResource(R.string.note_config_source)) }

            item { SectionHeader(stringResource(R.string.section_app_overview)) }
            item {
                GroupCard {
                    GroupBlockColumn(Modifier.padding(18.dp)) {
                        SegmentedTabs(
                            options = listOf(
                                stringResource(R.string.chart_tab_strategy),
                                stringResource(R.string.chart_tab_enabled),
                            ),
                            selectedIndex = chartMode,
                            onSelect = { chartMode = it },
                        )
                        Spacer(Modifier.height(12.dp))
                        DotGridBackground(
                            modifier = Modifier.fillMaxWidth().clip(styleShapeTile(style)),
                        ) {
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
                                        stringResource(R.string.chart_label_strategy, total)
                                    } else {
                                        stringResource(R.string.chart_label_enabled, total)
                                    },
                                    value = if (chartMode == 0) {
                                        stringResource(R.string.chart_value_strategy, grouped.size)
                                    } else {
                                        stringResource(R.string.chart_value_enabled, active, total - active)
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
                                        text = stringResource(
                                            R.string.pill_strategy,
                                            stringResource(strategy.labelRes),
                                            apps.size,
                                        ),
                                        container = MaterialTheme.colorScheme.secondaryContainer,
                                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            } else {
                                Pill(
                                    text = stringResource(R.string.pill_enabled, active),
                                    container = MaterialTheme.colorScheme.secondaryContainer,
                                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Pill(
                                    text = stringResource(R.string.pill_disabled, total - active),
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
                    NoteText(stringResource(R.string.note_connected))
                } else {
                    ApkUiNotice(
                        message = stringResource(R.string.notice_disconnected_message),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        title = stringResource(R.string.notice_disconnected_title),
                        tone = NoticeTone.WARNING,
                    )
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (actions.showTools) {
        ActionBottomSheet(
            title = stringResource(R.string.tools_sheet_title),
            actions = actions.tools,
            onDismiss = { actions.showTools = false },
        )
    }

    if (actions.pendingImport != null) {
        ConfirmDialog(
            visible = true,
            title = stringResource(R.string.import_confirm_title),
            message = stringResource(R.string.import_confirm_message),
            confirmLabel = stringResource(R.string.import_confirm_action),
            destructive = true,
            onConfirm = { actions.confirmImport() },
            onDismiss = { actions.dismissImport() },
        )
    }
}

@Composable
private fun HeroCard(bound: Boolean, style: ApkUiStyle) {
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
                        name = stringResource(R.string.hero_avatar_name),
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
                            text = stringResource(if (bound) R.string.hero_connected else R.string.hero_disconnected),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Spacer(Modifier.height(4.dp))
                        ShimmerText(
                            text = stringResource(if (bound) R.string.hero_sub_connected else R.string.hero_sub_disconnected),
                            style = MaterialTheme.typography.bodyMedium,
                            baseColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        StatusTag(
                            text = stringResource(if (bound) R.string.hero_status_connected else R.string.hero_status_disconnected),
                            level = if (bound) StatusLevel.OK else StatusLevel.WARN,
                        )
                    }
                }
            }
        }
    }
}
