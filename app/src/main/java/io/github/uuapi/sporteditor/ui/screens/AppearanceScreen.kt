package io.github.uuapi.sporteditor.ui.screens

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

private fun skinName(style: ApkUiStyle): String = when (style) {
    ApkUiStyle.COUI -> "ColorOS 风格"
    ApkUiStyle.MIUIX -> "HyperOS 风格"
    ApkUiStyle.MOCHI -> "液态玻璃"
    ApkUiStyle.MATERIAL -> "原生风格"
}

private fun paletteName(option: PaletteStyleOption): String = when (option) {
    PaletteStyleOption.TONAL_SPOT -> "柔和"
    PaletteStyleOption.NEUTRAL -> "中性"
    PaletteStyleOption.VIBRANT -> "鲜明"
    PaletteStyleOption.EXPRESSIVE -> "活泼"
    PaletteStyleOption.RAINBOW -> "彩虹"
    PaletteStyleOption.FRUIT_SALAD -> "撞色"
    PaletteStyleOption.MONOCHROME -> "单色"
    PaletteStyleOption.FIDELITY -> "原色"
    PaletteStyleOption.CONTENT -> "均衡"
}

private fun specName(option: ColorSpecOption): String = when (option) {
    ColorSpecOption.SPEC_2021 -> "经典"
    ColorSpecOption.SPEC_2025 -> "新版"
}

private fun contrastName(option: ContrastOption): String = when (option) {
    ContrastOption.STANDARD -> "标准"
    ContrastOption.MEDIUM -> "中等"
    ContrastOption.HIGH -> "高"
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
                        ApkUiAvatar(name = skinName(appearance.apkUiStyle), size = 44.dp)
                        Column(Modifier.weight(1f)) {
                            RowTitle("当前外观")
                            Spacer(Modifier.height(2.dp))
                            RowSummary(skinName(appearance.apkUiStyle), small = true)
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
                            text = paletteName(appearance.paletteStyle),
                            container = MaterialTheme.colorScheme.surfaceContainerHighest,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Pill(
                            text = contrastName(appearance.contrast),
                            container = MaterialTheme.colorScheme.surfaceContainerHighest,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (frosted) {
                            Pill(
                                text = "磨砂底栏",
                                container = MaterialTheme.colorScheme.tertiaryContainer,
                                content = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }
        }

        item { SectionHeader("界面风格") }
        item {
            GroupCard {
                FolkDropdownRow(
                    title = "界面风格",
                    value = skinName(appearance.apkUiStyle),
                    icon = R.drawable.ic_palette,
                    options = skins.map { skinName(it) },
                    selectedIndex = selectedSkinIndex,
                    onSelect = { onAppearanceChange(appearance.copy(apkUiStyle = skins[it])) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "深浅色",
                    value = stringResource(appearance.colorMode.labelRes),
                    summary = if (appearance.colorMode.monet) "从壁纸取色" else "手动指定深浅色",
                    icon = R.drawable.ic_brightness,
                    options = ColorMode.entries.map { stringResource(it.labelRes) },
                    selectedIndex = appearance.colorMode.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(colorMode = ColorMode.entries[it])) },
                )
            }
        }

        item { SectionHeader("主色") }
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

        item { SectionHeader("色彩") }
        item {
            GroupCard {
                FolkDropdownRow(
                    title = "色彩风格",
                    value = paletteName(appearance.paletteStyle),
                    summary = appearance.paletteStyle.description,
                    icon = R.drawable.ic_palette,
                    options = PaletteStyleOption.entries.map { paletteName(it) },
                    selectedIndex = appearance.paletteStyle.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(paletteStyle = PaletteStyleOption.entries[it])) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "配色规范",
                    value = specName(appearance.colorSpec),
                    summary = if (appearance.colorSpec == ColorSpecOption.SPEC_2025 && !appearance.paletteStyle.supportsSpec2025) {
                        "当前色彩风格不支持新版，会自动回退到经典"
                    } else {
                        null
                    },
                    options = ColorSpecOption.entries.map { specName(it) },
                    selectedIndex = appearance.colorSpec.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(colorSpec = ColorSpecOption.entries[it])) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "对比度",
                    value = contrastName(appearance.contrast),
                    options = ContrastOption.entries.map { contrastName(it) },
                    selectedIndex = appearance.contrast.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(contrast = ContrastOption.entries[it])) },
                )
            }
        }

        item { SectionHeader("底栏") }
        item {
            GroupCard {
                SettingsSwitchRow(
                    icon = R.drawable.ic_dashboard,
                    title = "磨砂底栏",
                    summary = "开启后底栏使用实时模糊（Android 13+）",
                    checked = frosted,
                    onChange = onFrostedChange,
                )
            }
        }

        item { SectionHeader("关于") }
        item {
            GroupCard {
                SettingsActionRow(
                    icon = R.drawable.ic_level_info,
                    title = "关于运动修改器",
                    summary = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · 版本与开源许可",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = onOpenAbout,
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
