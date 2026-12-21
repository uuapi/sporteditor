package io.github.uuapi.sporteditor.ui.screens

import android.content.res.Resources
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uuapi.apkuikit.ConfirmDialog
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
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepMode
import io.github.uuapi.sporteditor.target.HookStrategy
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.LocalToastHost
import io.github.uuapi.sporteditor.ui.SettingsRepository
import io.github.uuapi.sporteditor.ui.components.StepConfigEditor

/**
 * Adaptive master-detail app list. Expanded windows show the list and the selected app's
 * settings side by side; compact windows navigate between the two. Search, strategy filter
 * chips and the selection itself are hoisted to the root so the scaffold title and navigation
 * icon follow the selected app.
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
    val resources = LocalResources.current
    var query by rememberSaveable { mutableStateOf("") }
    val allFilter = stringResource(R.string.apps_filter_all)
    var filterLabel by rememberSaveable { mutableStateOf(allFilter) }
    val keyword = query.trim()
    val window = rememberWindowWidthClass()
    val compactDetail = selectedPackage != null && !window.isAtLeast(WindowWidthClass.EXPANDED)

    val filterOptions = listOf(allFilter) + HookStrategy.entries.map { stringResource(it.labelRes) }
    val strategyByPackage = TargetCatalog.all.associate { it.packageName to resources.getString(it.strategy.labelRes) }

    val allEntries = remember(revision, repo.serviceBound, resources) {
        TargetCatalog.all.map { app ->
            val config = repo.configFor(app.packageName)
            val custom = repo.hasOverride(app.packageName)
            ListDetailEntry(
                id = app.packageName,
                title = app.label,
                subtitle = buildString {
                    append(app.packageName)
                    if (custom) append(resources.getString(R.string.apps_item_custom_suffix))
                    append(resources.getString(R.string.apps_item_summary_sep))
                    append(config.summary(resources))
                },
                badge = resources.getString(app.strategy.labelRes),
            )
        }
    }
    val entries = remember(allEntries, keyword, filterLabel) {
        allEntries.filter { entry ->
            val matchesKeyword = keyword.isEmpty() ||
                entry.title.contains(keyword, ignoreCase = true) ||
                entry.id.contains(keyword, ignoreCase = true)
            val matchesFilter = filterLabel == allFilter || strategyByPackage[entry.id] == filterLabel
            matchesKeyword && matchesFilter
        }
    }

    LaunchedEffect(keyword, filterLabel, allFilter) {
        if (filterLabel != allFilter && filterLabel !in filterOptions) filterLabel = allFilter
    }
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
                placeholder = stringResource(R.string.apps_search_placeholder),
                leadingIcon = { StyleIcon(R.drawable.ic_search, null) },
            )
            StyleFilterChipRow(
                options = filterOptions,
                selected = setOf(filterLabel),
                onSelectionChange = { selection -> filterLabel = selection.firstOrNull() ?: allFilter },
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
            title = stringResource(R.string.apps_list_title, entries.size),
            backLabel = stringResource(R.string.apps_back_label),
            emptyTitle = stringResource(R.string.apps_empty_title),
            emptyDescription = stringResource(R.string.apps_empty_desc, TargetCatalog.all.size),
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
    val resources = LocalResources.current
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
                    text = stringResource(app.strategy.labelRes),
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                StatusTag(
                    text = stringResource(if (custom) R.string.apps_custom else R.string.apps_follow_default),
                    level = if (custom) StatusLevel.INFO else StatusLevel.UNKNOWN,
                )
                StatusTag(
                    text = stringResource(if (draft.enabled) R.string.apps_enabled else R.string.apps_disabled),
                    level = if (draft.enabled) StatusLevel.OK else StatusLevel.WARN,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.apps_section_edit)) }
        item {
            GroupCard {
                SettingsSwitchRow(
                    icon = R.drawable.ic_nav_status,
                    title = stringResource(R.string.apps_enable_title),
                    summary = stringResource(R.string.apps_enable_summary),
                    checked = draft.enabled,
                    onChange = { draft = draft.copy(enabled = it) },
                )
                RowDivider()
                StepConfigEditor(
                    config = draft,
                    onChange = { draft = it },
                    targetOptions = true,
                    showMax = true,
                    showCadence = true,
                    dailyResetSummary = R.string.daily_reset_summary_app,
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
                        text = stringResource(R.string.apps_save),
                        primary = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            repo.saveConfigFor(packageName, draft)
                            onRevision()
                            toast.success(resources.getString(R.string.toast_app_saved, app.label))
                        },
                    )
                }
                StyleButton(
                    text = stringResource(R.string.apps_restore),
                    enabled = custom || draft != repo.defaultConfig(),
                    modifier = Modifier.weight(1f),
                    onClick = { showRestoreConfirm = true },
                )
            }
        }

        item { SectionHeader(stringResource(R.string.apps_section_strategy)) }
        item {
            GroupCard {
                GroupBlockColumn(Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(app.strategy.labelRes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(app.strategy.descriptionRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            NoteText(
                stringResource(
                    if (custom) R.string.apps_note_custom else R.string.apps_note_default,
                ),
            )
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    ConfirmDialog(
        visible = showRestoreConfirm,
        title = stringResource(R.string.apps_restore_title),
        message = stringResource(R.string.apps_restore_message, app.label, app.packageName),
        confirmLabel = stringResource(R.string.apps_restore_confirm),
        destructive = true,
        onConfirm = {
            showRestoreConfirm = false
            repo.clearOverride(packageName)
            onRevision()
            toast.info(resources.getString(R.string.toast_app_follow_default, app.label))
        },
        onDismiss = { showRestoreConfirm = false },
    )
}

private fun StepConfig.summary(resources: Resources): String = when {
    !enabled -> resources.getString(R.string.apps_summary_disabled)
    else -> buildString {
        append(resources.getString(mode.labelRes))
        append(resources.getString(R.string.apps_item_summary_sep))
        append(
            when (mode) {
                StepMode.MULTIPLY -> resources.getString(R.string.summary_multiply, m)
                StepMode.ADD -> resources.getString(R.string.summary_add, m)
                StepMode.AUTO -> resources.getString(R.string.summary_auto, m)
                StepMode.REPLACE -> resources.getString(R.string.summary_replace, m)
            },
        )
        append(resources.getString(R.string.apps_item_summary_sep))
        append(resources.getString(R.string.summary_budget, dailyLimit))
        append(resources.getString(R.string.apps_item_summary_sep))
        append(resources.getString(delivery.labelRes))
    }
}
