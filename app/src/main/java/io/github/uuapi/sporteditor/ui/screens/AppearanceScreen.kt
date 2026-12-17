package io.github.uuapi.sporteditor.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.uuapi.uikit.FolkDropdownRow
import com.uuapi.uikit.GroupCard
import com.uuapi.uikit.KeyColorSwatch
import com.uuapi.uikit.NoteText
import com.uuapi.uikit.PageColumn
import com.uuapi.uikit.RowDivider
import com.uuapi.uikit.SectionHeader
import com.uuapi.uikit.SettingsActionRow
import com.uuapi.uikit.SettingsSwitchRow
import com.uuapi.uikit.TopBarTitle
import com.uuapi.uikit.theme.AppearanceSettings
import com.uuapi.uikit.theme.ColorMode
import com.uuapi.uikit.theme.ColorSpecOption
import com.uuapi.uikit.theme.ContrastOption
import com.uuapi.uikit.theme.KeyColors
import com.uuapi.uikit.theme.PaletteStyleOption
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
) {
    val context = LocalContext.current
    val skins = AppearancePrefs.supportedSkins
    val selectedSkinIndex = skins.indexOf(appearance.uiStyle).coerceAtLeast(0)

    PageColumn(Modifier.fillMaxSize()) {
        item {
            androidx.compose.foundation.layout.Column(
                Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp),
            ) {
                TopBarTitle("外观", "COUI · Miuix 双皮肤 · 配色管线")
            }
        }

        item { SectionHeader("皮肤与配色") }
        item {
            GroupCard {
                FolkDropdownRow(
                    title = "皮肤",
                    value = appearance.uiStyle.label,
                    summary = appearance.uiStyle.description,
                    icon = R.drawable.ic_palette,
                    options = skins.map { it.label },
                    selectedIndex = selectedSkinIndex,
                    onSelect = { onAppearanceChange(appearance.copy(uiStyle = skins[it])) },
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
                    icon = R.drawable.ic_open_in_new,
                    title = "项目主页",
                    summary = "github.com/uuapi/sporteditor",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = { openUrl(context, "https://github.com/uuapi/sporteditor") },
                )
                RowDivider()
                SettingsActionRow(
                    icon = R.drawable.ic_nav_apps,
                    title = "源码来源",
                    summary = "YiuChoi/SportEditor · 原作者 蔡小木（2016）",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = { openUrl(context, "https://github.com/YiuChoi/SportEditor") },
                )
                RowDivider()
                SettingsActionRow(
                    icon = R.drawable.ic_code,
                    title = "组件来源",
                    summary = "COUI-Kit 17.0.1 · Miuix 0.9.4 · uikit 0.5.3",
                    trailingIcon = R.drawable.ic_chevron_right,
                    onClick = { openUrl(context, "https://github.com/uuapi/uikit") },
                )
                RowDivider()
                SettingsActionRow(
                    icon = R.drawable.ic_level_info,
                    title = "版本与许可",
                    summary = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · GPL-3.0",
                    trailingIcon = null,
                    onClick = {
                        Toast.makeText(
                            context,
                            "运动修改器 v${BuildConfig.VERSION_NAME} · GPL-3.0",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                )
            }
        }
        item {
            NoteText("皮肤切换只改变组件体系与配色，不会丢失当前页签、弹层与滚动位置。")
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "没有可用的浏览器", Toast.LENGTH_SHORT).show()
    }
}
