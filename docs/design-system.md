# 设计体系：COUI · Miuix 双皮肤

界面层从 [uuapi/uikit](https://github.com/uuapi/uikit) 0.5.3 中取用 **COUI** 与 **Miuix** 两套原生
Jetpack Compose 组件库及其主题管线，只保留这两个皮肤入口；Mochi / Material 皮肤在本项目中不提供。

## 1. 依赖关系

```text
app
 └─ com.github.uuapi:uikit:0.5.3        (GPL-3.0)
      ├─ api io.github.itoseo:coui-material3:17.0.1   (MPL-2.0)  ← COUI 原生组件
      ├─ api io.github.itoseo:coui-icons:17.0.1       (MPL-2.0)
      ├─ api top.yukonga.miuix.kmp:miuix-ui:0.9.4     (Apache-2.0) ← Miuix 原生组件
      ├─ api top.yukonga.miuix.kmp:miuix-preference:0.9.4
      ├─ api top.yukonga.miuix.kmp:miuix-icons:0.9.4
      ├─ api com.materialkolor:material-kolor:5.0.1   (Apache-2.0) ← 配色引擎
      └─ api io.github.fletchmckee.liquid:liquid-android:1.1.1 (Apache-2.0) ← 玻璃底栏模糊
```

`app/build.gradle` 同时显式声明三个 COUI 与三个 Miuix 坐标，表明直接依赖关系；版本必须与 uikit 0.5.3
内部使用的版本一致，避免 Gradle 解析到不同版本。

## 2. 初始化与主题

- `SportEditorApp.onCreate()` 调用 `UiKit.initialize()`（内部调用 `Coui.initialize(defaultStyle = CouiMaterial3Style())`，幂等）。
- `MainActivity` 根内容包裹 `UiKitTheme(appearance = appearance)`：
  - `COUI`：`MaterialTheme` + `LocalCouiDarkTheme = dark`，由 uikit 的控件桥接层调用真实 `Coui*` 组件；
  - `MIUIX`：`MaterialTheme` + `MiuixTheme(colors = rememberAppColorScheme(appearance, dark).toMiuixColors(dark))`。
- `Dark` 判定：`ColorMode.followsSystem` 取系统值，否则取 `forcedDark`（`DARK` / `DARK_AMOLED` / `MONET_DARK` 为 true）。
- 状态栏 / 导航栏图标明暗由 `WindowCompat.getInsetsController` 跟随 `LocalAppDark` 同步。

## 3. 外观模型

`AppearanceSettings`（uikit `theme/Appearance.kt`）：

| 字段 | 类型 | 本项目的可选范围 |
| --- | --- | --- |
| `uiStyle` | `UiStyle` | `COUI`、`MIUIX`（`AppearancePrefs.supportedSkins`） |
| `colorMode` | `ColorMode` | `SYSTEM` / `LIGHT` / `DARK` / `MONET_SYSTEM` / `MONET_LIGHT` / `MONET_DARK` / `DARK_AMOLED` |
| `keyColor` | `Int` | `KeyColors.all` 15 个种子色 |
| `paletteStyle` | `PaletteStyleOption` | TonalSpot / Neutral / Vibrant / Expressive / Rainbow / FruitSalad / Monochrome / Fidelity / Content |
| `colorSpec` | `ColorSpecOption` | SPEC_2021 / SPEC_2025（非 TonalSpot/Neutral/Vibrant/Expressive 自动回退 2021） |
| `contrast` | `ContrastOption` | STANDARD / MEDIUM / HIGH |

持久化键（`AppearancePrefs`，`SharedPreferences("sporteditor_appearance")`）：
`uiStyle`、`colorMode`、`keyColor`、`paletteStyle`、`colorSpec`、`contrast`、`frosted`、`guideSeen`。

## 4. 组件映射

| 界面元素 | 使用的高层 API | COUI 皮肤 | MIUIX 皮肤 |
| --- | --- | --- | --- |
| 页面标题 | `TopBarTitle` | 度量排版 + 状态色 | 同左，字体/颜色来自 Miuix 主题映射 |
| 分组卡片 | `GroupCard` + `RowDivider` | `CouiPageDefaults.shape` 凝光表面 | 真实 `MiuixCard` |
| 开关行 | `SettingsSwitchRow` → `StyleSwitch` | `CouiSwitch` | `MiuixSwitch` |
| 动作行 | `SettingsActionRow` → `ListRow` | `CouiItem` | `MiuixBasicComponent` |
| 下拉行 | `FolkDropdownRow` | 真实 `CouiMenu` 弹出菜单 | 真实 `WindowDropdownPreference` |
| 操作按钮 | `StyleButton` | `CouiButton`（Primary / Secondary） | `MiuixButton` |
| 状态标签 | `StatusTag` / `Pill` | 语义色由 `StatusLevel` 决定 | 同左 |
| 波线图 | `WaveChart` | 主题 `primary` 渐变 | 同左 |
| 悬浮底栏 | `FloatingCapsuleBar` | 72dp 胶囊 + 滑动指示器 | 同左；`frosted = true` 叠加 Liquid 模糊 |
| 引导页 | `FirstRunGuide` | 真实 COUI `Dialog` + 操作行 | 真实 Miuix `WindowDialog` |

本项目自有的两个控件保持皮肤无关：

- `StepperRow`（`ui/components/Controls.kt`）：`−` / 数值 / `+`，按钮为 40dp 圆形 tonal 表面，使用 `folkPressScale` 按压缩放。
- `StatTile`：概览页指标瓦片，使用 `surfaceContainerHigh` 与 `MaterialTheme.shapes.large`。

## 5. 页面结构

```text
SportEditorRoot
├─ AnimatedContent(tab)
│   ├─ 0 OverviewScreen    TopBarTitle → HeroCard → 4×StatTile → 默认策略 GroupCard
│   │                      → 默认数值 GroupCard（3×StepperRow）→ 策略分布 WaveChart → NoteText
│   ├─ 1 AppsScreen        列表：搜索 OutlinedTextField → 每个策略 SectionHeader + GroupCard(SettingsActionRow…)
│   │                      详情：BackHandler → Pill/StatusTag → 参数 GroupCard → 保存/恢复按钮 → 策略说明
│   └─ 2 AppearanceScreen  皮肤/配色 → 主色种子 FlowRow → 调色板 → 玻璃底栏 → 关于（项目主页/组件来源/版本）
├─ FloatingCapsuleBar      三枚 FloatingNavItem：概览 / 应用 / 外观
└─ FirstRunGuide           首次启动展示三页引导
```

底部内容统一由 `LocalBottomContentInset = 92.dp` 让出悬浮底栏空间；`rememberBottomBarVisibility`
挂到根 `nestedScroll`，上滑隐藏、下滑或切换页签时恢复。

## 6. 与 uikit sample 的差异

1. 只暴露 `COUI` / `MIUIX` 两个皮肤；`AppearancePrefs.load` 对其它值回退 `COUI`。
2. 新增业务页面（概览 / 应用 / 应用详情），不使用 `ActionBottomSheet` 示例。
3. 顶栏与页面文案全部中文；主色种子、配色模式等下拉项直接复用 uikit 的 `labelRes` / `descriptionRes`。
