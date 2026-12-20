# 设计体系：apkuikit 0.11.0 · 四套组件皮肤

界面层基于 [uuapi/apkuikit](https://github.com/uuapi/apkuikit) 0.11.0（v1.4.0 起，取代
`uuapi/uikit` 0.5.3）：同一套 `AppearanceSettings` + MaterialKolor 配色管线之下提供
**COUI（ColorOS）**、**MIUIX（HyperOS）**、**Mochi（iOS 26 液态玻璃）**、**Material 3**
四套真实组件皮肤，四套皮肤全部在本项目中开放。

## 1. 依赖关系

```text
app
 └─ com.github.uuapi:apkuikit:0.11.0              (GPL-3.0)
      ├─ api androidx.compose.material3:1.5.0 / foundation / ui   (Apache-2.0)
      ├─ api io.github.itoseo:coui-material3:17.0.1 (MPL-2.0)   ← COUI 原生组件
      ├─ api io.github.itoseo:coui-icons:17.0.1     (MPL-2.0)
      ├─ api top.yukonga.miuix.kmp:miuix-ui:0.9.4   (Apache-2.0) ← Miuix 原生组件
      ├─ api top.yukonga.miuix.kmp:miuix-preference:0.9.4
      ├─ api top.yukonga.miuix.kmp:miuix-icons:0.9.4
      ├─ api io.github.feice11:mochi-compose:0.5.0  (Apache-2.0) ← Mochi iOS 液态玻璃
      ├─ api io.github.feice11:mochi-ios:0.5.0
      ├─ api io.github.feice11:mochi-icons:0.5.0
      ├─ api com.materialkolor:material-kolor:5.0.1 (Apache-2.0) ← 配色引擎
      └─ api io.github.fletchmckee.liquid:liquid-android:1.1.1 (Apache-2.0) ← 玻璃底栏模糊
```

`app/build.gradle` 只声明 `com.github.uuapi:apkuikit:0.11.0` 一个 UI 依赖：四种原生库由 apkuikit
以 `api` 传递暴露，版本由其统一管理；不再像 1.0.x–1.3.x 那样重复声明 COUI / Miuix 坐标。

`settings.gradle` 中：

- `maven { url = "https://jitpack.io"; content { includeGroup("com.github.uuapi") } }` 解析 apkuikit；
- 腾讯云 Central 镜像仅对 `io.github.feice11` 生效，避免 JitPack 的 Central 镜像滞后于 Mochi 0.5.0。

## 2. 初始化与主题

- `SportEditorApp.onCreate()` 调用 `ApkUiKit.initialize()`（内部完成 COUI-Kit 全局初始化，幂等）。
- `MainActivity` 根内容包裹 `ApkUiKitTheme(appearance = appearance)`，按 `apkUiStyle` 切换 Provider：
  - `COUI`：`MaterialTheme` + `LocalCouiDarkTheme = dark`，桥接层调用真实 `Coui*` 组件；
  - `MIUIX`：`MaterialTheme` + `MiuixTheme(colors = rememberAppColorScheme(appearance, dark).toMiuixColors(dark))`；
  - `MOCHI`：`MaterialTheme` + `MochiTheme(colors, iosMaterials(glass = true, blur = true))`；
  - `MATERIAL`：原生 Material 3 组件。
- 四种 Provider 之间通过 `movableContentOf` 搬迁同一棵内容树，切换皮肤时页签、弹层、滚动位置与
  `rememberSaveable` 状态全部保留。
- `Dark` 判定：`ColorMode.followsSystem` 取系统值，否则取 `forcedDark`（`DARK` / `DARK_AMOLED` / `MONET_DARK`）。
- 状态栏 / 导航栏图标明暗由 `WindowCompat.getInsetsController` 跟随 `LocalAppDark` 同步。

## 3. 外观模型

`AppearanceSettings`（apkuikit `theme/Appearance.kt`）：

| 字段 | 类型 | 本项目的可选范围 |
| --- | --- | --- |
| `apkUiStyle` | `ApkUiStyle` | `COUI`、`MIUIX`、`MOCHI`、`MATERIAL`（`AppearancePrefs.supportedSkins = ApkUiStyle.entries`） |
| `colorMode` | `ColorMode` | `SYSTEM` / `LIGHT` / `DARK` / `MONET_SYSTEM` / `MONET_LIGHT` / `MONET_DARK` / `DARK_AMOLED` |
| `keyColor` | `Int` | `KeyColors.all` 15 个种子色 |
| `paletteStyle` | `PaletteStyleOption` | TonalSpot / Neutral / Vibrant / Expressive / Rainbow / FruitSalad / Monochrome / Fidelity / Content |
| `colorSpec` | `ColorSpecOption` | SPEC_2021 / SPEC_2025（非 TonalSpot/Neutral/Vibrant/Expressive 自动回退 2021） |
| `contrast` | `ContrastOption` | STANDARD / MEDIUM / HIGH |

持久化（`AppearancePrefs`，`SharedPreferences("sporteditor_appearance")`）：

- 新键：`apkUiStyle`、`colorMode`、`keyColor`、`paletteStyle`、`colorSpec`、`contrast`、`frosted`、`guideSeen`；
- 兼容旧键 `uiStyle`（读取时回退），保存时写入 `apkUiStyle` 并移除 `uiStyle`；
- `ApkUiStyle.from` 对未知值回退 `COUI`，旧值 `nothing` 映射到 `MOCHI`。

## 4. apkuikit 素材采用总览

### 4.1 外壳、导航与反馈

| 位置 | 采用的 apkuikit 素材 |
| --- | --- |
| 根外壳 | `ApkUiScaffold`：统一标题 / 副标题 / 返回导航 / 右上角动作 / `bottomBar` 插槽与 900dp 限宽居中内容；标题随「概览 / 应用列表 / 应用详情 / 外观 / 关于」切换 |
| 底部导航 | `FloatingCapsuleBar` + `FloatingNavItem`（「应用」项带 `badge = 生效中数量`）；`rememberBottomBarVisibility` 上滑隐藏、切页重置；`frosted` 叠加 Liquid 模糊 |
| 应用内提示 | `ToastHost` + `rememberToastHostState()`，经 `LocalToastHost` 注入所有页面，替换全部系统 `android.widget.Toast`（宽度限制 900dp，位于悬浮底栏上方） |
| 首次引导 | `FirstRunGuide` + `GuideStep`（三页，介绍 31 个目标、四类策略与 apkuikit 四套皮肤） |
| 顶部快捷动作 | 概览页「默认启用」开关：`StyleIcon` + `IconButton`，点击后写远程偏好并弹出 `ToastHost` 提示 |

### 4.2 概览页

| 区块 | 采用的 apkuikit 素材 |
| --- | --- |
| 整页 | `ApkUiPullRefresh`：下拉重新推送本地配置到远程偏好（`SettingsRepository.pushAll`） |
| 连接主卡 | `ClickSparkBox` → `SpotlightCard`（触点聚光 + 渐变描边）→ `AuroraBackground`（主题色极光）+ `ApkUiAvatar` + `GradientText` 标题 + `ShimmerText` 副标题 + `StatusTag` / `Pill` |
| 快捷入口 | `SettingsCategoryGrid` + `SettingsCategoryEntry`（目标应用 / 外观皮肤 / 配置工具 / 健康同步） |
| 指标 | `WindowWidthClass` 自适应：宽屏（≥840dp）四列一行、窄屏 2×2；`StatTile` 使用 `styleSurface` + `styleShapeLg` + **`AnimatedNumber`** 滚动计数 |
| 默认策略 / 数值 | `GroupCard` + `SettingsSwitchRow` / `FolkDropdownRow`；`StepperRow` → `StyleStepper`；`SliderRow` → **`StyleSlider`**（每日抖动 / 截止时间，松手才写入偏好） |
| 工具入口 | `ActionBottomSheet` + `SheetAction`：发布 Settings.Secure / 复制配置 JSON / 导入配置 JSON / 同步 Health Connect / 读取目标状态 / 复制模块日志 |
| 导入确认 | `ConfirmDialog(destructive = true)`：确认后用剪贴板 JSON 整体覆盖并同步 |
| 诊断 | `ApkUiState` + `AsyncContent` + `SkeletonList`（读取中显示骨架）→ `ApkUiNotice`（可关闭的 INFO 通知）；未连接 LSPosed 时 `ApkUiNotice(WARNING)` |
| 分布统计 | `SegmentedTabs`（按 Hook 策略 / 按启用状态）→ `DotGridBackground` 点阵动效框住 `WaveChart` → `Pill` 图例/计数 |

### 4.3 应用页（自适应列表 / 详情）

| 区块 | 采用的 apkuikit 素材 |
| --- | --- |
| 布局 | **`ListDetailTemplate`** + `ListDetailEntry`：宽屏（≥840dp）左 340dp 列表 + 右详情双栏；窄屏列表↔详情切换并自带「返回列表」与返回手势 |
| 搜索与筛选 | `StyleSearchField`（胶囊搜索、IME 搜索、清除按钮）+ `StyleFilterChipRow`（全部 / 4 类策略单选） |
| 详情头部 | `FlowRow` + `Pill` + `StatusTag`（策略、是否自定义、启用状态） |
| 参数编辑 | `SettingsSwitchRow` / `FolkDropdownRow`；`StepperRow` → `StyleStepper`（m / max / 每日预算）；`SliderRow` → `StyleSlider`（每日抖动 / 步频上限 / 截止时间） |
| 保存与恢复 | 保存按钮包在 `ClickSparkBox` 中；「恢复默认」打开 `ConfirmDialog(destructive = true)`，确认后清除覆盖 |

### 4.4 外观页与关于页

| 区块 | 采用的 apkuikit 素材 |
| --- | --- |
| 当前外观预览 | `MovingBorderBox` 流动渐变描边 + `ApkUiAvatar` + `RowTitle` / `RowSummary` + `FlowRow(Pill)` |
| 皮肤 / 配色 / 调色板 | `FolkDropdownRow`（四皮肤）、`KeyColorSwatch`（15 主色种子）、`SettingsSwitchRow` 磨砂底栏 |
| 关于入口 | `SettingsActionRow` → 根状态切换到关于页 |
| 关于页 | **`AboutTemplate`** + `AboutLink`（应用图标头像、名称、版本、描述、项目主页 / 源码来源 / 组件库 apkuikit）；「开源许可」弹出 `ConfirmDialog` 列出组件许可 |

### 4.5 四套皮肤下的底层实现

| 高层 API | COUI | MIUIX | MOCHI | MATERIAL |
| --- | --- | --- | --- | --- |
| `GroupCard` / `RowDivider` | `CouiPageDefaults.shape` 凝光表面 | 真实 `MiuixCard` | 真实 `MochiListCard`（自动分隔线） | 自绘 M3 圆角表面 |
| `SettingsSwitchRow` / `SettingsActionRow` | `CouiSwitch` / `CouiItem` | `MiuixSwitch` / `MiuixBasicComponent` | `MochiListRow` + `MochiSwitch` | `Switch` / `ListItem` |
| `FolkDropdownRow` | 真实 `CouiMenu` | `WindowDropdownPopup` | 真实 `MochiDropdown` | `DropdownMenu` |
| `StyleButton` | `CouiButton` | `MiuixButton` | `MochiButton` | `FilledTonalButton` / `OutlinedButton` |
| `StyleSearchField` / `StyleStepper` / `StyleSlider` | `CouiTextField` / 自研步进器 / `CouiSlider` | `MiuixTextField` / `MiuixSlider` | `MochiTextField` / `MochiSlider` | 自研输入 / Material `Slider` |
| `StatusTag` / `Pill` / `ApkUiNotice` / `ToastHost` | 语义色 + 皮肤形状 | 同左 | 同左 | 同左 |
| `ActionBottomSheet` / `ConfirmDialog` / `FirstRunGuide` | 真实 COUI `BottomSheet` / `Dialog` | `WindowBottomSheet` / `WindowDialog` | `MochiSheet` / `MochiDialog` | Material Dialog |
| `ListDetailTemplate` / `AboutTemplate` | 组合 `GroupCard` / `ListRow` / `EmptyState`，皮肤自动适配 | 同左 | 同左；`MochiListCard` 分组 | 同左 |
| 动效（`AuroraBackground` / `SpotlightCard` / `ClickSparkBox` / `DotGridBackground` / `MovingBorderBox` / `GradientText` / `ShimmerText` / `AnimatedNumber`） | 纯 Compose 绘制，颜色取主题，遵循 `LocalMotionEnabled` 与系统「移除动画」 | 同左 | 同左 | 同左 |

本项目自有的两个组合控件全部委托给 apkuikit 原生输入：

- `StepperRow`（`ui/components/Controls.kt`）：`RowTitle` + `RowSummary` + `StyleStepper`。
- `SliderRow`（`ui/components/Controls.kt`）：`RowTitle` + `RowSummary` + `StyleSlider`（支持 `onValueChangeFinished`，概览页松手才落盘）。
- `StatTile`：`Modifier.styleSurface(shape = styleShapeLg(style), containerColor = surfaceContainerHigh)` + `AnimatedNumber`。

## 5. 页面结构

```text
SportEditorRoot (ApkUiKitTheme → CompositionLocalProvider(LocalToastHost, LocalBottomContentInset))
└─ Box
   ├─ ApkUiScaffold(title/subtitle/navigationIcon/actions/bottomBar)
   │   ├─ content: Box(liquefiableBackdrop + nestedScroll) → AnimatedContent(tab)
   │   │   ├─ 0 OverviewScreen   ApkUiPullRefresh → PageColumn
   │   │   │                     HeroCard(ClickSparkBox+SpotlightCard+Aurora+Avatar+GradientText+ShimmerText)
   │   │   │                     → SettingsCategoryGrid → 4×StatTile (宽屏一行 / 窄屏 2×2)
   │   │   │                     → 默认策略 GroupCard → 默认数值 GroupCard(StepperRow/SliderRow)
   │   │   │                     → 工具入口卡片 + AsyncContent 诊断结果 → 分布统计
   │   │   │                     → 已连接 NoteText / ApkUiNotice(WARNING)
   │   │   │                     [ActionBottomSheet 工具面板 + ConfirmDialog 导入确认]
   │   │   ├─ 1 AppsScreen       Column: StyleSearchField + StyleFilterChipRow（窄屏详情时隐藏）
   │   │   │                     → ListDetailTemplate（宽屏双栏 / 窄屏切换）
   │   │   │                       detail: AppDetail(PageColumn: Pill/StatusTag + 参数 GroupCard + 保存/恢复 + 策略)
   │   │   │                     [ConfirmDialog 恢复默认]
   │   │   └─ 2 AppearanceScreen / AboutScreen
   │   │                         外观：MovingBorderBox 预览 → 皮肤/配色 → 主色种子 → 调色板 → 底栏 → 关于入口
   │   │                         关于：AboutTemplate + ConfirmDialog 开源许可
   │   ├─ bottomBar: AnimatedVisibility → FloatingCapsuleBar（「应用」带生效数 badge）
   │   └─ actions: 概览页快捷切换默认启用
   └─ ToastHost（900dp 限宽，底栏上方）
   FirstRunGuide（首次启动三页引导）
```

系统返回：关于页回到外观、宽屏双栏取消选中（`BackHandler` 提升到根）；窄屏应用详情由 `ListDetailTemplate` 自行处理。

## 6. 与 apkuikit sample 的差异

1. 开放 apkuikit 全部四套皮肤；旧版持久化键 `uiStyle` 自动迁移到 `apkUiStyle`。
2. 业务页面为概览 / 应用（自适应双栏）/ 应用详情 / 外观 / 关于；复用 `ApkUiScaffold`、`ListDetailTemplate`、`AboutTemplate`，未使用登录 / 验证码 / 仪表盘 / 设置模板。
3. 反馈统一走 `ToastHost`（`LocalToastHost`）与 `ApkUiNotice`，弹层使用 `ActionBottomSheet` 与 `ConfirmDialog`。
4. 顶栏与页面文案全部中文；配色模式、调色板等下拉项复用 apkuikit 的 `labelRes` / `descriptionRes`。

## 7. v1.4.0 迁移摘要（uikit 0.5.3 → apkuikit 0.11.0 + 素材全面采用）

| 旧（v1.3.x） | 新（v1.4.0） |
| --- | --- |
| `com.github.uuapi:uikit:0.5.3` + 6 个显式原生坐标 | `com.github.uuapi:apkuikit:0.11.0`（COUI / Miuix / Mochi 全部传递） |
| `com.uuapi.uikit.*` / `UiKit*` / `UiStyle` / `LocalUiStyle` | `com.uuapi.apkuikit.*` / `ApkUiKit*` / `ApkUiStyle` / `LocalApkUiStyle` |
| `AppearanceSettings.uiStyle` | `AppearanceSettings.apkUiStyle` |
| 仅 `COUI` / `MIUIX` | `COUI` / `MIUIX` / `MOCHI` / `MATERIAL` |
| 各页自绘 `TopBarTitle` + 根 `Box` 手写导航 | `ApkUiScaffold` 统一标题 / 返回 / 动作 / 底栏 / 900dp 限宽 |
| 应用页手写列表 / 详情切换 | `ListDetailTemplate` 自适应双栏 |
| 关于行内嵌在外观页 | 独立 `AboutTemplate` 页面 |
| 配置 / 健康 / 诊断 3 张卡片共 6 行 | `ActionBottomSheet` 工具面板 + `AsyncContent` 诊断骨架与通知 |
| 自绘搜索框 / 步进器 / 系统 Toast / 纯 `Text` 指标 | `StyleSearchField` / `StyleStepper` + `StyleSlider` / `ToastHost` / `AnimatedNumber` + `styleSurface` |
| 静态主卡 / 静态图表 | `ClickSparkBox` + `SpotlightCard` + `AuroraBackground` + `GradientText` + `ShimmerText`；`MovingBorderBox`；`SegmentedTabs` + `DotGridBackground` + `WaveChart` |
| 二选一确认靠直接执行 | `ConfirmDialog`（导入覆盖、恢复默认、开源许可） |
