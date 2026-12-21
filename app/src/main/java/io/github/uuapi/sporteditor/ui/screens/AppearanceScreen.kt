package io.github.uuapi.sporteditor.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.uuapi.apkuikit.ApkUiAvatar
import com.uuapi.apkuikit.FolkDropdownRow
import com.uuapi.apkuikit.GroupCard
import com.uuapi.apkuikit.KeyColorSwatch
import com.uuapi.apkuikit.PageColumn
import com.uuapi.apkuikit.Pill
import com.uuapi.apkuikit.RowDivider
import com.uuapi.apkuikit.RowSummary
import com.uuapi.apkuikit.RowTitle
import com.uuapi.apkuikit.SectionHeader
import com.uuapi.apkuikit.SettingsActionRow
import com.uuapi.apkuikit.SettingsSwitchRow
import com.uuapi.apkuikit.motion.MovingBorderBox
import com.uuapi.apkuikit.theme.ApkUiStyle
import com.uuapi.apkuikit.theme.AppearanceSettings
import com.uuapi.apkuikit.theme.ColorMode
import com.uuapi.apkuikit.theme.ColorSpecOption
import com.uuapi.apkuikit.theme.ContrastOption
import com.uuapi.apkuikit.theme.KeyColors
import com.uuapi.apkuikit.theme.LocalApkUiStyle
import com.uuapi.apkuikit.theme.PaletteStyleOption
import com.uuapi.apkuikit.theme.styleShapeLg
import io.github.uuapi.sporteditor.BuildConfig
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.ui.AppearancePrefs

@StringRes
private fun skinNameRes(style: ApkUiStyle): Int = when (style) {
    ApkUiStyle.COUI -> R.string.skin_coui
    ApkUiStyle.MIUIX -> R.string.skin_miuix
    ApkUiStyle.MOCHI -> R.string.skin_mochi
    ApkUiStyle.MATERIAL -> R.string.skin_material
}

@StringRes
private fun paletteNameRes(option: PaletteStyleOption): Int = when (option) {
    PaletteStyleOption.TONAL_SPOT -> R.string.palette_tonal_spot
    PaletteStyleOption.NEUTRAL -> R.string.palette_neutral
    PaletteStyleOption.VIBRANT -> R.string.palette_vibrant
    PaletteStyleOption.EXPRESSIVE -> R.string.palette_expressive
    PaletteStyleOption.RAINBOW -> R.string.palette_rainbow
    PaletteStyleOption.FRUIT_SALAD -> R.string.palette_fruit_salad
    PaletteStyleOption.MONOCHROME -> R.string.palette_monochrome
    PaletteStyleOption.FIDELITY -> R.string.palette_fidelity
    PaletteStyleOption.CONTENT -> R.string.palette_content
}

@StringRes
private fun specNameRes(option: ColorSpecOption): Int = when (option) {
    ColorSpecOption.SPEC_2021 -> R.string.spec_classic
    ColorSpecOption.SPEC_2025 -> R.string.spec_new
}

@StringRes
private fun contrastNameRes(option: ContrastOption): Int = when (option) {
    ContrastOption.STANDARD -> R.string.contrast_standard
    ContrastOption.MEDIUM -> R.string.contrast_medium
    ContrastOption.HIGH -> R.string.contrast_high
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(
    appearance: AppearanceSettings,
    onAppearanceChange: (AppearanceSettings) -> Unit,
    frosted: Boolean,
    onFrostedChange: (Boolean) -> Unit,
    onOpenAbout: () -> Unit,
) {
    val skins = AppearancePrefs.supportedSkins
    val selectedSkinIndex = skins.indexOf(appearance.apkUiStyle).coerceAtLeast(0)
    val style = LocalApkUiStyle.current

    PageColumn(Modifier.fillMaxSize()) {
        item {
            MovingBorderBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                shape = styleShapeLg(style),
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ApkUiAvatar(name = stringResource(skinNameRes(appearance.apkUiStyle)), size = 44.dp)
                        Column(Modifier.weight(1f)) {
                            RowTitle(stringResource(R.string.appearance_current_title))
                            Spacer(Modifier.height(2.dp))
                            RowSummary(stringResource(skinNameRes(appearance.apkUiStyle)), small = true)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Pill(
                            text = stringResource(appearance.colorMode.labelRes),
                            container = MaterialTheme.colorScheme.secondaryContainer,
                            content = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Pill(
                            text = stringResource(paletteNameRes(appearance.paletteStyle)),
                            container = MaterialTheme.colorScheme.surfaceContainerHighest,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Pill(
                            text = stringResource(contrastNameRes(appearance.contrast)),
                            container = MaterialTheme.colorScheme.surfaceContainerHighest,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (frosted) {
                            Pill(
                                text = stringResource(R.string.appearance_pill_frosted),
                                container = MaterialTheme.colorScheme.tertiaryContainer,
                                content = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }
        }

        item { SectionHeader(stringResource(R.string.appearance_section_style)) }
        item {
            GroupCard {
                FolkDropdownRow(
                    title = stringResource(R.string.appearance_style_title),
                    value = stringResource(skinNameRes(appearance.apkUiStyle)),
                    icon = R.drawable.ic_palette,
                    options = skins.map { stringResource(skinNameRes(it)) },
                    selectedIndex = selectedSkinIndex,
                    onSelect = { onAppearanceChange(appearance.copy(apkUiStyle = skins[it])) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = stringResource(R.string.appearance_dark_title),
                    value = stringResource(appearance.colorMode.labelRes),
                    summary = stringResource(
                        if (appearance.colorMode.monet) R.string.appearance_dark_summary_monet
                        else R.string.appearance_dark_summary_manual,
                    ),
                    icon = R.drawable.ic_brightness,
                    options = ColorMode.entries.map { stringResource(it.labelRes) },
                    selectedIndex = appearance.colorMode.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(colorMode = ColorMode.entries[it])) },
                )
            }
        }

        item { SectionHeader(stringResource(R.string.appearance_section_seed)) }
        item {
            GroupCard {
                GroupBlock(Modifier.padding(16.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KeyColors.all.forEach { option ->
                            KeyColorSwatch(
                                option = option,
                                selected = appearance.keyColor == option.argb,
                                onClick = { onAppearanceChange(appearance.copy(keyColor = option.argb)) },
                            )
                        }
                    }
                }
            }
        }

        item { SectionHeader(stringResource(R.string.appearance_section_colors)) }
        item {
            GroupCard {
                FolkDropdownRow(
                    title = stringResource(R.string.appearance_palette_title),
                    value = stringResource(paletteNameRes(appearance.paletteStyle)),
                    summary = appearance.paletteStyle.description,
                    icon = R.drawable.ic_palette,
                    options = PaletteStyleOption.entries.map { stringResource(paletteNameRes(it)) },
                    selectedIndex = appearance.paletteStyle.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(paletteStyle = PaletteStyleOption.entries[it])) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = stringResource(R.string.appearance_spec_title),
                    value = stringResource(specNameRes(appearance.colorSpec)),
                    summary = if (appearance.colorSpec == ColorSpecOption.SPEC_2025 && !appearance.paletteStyle.supportsSpec2025) {
                        stringResource(R.string.appearance_spec_fallback)
                    } else {
                        null
                    },
                    options = ColorSpecOption.entries.map { stringResource(specNameRes(it)) },
                    selectedIndex = appearance.colorSpec.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(colorSpec = ColorSpecOption.entries[it])) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = stringResource(R.string.appearance_contrast_title),
                    value = stringResource(contrastNameRes(appearance.contrast)),
                    options = ContrastOption.entries.map { stringResource(contrastNameRes(it)) },
                    selectedIndex = appearance.contrast.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(contrast = ContrastOption.entries[it])) },
                )
            }
        }

        item { SectionHeader(stringResource(R.string.appearance_section_bar)) }
        item {
            GroupCard {
                SettingsSwitchRow(
                    icon = R.drawable.ic_dashboard,
                    title = stringResource(R.string.appearance_frosted_title),
                    summary = stringResource(R.string.appearance_frosted_summary),
                    checked = frosted,
                    onChange = onFrostedChange,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.appearance_section_about)) }
        item {
            GroupCard {
                SettingsActionRow(
                    icon = R.drawable.ic_level_info,
                    title = stringResource(R.string.appearance_about_title),
                    summary = stringResource(
                        R.string.appearance_about_summary,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE,
                    ),
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = onOpenAbout,
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
