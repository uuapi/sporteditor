package io.github.uuapi.sporteditor.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.uuapi.apkuikit.FolkDropdownRow
import com.uuapi.apkuikit.GroupCardScope
import com.uuapi.apkuikit.RowDivider
import com.uuapi.apkuikit.SettingsSwitchRow
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.SimulateMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepMode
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
 * Shared step-parameter rows for both the global defaults and per-app overrides. Emits rows
 * directly into a [GroupCardScope] so Mochi can keep measuring each row geometry.
 *
 * [targetOptions] adds the per-app delivery and sensor simulation selectors; [showMax] and
 * [showCadence] expose the optional per-app limits. Slider drafts commit on release so a drag
 * does not write preferences (or trigger remote sync) on every tick.
 */
@Composable
fun GroupCardScope.StepConfigEditor(
    config: StepConfig,
    onChange: (StepConfig) -> Unit,
    targetOptions: Boolean = false,
    showMax: Boolean = false,
    showCadence: Boolean = false,
    dailyResetSummary: Int = R.string.daily_reset_summary_default,
) {
    var jitterDraft by remember(config.jitter) { mutableFloatStateOf(config.jitter.toFloat()) }
    var cadenceDraft by remember(config.cadence) { mutableFloatStateOf(config.cadence.toFloat()) }
    var endHourDraft by remember(config.endHour) { mutableFloatStateOf(config.endHour.toFloat()) }

    FolkDropdownRow(
        title = stringResource(R.string.step_mode_title),
        value = stringResource(config.mode.labelRes),
        summary = stringResource(config.mode.descriptionRes),
        icon = R.drawable.ic_refresh,
        options = StepMode.entries.map { stringResource(it.labelRes) },
        selectedIndex = config.mode.ordinal,
        onSelect = { onChange(config.withMode(StepMode.entries[it])) },
    )

    if (targetOptions) {
        RowDivider()
        FolkDropdownRow(
            title = stringResource(R.string.apps_delivery_title),
            value = stringResource(config.delivery.labelRes),
            summary = stringResource(config.delivery.descriptionRes),
            icon = R.drawable.ic_nav_status,
            options = DeliveryMode.entries.map { stringResource(it.labelRes) },
            selectedIndex = config.delivery.ordinal,
            onSelect = { onChange(config.copy(delivery = DeliveryMode.entries[it])) },
        )
        RowDivider()
        FolkDropdownRow(
            title = stringResource(R.string.apps_simulate_title),
            value = stringResource(config.simulate.labelRes),
            summary = stringResource(config.simulate.descriptionRes),
            icon = R.drawable.ic_dashboard,
            options = SimulateMode.entries.map { stringResource(it.labelRes) },
            selectedIndex = config.simulate.ordinal,
            onSelect = { onChange(config.copy(simulate = SimulateMode.entries[it])) },
        )
    }

    RowDivider()
    StepperRow(
        title = stringResource(R.string.base_m_title),
        summary = stringResource(
            when (config.mode) {
                StepMode.MULTIPLY -> R.string.base_m_desc_multiply
                StepMode.ADD -> R.string.base_m_desc_add
                StepMode.AUTO -> R.string.base_m_desc_auto
                StepMode.REPLACE -> R.string.base_m_desc_replace
            },
        ),
        value = config.m,
        min = StepConfig.MIN_M,
        max = StepConfig.MAX_M,
        step = STEP_M,
        onValueChange = { onChange(config.copy(m = it)) },
    )

    if (showMax) {
        RowDivider()
        StepperRow(
            title = stringResource(R.string.max_title),
            summary = stringResource(R.string.max_summary),
            value = config.max,
            min = StepConfig.MIN_MAX,
            max = StepConfig.MAX_MAX,
            step = STEP_MAX,
            onValueChange = { onChange(config.copy(max = it)) },
        )
    }

    RowDivider()
    StepperRow(
        title = stringResource(R.string.daily_limit_title),
        summary = stringResource(R.string.daily_limit_summary),
        value = config.dailyLimit,
        min = StepConfig.MIN_DAILY_LIMIT,
        max = StepConfig.MAX_MAX,
        step = STEP_DAILY,
        onValueChange = { onChange(config.copy(dailyLimit = it)) },
    )

    RowDivider()
    SliderRow(
        title = stringResource(R.string.daily_jitter_title),
        summary = stringResource(R.string.daily_jitter_summary),
        valueText = "${jitterDraft.roundToInt()}",
        value = jitterDraft,
        valueRange = 0f..StepConfig.MAX_JITTER.toFloat(),
        steps = JITTER_STEPS,
        onValueChange = { jitterDraft = it },
        onValueChangeFinished = {
            val next = jitterDraft.roundToInt()
            if (next != config.jitter) onChange(config.copy(jitter = next))
        },
    )

    if (showCadence) {
        RowDivider()
        SliderRow(
            title = stringResource(R.string.step_cadence_title),
            summary = stringResource(R.string.step_cadence_summary),
            valueText = if (cadenceDraft.roundToInt() == 0) {
                stringResource(R.string.cadence_auto)
            } else {
                stringResource(R.string.cadence_value, cadenceDraft.roundToInt())
            },
            value = cadenceDraft,
            valueRange = 0f..StepConfig.MAX_CADENCE.toFloat(),
            steps = CADENCE_STEPS,
            onValueChange = { cadenceDraft = it },
            onValueChangeFinished = {
                val next = cadenceDraft.roundToInt()
                if (next != config.cadence) onChange(config.copy(cadence = next))
            },
        )
    }

    RowDivider()
    SettingsSwitchRow(
        icon = R.drawable.ic_refresh,
        title = stringResource(R.string.daily_reset_title),
        summary = stringResource(dailyResetSummary),
        checked = config.dailyReset,
        onChange = { onChange(config.copy(dailyReset = it)) },
    )

    RowDivider()
    SliderRow(
        title = stringResource(R.string.end_hour_title),
        summary = stringResource(R.string.end_hour_summary),
        valueText = "${endHourDraft.roundToInt()}:00",
        value = endHourDraft,
        valueRange = 0f..24f,
        steps = END_HOUR_STEPS,
        onValueChange = { endHourDraft = it },
        onValueChangeFinished = {
            val next = endHourDraft.roundToInt()
            if (next != config.endHour) onChange(config.copy(endHour = next))
        },
    )
}
