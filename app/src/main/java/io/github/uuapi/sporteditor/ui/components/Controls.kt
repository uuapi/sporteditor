package io.github.uuapi.sporteditor.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uuapi.apkuikit.RowSummary
import com.uuapi.apkuikit.RowTitle
import com.uuapi.apkuikit.StyleSlider
import com.uuapi.apkuikit.StyleStepper
import com.uuapi.apkuikit.motion.AnimatedNumber
import com.uuapi.apkuikit.theme.LocalApkUiStyle
import com.uuapi.apkuikit.theme.styleShapeLg
import com.uuapi.apkuikit.theme.styleSurface

/**
 * A settings row backed by apkuikit's skin-aware [StyleStepper]: step buttons come from the
 * active skin, values are clamped to [min]..[max] with an accessible touch target.
 */
@Composable
fun StepperRow(
    title: String,
    summary: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    valueFormatter: (Int) -> String = { it.toString() },
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            RowTitle(title)
            Spacer(Modifier.height(2.dp))
            RowSummary(summary, small = true)
        }
        Spacer(Modifier.width(12.dp))
        StyleStepper(
            value = value,
            onValueChange = onValueChange,
            min = min,
            max = max,
            step = step,
            valueFormatter = valueFormatter,
        )
    }
}

/**
 * A settings row backed by apkuikit's skin-aware [StyleSlider] (native COUI / Miuix / Mochi
 * slider with the shared Material fallback). The current value is shown next to the title;
 * [onValueChangeFinished] lets callers persist a drag only once it settles.
 */
@Composable
fun SliderRow(
    title: String,
    summary: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RowTitle(title)
                Spacer(Modifier.height(2.dp))
                RowSummary(summary, small = true)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(4.dp))
        StyleSlider(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished,
        )
    }
}

/** Metric tile on the overview screen: apkuikit skin surface with a count-up number. */
@Composable
fun StatTile(
    label: String,
    value: Float,
    detail: String,
    modifier: Modifier = Modifier,
    prefix: String = "",
    suffix: String = "",
    decimals: Int = 0,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    val style = LocalApkUiStyle.current
    Column(
        modifier = modifier
            .styleSurface(
                shape = styleShapeLg(style),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                style = style,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        AnimatedNumber(
            value = value,
            decimals = decimals,
            prefix = prefix,
            suffix = suffix,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = accent,
        )
    }
}
