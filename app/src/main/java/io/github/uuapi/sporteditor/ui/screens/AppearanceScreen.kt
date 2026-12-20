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
import com.uuapi.apkuikit.NoteText
import com.uuapi.apkuikit.PageColumn
import com.uuapi.apkuikit.Pill
import com.uuapi.apkuikit.RowDivider
import com.uuapi.apkuikit.RowSummary
import com.uuapi.apkuikit.RowTitle
import com.uuapi.apkuikit.SectionHeader
import com.uuapi.apkuikit.SettingsActionRow
import com.uuapi.apkuikit.SettingsSwitchRow
import com.uuapi.apkuikit.motion.MovingBorderBox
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
        // Live summary card framed by apkuikit's animated MovingBorderBox.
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
                        ApkUiAvatar(name = appearance.apkUiStyle.label, size = 44.dp)
                        Column(Modifier.weight(1f)) {
                            RowTitle("当前外观 · ${appearance.apkUiStyle.label}")
                            Spacer(Modifier.height(2.dp))
                            RowSummary(appearance.apkUiStyle.description, small = true)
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
                            text = appearance.paletteStyle.label,
                            container = MaterialTheme.colorScheme.surfaceContainerHighest,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Pill(
                            text = stringResource(appearance.contrast.labelRes),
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

        item { SectionHeader("皮肤与配色") }
        item {
            GroupCard {
                FolkDropdownRow(
                    title = "皮肤",
                    value = appearance.apkUiStyle.label,
                    summary = appearance.apkUiStyle.description,
                    icon = R.drawable.ic_palette,
                    options = skins.map { it.label },
                    selectedIndex = selectedSkinIndex,
                    onSelect = { onAppearanceChange(appearance.copy(apkUiStyle = skins[it])) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "配色模式",
                    value = stringResource(appearance.colorMode.labelRes),
                    summary = if (appearance.colorMode.monet) {
                        "从系统壁纸取色" + if (appearance.colorMode.followsSystem) "并跟随系统深浅色" else ""
                    } else {
                        "用主色种子生成整套配色"
                    },
                    icon = R.drawable.ic_brightness,
                    options = ColorMode.entries.map { stringResource(it.labelRes) },
                    selectedIndex = appearance.colorMode.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(colorMode = ColorMode.entries[it])) },
                )
            }
        }

        item { SectionHeader("主色种子") }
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

        item { SectionHeader("调色板") }
        item {
            GroupCard {
                FolkDropdownRow(
                    title = "调色板样式",
                    value = appearance.paletteStyle.label,
                    summary = stringResource(appearance.paletteStyle.descriptionRes),
                    icon = R.drawable.ic_palette,
                    options = PaletteStyleOption.entries.map { it.label },
                    selectedIndex = appearance.paletteStyle.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(paletteStyle = PaletteStyleOption.entries[it])) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "颜色规格",
                    value = stringResource(appearance.colorSpec.labelRes),
                    summary = if (appearance.colorSpec == ColorSpecOption.SPEC_2025 && !appearance.paletteStyle.supportsSpec2025) {
                        "M3e 2025 仅支持 TonalSpot / Neutral / Vibrant / Expressive；当前样式会自动回退到 MD3 2021"
                    } else {
                        stringResource(appearance.colorSpec.descriptionRes)
                    },
                    options = ColorSpecOption.entries.map { stringResource(it.labelRes) },
                    selectedIndex = appearance.colorSpec.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(colorSpec = ColorSpecOption.entries[it])) },
                )
                RowDivider()
                FolkDropdownRow(
                    title = "对比度",
                    value = stringResource(appearance.contrast.labelRes),
                    summary = "对比度越高，文字与控件的明暗差越大",
                    options = ContrastOption.entries.map { stringResource(it.labelRes) },
                    selectedIndex = appearance.contrast.ordinal,
                    onSelect = { onAppearanceChange(appearance.copy(contrast = ContrastOption.entries[it])) },
                )
            }
        }

        item { SectionHeader("悬浮底栏") }
        item {
            GroupCard {
                SettingsSwitchRow(
                    icon = R.drawable.ic_dashboard,
                    title = "磨砂玻璃底栏",
                    summary = "默认是干净实底胶囊；开启后叠加玻璃 / Liquid 实时模糊（Android 13+）",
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
                    summary = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · 源码来源、组件致谢与许可",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = onOpenAbout,
                )
            }
        }
        item {
            NoteText("四套皮肤都接入 apkuikit 的真实组件库；切换皮肤只改变组件体系与配色，不会丢失当前页签、弹层与滚动位置。")
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
