# Changelog

本文件遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 格式，版本号遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。

## [v1.4.3] — 功能缺陷修复

版本 1.4.2(9) → 1.4.3(10)。修复固定值模式、虚拟传感器、配置同步、Health Connect 与诊断 / 计步边界问题。

### 修复
- **固定值模式（`StepMode.REPLACE`）**：全新状态不再把硬件计数值当作已上报值，`dayStartReported / lastReported` 从 0 起算；真实计数器已大于 `m` 时仍上报固定 `m`，已有更高上报值时依旧保持单调不回退。
- **虚拟传感器 + REWRITE**：`REWRITE` 下绑定到 mock Sensor 的监听器也由 `StepDelivery` 合成流驱动（步数 + IMU / 气压）；真实传感器监听器仍走原地改写，`REPLACE` 行为不变。`VirtualSensorProvider` 的 mock 缓存不再写入 null，避免 `ConcurrentHashMap` 空指针。
- **配置同步串行化**：`SettingsRepository` 的全部远端偏好写入改到单并发 IO 队列；服务绑定后的全量回放与后续编辑按顺序执行，快照在队列任务内读取，旧快照不会再覆盖新编辑；`pushAll()` 改为挂起函数并等待队列。
- **Health Connect 写入安全**：删除旧记录失败时中止并保留 record id；删除后插入失败会按最近一次成功计划恢复，避免丢数据；新增计划编解码单元测试。
- **诊断超时**：`su` 命令 8 秒超时后强制结束进程，输出由后台线程 drain，root 授权卡死时不再让界面永久停留在骨架屏。
- **状态写入节流**：`DailyStateStore` 按 2 秒间隔合并写入并安排尾部落盘，首次写入与跨天立即落盘，降低每步触发的 SharedPreferences 写入。
- **计步边界**：`STEP_DETECTOR` 首个事件从零基线参与变换（倍率生效）；counter 静默期间 detector 已计入的步数会在 counter 恢复时从硬件增量中扣除，避免重复计步。

### 质量
- JVM 单测 54 → 60 项（新增固定值模式、仓库远端回放、健康计划编解码回归测试）。
- Android lint 0 error / 0 warning；Release APK 约 5.71 MB。

## [v1.4.2] — 文案资源化与结构、构建优化

版本 1.4.1(8) → 1.4.2(9)。集中管理全部界面文案，消除重复表单与主线程同步，补测试并清零 lint。

### 变更
- **文案集中**：新增 180+ 条字符串资源（`strings.xml`），导航、引导、参数说明、工具、弹窗、通知、外观、关于与快捷磁贴全部改用 `stringResource` / `LocalResources`；删除代码内硬编码中文与未使用枚举标签。
- **去除技术术语**：工具面板改为「复制配置 / 导入配置 / 同步到 Health Connect / 复制模块日志 / 备份到系统设置 / 读取目标状态」，root 操作仅在描述中标注；概览底注、诊断标题与提示改为面向功能的表达。
- **公共表单**：新增 `GroupCardScope.StepConfigEditor`，概览默认参数与应用详情共用同一套步数模式、接管、模拟、基数额度、抖动、步频、跨天与截止时间行，滑杆松手提交。
- **概览页拆分**：`OverviewScreen` 由 718 行降至约 400 行，仅保留布局；刷新 / 工具 / 导入导出 / 备份 / 诊断移入 `OverviewController`，Health Connect 权限与写入移入 `rememberHealthSync`。
- **仓库同步**：`SettingsRepository.attachService` 改为后台线程回放配置，避免主线程推送 31 个目标远程偏好；`clearOverride` 同步写入 `pref_sync_time`；新增可注入 `SharedPreferences` 的测试构造器。
- **构建与质量**：开启 `shrinkResources`（Release 约 6.14 MB → 5.69 MB）；SharedPreferences / Uri 改用 core-ktx 扩展，反射告警精确抑制，Android lint 0 error / 0 warning。
- **测试**：新增 `ConfigJsonAndCodecTest`、`SettingsRepositoryTest`、`DiagnosticsParseTest` 与内存 `FakeSharedPreferences`，JVM 单测由 40 项增至 54 项。

## [v1.4.1] — 精简界面文案

版本 1.4.0(7) → 1.4.1(8)。移除与软件功能无关的说明性文案，统一为简短的电源式描述。

### 变更
- 首次引导由 3 步减为 2 步（启用说明、配置步数），删除「四套组件皮肤」引导页。
- 标题栏副标题、概览 Hero 卡、快捷入口与页面底注去掉组件库 / 皮肤名称与版本号，只保留连接状态和操作提示；概览统计区更名为「应用概况」。
- 外观页改称「界面风格 / 深浅色 / 色彩 / 底栏」，风格、色彩、配色规范与对比度改用中文短标签，移除皮肤说明与底部技术备注。
- 关于页删除组件库链接与长描述，开源许可弹窗压缩为一句话；应用描述、Xposed 模块描述同步精简。

## [v1.4.0] — 基于 uuapi/apkuikit 0.11.0 全面重构设置界面

版本 1.3.1(6) → 1.4.0(7)。依据 [uuapi/apkuikit](https://github.com/uuapi/apkuikit)（0.11.0，2026-12-21 全量重命名版）重构 UI 栈，并把库中的模板、外壳、输入、反馈与动效素材真正接入业务页面。

### 依赖与主题
- **依赖迁移**：`com.github.uuapi:uikit:0.5.3` → `com.github.uuapi:apkuikit:0.11.0`；移除 6 个显式 COUI / Miuix 坐标（由 apkuikit 以 `api` 统一传递，新增 Mochi Compose 0.5.0、mochi-ios、mochi-icons）；包名 `com.uuapi.uikit` → `com.uuapi.apkuikit`，符号 `UiKit` → `ApkUiKit`、`UiKitTheme` → `ApkUiKitTheme`、`UiStyle` → `ApkUiStyle`、`LocalUiStyle` → `LocalApkUiStyle`、`AppearanceSettings.uiStyle` → `apkUiStyle`。
- **四套皮肤全部开放**：`AppearancePrefs.supportedSkins = ApkUiStyle.entries`（COUI / MIUIX / Mochi / Material）；持久化键改为 `apkUiStyle` 并兼容旧 `uiStyle`（含旧值 `nothing` → Mochi）。

### 外壳与导航
- 根布局改用 **`ApkUiScaffold`**：统一标题 / 副标题 / 返回导航 / 右上角动作 / `bottomBar` 插槽与 900dp 限宽居中；标题随「概览 / 应用列表 / 应用详情 / 外观 / 关于」动态切换；宽屏双栏与关于页的返回由根 `BackHandler` 兜底。
- 概览页右上角新增「默认启用」快捷开关（`StyleIcon` + `IconButton`，写远程偏好并 `ToastHost` 提示）。
- `FloatingCapsuleBar` 的「应用」项接入 `badge = 生效中数量`；`toast` 经 `LocalToastHost` 注入，`ToastHost` 限制 900dp 宽并置于悬浮底栏与系统导航栏之上。
- `PageColumn` 统一使用 scaffold 计算出的底部内边距（系统导航栏 inset + 悬浮底栏让位 116dp）。

### 概览页
- 整页包在 **`ApkUiPullRefresh`** 中：下拉重新推送本地配置到远程偏好（`SettingsRepository.pushAll`）并提示。
- **`HeroCard`**：`ClickSparkBox` → `SpotlightCard`（触点聚光 + 渐变描边）→ `AuroraBackground`（主题色极光）+ `ApkUiAvatar` + `GradientText` 标题 + `ShimmerText` 副标题 + `StatusTag` / `Pill`。
- **快捷入口**：`SettingsCategoryGrid`（目标应用 / 外观皮肤 / 配置工具 / 健康同步），`SettingsCategoryEntry` 直接跳转页签或打开工具面板 / 启动健康同步。
- **指标**：`WindowWidthClass` 自适应（≥840dp 四列一行，否则 2×2）；`StatTile` 改为 `styleSurface` + `styleShapeLg` + **`AnimatedNumber`** 滚动计数。
- **默认数值**：`StepperRow` → `StyleStepper`（m / 每日预算）；新增 `SliderRow`（`RowTitle` + `RowSummary` + **`StyleSlider`**）用于每日抖动 / 截止时间，松手才写入偏好。
- **工具面板**：`ActionBottomSheet` + `SheetAction` 合并原「配置通道 / 健康出口 / 诊断」6 个操作（发布 Settings.Secure、复制 / 导入配置 JSON、同步 Health Connect、读取目标状态、复制模块日志）；「导入配置 JSON」改用 **`ConfirmDialog(destructive)`** 二次确认。
- **诊断**：`ApkUiState` + **`AsyncContent`** + `SkeletonList`（读取中骨架）→ `ApkUiNotice`（可关闭 INFO）；未连接 LSPosed 显示 `ApkUiNotice(WARNING)`。
- **分布统计**：`SegmentedTabs`（按 Hook 策略 / 按启用状态）+ `DotGridBackground` 点阵动效框住 `WaveChart` + `Pill` 图例/计数。

### 应用页（自适应列表 / 详情）
- 列表与详情改用 **`ListDetailTemplate`** + `ListDetailEntry`：宽屏（≥840dp）左 340dp 列表 + 右详情双栏，窄屏列表↔详情切换并自带「返回列表」；选中项提升到根以驱动 scaffold 标题 / 返回箭头。
- 搜索改为 `StyleSearchField`（胶囊搜索、IME 搜索、清除按钮）；新增 **`StyleFilterChipRow`** 单选策略筛选（全部 / 4 类策略），窄屏详情时自动隐藏。
- 应用详情：`FlowRow` + `Pill` / `StatusTag`；步进器迁移 `StyleStepper`；每日抖动 / 步频上限 / 截止时间改为 `SliderRow` → `StyleSlider`（直接编辑草稿）；保存按钮包在 `ClickSparkBox`；「恢复默认」改用 **`ConfirmDialog(destructive)`**。

### 外观页与关于页
- 外观页顶部新增 **`MovingBorderBox`** 预览卡（`ApkUiAvatar` + `RowTitle` / `RowSummary` + `Pill` 展示配色模式 / 调色板 / 对比度 / 磨砂底栏）；页面标题与副标题由 scaffold 提供。
- 新增独立 **`AboutScreen`**（`AboutTemplate` + `AboutLink`：应用图标头像、名称、版本、描述、项目主页 / 源码来源 / 组件库 apkuikit），「开源许可」弹出 `ConfirmDialog` 列出组件许可；根状态 `showAbout` 控制进入 / 返回。

### 输入与通用控件
- `StepperRow`（`StyleStepper`）与新增 `SliderRow`（`StyleSlider`）位于 `ui/components/Controls.kt`；`StatTile` 使用 `AnimatedNumber`；新增 `ui/UrlOpener.kt` 共享外链打开逻辑。
- `ToastHost` 替换概览 / 应用详情 / 外观页全部 `android.widget.Toast`（`SportEditorTileService` 非 Compose，保留系统 Toast）。

### 其他
- 引导文案更新为 31 个目标、四类策略与 apkuikit 四套皮肤 / 双栏布局说明；`strings.xml`、`module.prop` 描述、`README` / `NOTICE` / `docs/design-system.md` / `docs/architecture.md` / `docs/provenance.md` / Issue 模板同步。
- 版本号 1.4.0(7)；`update.json` 与 `module.prop` 同步；Release APK 约 6.1 MB。
- 真机冒烟（OPD2415，Material / MIUIX / Mochi 皮肤）：`ApkUiScaffold`、Hero 动效、`SettingsCategoryGrid`、`AnimatedNumber`、`ActionBottomSheet`、`AsyncContent` + `ApkUiNotice`、`ListDetailTemplate` 双栏、`StyleSlider`、`StyleStepper`、`ConfirmDialog`、`ToastHost`、`MovingBorderBox`、`AboutTemplate` 均正常，无崩溃。

## [v1.3.1] — 真机验证修复：统一流计数边界与虚拟传感器注册放行

在 OPPO Pad 3（OPD2415，Android 16 / API 36，LSPosed 2.2.2 / API 102）完成真机端到端验证，并根据实测修复两处问题。版本 1.3.0(5) → 1.3.1(6)。

### 修复
- **`StepSource` 计数边界**（真机发现）：
  - `REWRITE` 下首个 `STEP_COUNTER` 事件仅作为基线，直接返回硬件原始计数（`REPLACE` 固定值模式除外），不再在基线事件上额外加 `m`；
  - `STEP_DETECTOR` 在 2 秒 counter 权威窗口内被忽略时直接返回上次上报值，不再触发 `AUTO` 的每事件 `+m`（此前会出现同一物理步被 counter 与 detector 各计一次）；
  - counter 原始值未前进（重复事件）同样不推进状态；进程重启后静默采用新的硬件基线，不把进程停止期间的真实步数计入合成/改写增量。
- **虚拟传感器注册放行**（真机发现）：`VirtualSensorProvider` 新增 `isMock(sensor)`；`SensorRegistry` 在框架 `registerListenerImpl` 对 mock `Sensor` 返回 `false` 时，仍将 listener 注册到 `StepDelivery` 并把返回值改为 `true`，使缺少硬件的传感器（实测设备无气压计）也能收到 50Hz 合成气压/IMU 事件。
- **UI 文案**：`TargetApp` 中 `SENSOR` / `SENSOR_LISTENER` 策略说明更新为当前改写/接管与精确注销语义（移除「100ms 节拍注入」「替换监听器」旧描述）。

### 真机验证摘要
详见新增 [docs/device-verification.md](docs/device-verification.md)（测试目标 `com.my.mypedometer` 位于 `rea_work/test_target`，不随仓库发布）：
- LSPosed 注入、远程偏好连接、`dispatchSensorEvent` / `registerListener` / 虚拟传感器 / 自隐藏 Hook 均安装成功；
- 默认关闭时真实传感器原样通过；`REWRITE` 能改写真实 detector 值（1.0 → 统一流上报值）并持久化 `-2` 状态；
- `REPLACE + simulate=full` 时真实计步/IMU 被阻断，mock 气压传感器可枚举、可注册、以 50Hz 收到合成气压（约 1008.1 hPa），加速度计为 50Hz 合成值；独立 detector listener 每步收到 `1.0`，计数器按活动节律（约 0.84s/步 ≈ 71 步/分）以 `AUTO m=100` 增长（101 → 2401 → …，跨进程延续），预算为 `80000 + 抖动 1`；
- 关闭单应用开关后 mock 传感器消失、合成停止，真实 counter / detector / accel 事件恢复通过；
- `SelfHiding` 实测：`getInstalledPackages` / `getInstalledApplications` 中模块包名条目为 0（即使声明了 `<queries>` 可见性），探针栈帧命中 0；直接 `getPackageInfo` 仍可见（已知边界）。

### 未在真机覆盖
- Health Connect 写入（避免向测试设备健康数据写入伪造记录）、`Settings.Secure` 发布与基于 `su` 的诊断/日志读取（测试环境 adb shell 无可用 `su`）、快捷磁贴点击、配置 JSON 剪贴板导入导出、应用专属 Hook（微信/支付宝等目标未安装）。

## [v1.3.0] — 剩余项：统一改写流、自隐藏、诊断、配置导入导出与快捷磁贴

版本 1.2.0(4) → 1.3.0(5)。

### 新增 / 变更
- **统一改写流**（`hook/StepSource.kt`）：`REWRITE` 下 `STEP_COUNTER` 与 `STEP_DETECTOR` 合并为单一虚拟原始计数（`StepEngine.UNIFIED_STATE_KEY = -2`），同应用同时注册两种传感器时对外上报值一致且不双计（counter 权威，detector 仅在 2 秒内没有 counter 事件时累计）；`StepDelivery` 首次接管时优先继承统一状态。
- **跨天归零选项**：新增配置键 `dailyReset`（Bool，默认 `false`，`default.*` 与 `app.<pkg>.*` 均支持；`ConfigCodec` / `ConfigJson` / UI 同步）。开启后新的一天从 0 重新累计，关闭时保持原「延续昨日上报值不回跳」语义。
- **防检测自隐藏**（`hook/SelfHiding.kt`）：由 `HookInstaller` 在目标进程安装；从 `ApplicationPackageManager` 包/应用/Intent 查询结果中过滤 `io.github.uuapi.sporteditor`；从 `Throwable.getStackTrace()` 结果移除模块与 `libxposed` / `xposed` / `LSPosed` 栈帧；全部 fail-open。
- **诊断与配置管理**（`module/Diagnostics.kt` + 概览页）：
  - 「读取目标进程状态（root）」：读取已启用目标私有目录的 `sporteditor_state.xml`，展示每个目标最近上报值（区分统一 `-2` / 合成 `-1` / 传感器类型）；
  - 「复制模块日志（root）」：抓取 `logcat -d -s SportEditor` 最近 120 行到剪贴板；
  - 「复制配置 JSON」/「从剪贴板导入配置」：`SettingsRepository.importConfigJson` 解析并替换默认值与全部单应用覆盖（未知包忽略），同时写入本地与远程偏好；`ConfigJson.parseDocument` 提供解析。
- **快捷设置磁贴**（`ui/SportEditorTileService.kt`）：点击切换「默认启用」开关并同步远程偏好；磁贴状态显示「默认启用中 / 默认已关闭」，不影响单应用覆盖。
- **首次引导文案**：更新为 31 个目标、四类 Hook 策略与默认关闭说明。
- **测试**：39 → **40 项** JVM 单测（新增 `dailyResetRestartsReportedCounterOnNewDay`）。
- **文档**：README、CHANGELOG、`docs/architecture.md`、`docs/hook-protocol.md`、`docs/hook-porting-guide.md` 同步 v1.3.0。

### 已知仍未做
- 真机 / 模拟器运行时验证（按要求暂缓）；悬浮窗、导入导出文件（当前为剪贴板）、native 层与 `Thread.getAllStackTraces()` / `/proc` 级隐藏。

## [v1.2.0] — 按差距分析修复 P0 缺陷并升级拟真 / 配置 / Health Connect

依据 `rea_work/近期同作用项目对比与不足_2026-12-20.md` 的修复清单，版本 1.1.0(3) → 1.2.0(4)。

### 修复（P0）
- **接管模式（`delivery = replace`）不再吞步数**：`SensorHooks` 仅在 `enabled && hour < endHour` 时才阻断真实步数事件；关闭开关或过截止时间后放行真实值，不再冻结计数。
- **接管模式接入每日预算与步数模式**：`StepDelivery` 合成步数改走 `StepEngine.transformDaily`（使用独立持久化状态 `SYNTH_STATE_TYPE = -1`），`mode / m / dailyLimit / jitter` 全部生效；首次接管会继承同应用 REWRITE 已上报值，切换模式不回跳；硬件基线晚到或进程重启时重锚 `baselineRaw`，避免把真实步数算入合成增量。
- **配置通道替换**：移除对目标进程不可读的 `/data/local/tmp/sporteditor_config.json`（SELinux `shell_data_file`），改为 `Settings.Secure` key `sporteditor_config`（JSON，`ContentResolver` 免权限读取，1s TTL；失败不缓存）。新增 `ConfigJson`、`SecureConfigPublisher`（`su -c settings put secure ...`）与概览页「配置通道 → 发布配置到 Settings.Secure」按钮（发布后回读校验）；Hook 侧新增 500ms 配置快照缓存。
- **默认关闭**：`StepConfig.enabled` 与 `ConfigCodec` 缺省值改为 `false`，需在 App 内显式开启；旧配置已写入 `on = true` 的继续生效。
- **去掉模块标识**：`VirtualSensorProvider` 的 mock `Sensor` 改用通用硬件名称（`LSM6DSO Accelerometer`、`BMP390 Pressure` 等）与 `STMicroelectronics` / `Bosch` 厂商，不再出现 `SportEditor`；补齐 `getDefaultSensor(int, boolean)` 重载与 `TYPE_PRESSURE`。
- **清理死代码并补齐 IMU**：移除未使用的 `StepEngine.applyAccel` 及其测试；`simulate != off` 时 `REWRITE` 模式在活动 burst 内同步替换加速度计 / 陀螺仪 / 旋转矢量 / 气压样本，`REPLACE` 模式阻断真实 IMU 并改为 **50Hz 独立线程**合成；`ImuSynth` 新增海拔与气压（标准大气压换算）。

### 新增
- **活动节律** `core/ActivityRhythm.kt`：按 4 分钟块确定性生成活动 burst / 静息段（23:30–06:30 全静息），步频 46–104 步/分并受 `cadence` 上限约束；提供步幅-速度模型 `impliedSpeedMps`（步行 0.66–0.80m / 跑步 1.10–1.34m）。`cadence` 语义改为「接管步频上限，0 = 自动节律」。
- **Health Connect 拟真写入**：新增 `core/HealthSessionPlanner.kt`，把当日目标拆成 1–16 段 6–70 分钟、节奏 ≤200 步/分、无重叠且不跨未来的 `StepsRecord`；默认目标改为「`dailyLimit` + 当日抖动」（固定值模式取 `m`）；写入使用确定性 `clientRecordId`（`sporteditor-<day>-<i>`），清理时同时按保存的 record id 与当日/次日 client id 删除；写后 `StepsRecord.COUNT_TOTAL` 回读并在 Toast 显示段数与回读值。
- **目标扩展**：新增运动世界校园 `com.zjwh.android_wh_physicalfitness`、体适能 `com.bxkj.student`（通用传感器链路，`scope.list` 与 `arrays.xml` 同步，共 31 个目标）。
- **测试**：31 → **39 项** JVM 单测（新增 `ActivityRhythmTest`、`ImuPressureTest`、`HealthSessionPlannerTest`、`DefaultsTest`，移除 `applyAccel` 测试；`TargetCatalogTest` 更新为 31 个目标）。
- **文档**：README、`docs/architecture.md`、`docs/hook-protocol.md`、`docs/hook-porting-guide.md` 同步 v1.2.0 行为；明确默认关闭、配置通道、活动节律、Health Connect 与剩余限制。

### 已知未完成（后续）
- 真机/模拟器运行时验证；`STEP_COUNTER` 与 `STEP_DETECTOR` 在 `REWRITE` 模式仍各存一份状态。
- 诊断 / 自检页、包名与堆栈自隐藏、快捷开关 / 悬浮窗、配置导入导出、跨天语义可选模式。

## [v1.1.0] — 按移植指南完成 T1–T8 全部实现

按 [docs/hook-porting-guide.md](docs/hook-porting-guide.md) 完成 8 项技术落地，版本号 1.0.1(2) → 1.1.0(3)。

### 新增
- **T1 handle → type 主映射**（`SensorRegistry`、`HandleTypeMap`）：Hook `SystemSensorManager.registerListener*`，反射 `Sensor.getHandle()` 建立映射；`mManager.mHandleToSensor`、`mSensorsEvents` 两级兜底；`unregisterListener*` 按 Sensor 实例精确移除（`SensorDelivery`）。
- **T2 监听器接管 + 合成事件直投**（`SensorDelivery`）：`delivery = replace` 时在 `dispatchSensorEvent` 阻断真实步数事件，按 `cadence`（默认 60 步/分钟）通过反射 `SensorEvent(int)` 向每个注册 listener 的 `Handler` 投递事件；同一 listener 注册 counter/detector 只投递一次；异常按 listener 隔离。
- **T3 每日预算 + 抖动 + 跨天连续**（`StepEngine.transformDaily`、`DailyStateStore`）：`dailyLimit + 0..jitter` 稳定抖动；跨天延续 `lastReported` 不回跳；`elapsedRealtime` 检测重启并用 `rawDeltaOffset` 保留已累计增量；`STEP_DETECTOR` 按增量处理；状态持久化到目标应用私有偏好（schema 3）。
- **T4 应用专属 Hook**（`hook/target/`）：
  - 悦动圈 `ServiceAutoStep.onStepDetectAdd(int, long, long)` 业务漏斗（仅改步数、不动时间戳）；
  - 微信 `SportUtil` getter（100..300000 量级过滤）+ `MMSportStepDetector` / `PushSportStepDetector`；
  - 华为 `SportBasicInfo` 模型 getter（遍历继承链、只 Hook 取值）并在停用时清理已知 MMKV 缓存；
  - OPPO `SportHealthDataAPI.insertSportHealthData` 数据引擎（尽力而为，对带 `setSteps` 的记录抬升到 `max`）。
- **T5 虚拟传感器 + IMU 合成**（`VirtualSensorProvider`、`ImuSynth`）：`getDefaultSensor` / `getSensorList` 在缺少传感器且 `simulate = full` 时返回 mock `Sensor`；接管模式下按步频合成加速度计 / 陀螺仪 / 旋转矢量。
- **T6 Health Connect**（`health/HealthConnectWriter` + 概览页「同步到 Health Connect」）：`WRITE_STEPS` 权限引导、先删后插 `StepsRecord`、单条 1,000,000 步分片、记录 id 持久化。
- **T7 libxposed 102 工程细节**：`SportEditorModule` 改用 `onPackageReady`（`onPackageLoaded` 仅作旧框架兜底）、`PROP_CAP_REMOTE` 能力检测、全部 Hook 使用 `ExceptionMode.PROTECTIVE`、热重载保存/恢复 handle 映射。
- **T8 配置通道**：`RemoteConfig` 支持 `/data/local/tmp/sporteditor_config.json`（2 秒 TTL 缓存），优先级 远程偏好 > tmp 文件 > 默认值。
- 配置协议新增 `mode`（multiply/add/auto/replace）、`delivery`（rewrite/replace）、`dailyLimit`、`jitter`、`cadence`、`simulate`（off/imu/full），旧键 `m/max/auto/on/end` 保持兼容。
- 界面：应用详情新增步数模式 / 接管方式 / 传感器模拟下拉与每日预算 / 抖动 / 步频步进器；概览新增默认模式、每日预算、抖动与 Health Connect 入口。
- 测试：14 → **31 项** JVM 单测（新增 `DailyStepEngineTest`、`HandleTypeMapTest`、`ImuSynthTest` 与 `TargetCatalogTest` 专属 Hook 断言）。
- 文档：新增 [docs/hook-porting-guide.md](docs/hook-porting-guide.md)「可移植文档：步数 Hook 新技术移植指南」，README 增加入口。

### 变更
- `SENSOR_LISTENER` 策略不再额外包装 listener（避免与队列改写重复叠加），统一由 `SensorRegistry` + `SensorDelivery` 接管。
- `REWRITE` 模式改用每日预算变换替换旧的 `nextStep` 阶梯（旧函数保留供引用与单测）。
- 移除原 100ms 向 handle 5 注入的旧线程，改由 `StepDelivery` 定时投递。
- 依赖新增 `androidx.health.connect:connect-client:1.1.0`；Manifest 新增 `health.WRITE_STEPS` 与权限说明入口。
- Release APK 约 5.2 MB（较 1.0.1 增加约 0.25 MB）。

### 兼容性
- 旧版远程偏好（仅 `m/max/auto/on/end`）可直接读取：`mode` 缺省按 `auto` 推导，`delivery` 默认 `rewrite`。

## [v1.0.1] — 源码来源说明与致谢

### 变更
- **来源说明**：README 新增「源码来源」章节，新增 [docs/provenance.md](docs/provenance.md)，明确本项目源码来源于 yuchoi 的同名仓库 [YiuChoi/SportEditor](https://github.com/YiuChoi/SportEditor)（作者蔡小木，2016，Java + Xposed API 82，`name.caiyao.sporteditor`）；同步更新 `NOTICE` 与 `CONTRIBUTING.md`。
- **界面署名**：外观 → 关于新增「源码来源」行，可直接跳转上游仓库（`YiuChoi/SportEditor · 原作者 蔡小木（2016）`）。
- **构建**：`.github/workflows/release.yml` 改为从 `module.prop` 读取 `versionCode`，使 APK 内 `BuildConfig`、`module.prop`、`update.json` 三处版本号一致。
- 版本号 1.0.0(1) → 1.0.1(2)，`module.prop` 与 `update.json` 同步。

## [v1.0.0] — 首次发布

### 新增

- **LSPosed 模块（libxposed API 102）**：包名 `io.github.uuapi.sporteditor`，`META-INF/xposed/{module.prop, java_init.list, scope.list}` 声明静态作用域。
- **29 个目标应用**（`TargetCatalog`），对应原「运动修改器 2.5.1」的 `xposed_scope`：
  - 传感器 Hook（`SENSOR`，24 个）；
  - 传感器 Hook + 监听器替换（`SENSOR_LISTENER`：QQ、钉钉、OPPO 健康）；
  - 微信计步文件（`WECHAT`：`MicroMsg/*stepcounter.cfg`）；
  - 支付宝计步 SDK（`ALIPAY`：`SyncRequestBuilder.dailyCount`、`PedometerAgent.readDailyStep`）。
- **步数算法**（`StepEngine`）：自动阶梯 `value + m × n`、倍率 `value × m`、上限 `max`、截止小时 `end_time`、加速度计三相位扰动；与原模块相比拆分独立计数器并收敛合成注入。
- **配置同步**：`SettingsRepository` 以本地 `SharedPreferences` 为权威源，每次写入镜像到 libxposed remote preferences（group `sporteditor`）；`XposedServiceHelper` 连接后 `pushAll()` 重放全部设置。
- **设置界面**：Compose + `com.github.uuapi:uikit:0.5.3`，只保留 **COUI** 与 **Miuix** 两套原生皮肤（COUI-Kit 17.0.1 / Miuix 0.9.4 / MaterialKolor 5.0.1）。
  - 概览：连接状态、指标瓦片、默认策略与数值、策略分布波线图；
  - 应用：按策略分组列表、搜索、单应用详情（开关 / 模式 / `m` / `max` / 截止时间 / 保存 / 恢复默认）；
  - 外观：皮肤、配色模式、15 个主色种子、9 种调色板、颜色规格、对比度、磨砂玻璃底栏、关于；
  - 首次启动三页引导、悬浮胶囊底栏、Android 13+ 可选实时模糊。
- **工程化**：AGP 9.1.0 + Kotlin 2.4.20 + Gradle 9.7.1，R8 release 构建（约 5 MB），`proguard-rules.pro` 保留模块入口与 Hook 类。
- **测试**：14 项 JVM 单测（`StepEngineTest` 9 项、`TargetCatalogTest` 5 项），覆盖阶梯 / 倍率 / 上限 / 时间窗 / 配置归一化 / 加速度计相位 / 目标清单与三处作用域一致性。
- **仓库完善**：README、架构 / Hook 协议 / 设计体系文档、CHANGELOG、CONTRIBUTING、NOTICE、GPL-3.0 LICENSE、`update.json`、GitHub Actions CI 与 Release 工作流、Issue 模板、`.editorconfig` / `.gitattributes`。

### 已知限制

- libxposed remote preferences 在部分实现中为内存态，设备重启后需打开一次设置 App 才会重新推送。
- 微信计步文件仅支持 Java 序列化的数字对象；支付宝与传感器 Hook 依赖目标应用版本。
- 合成事件注入沿用 handle `5`，在传感器槽位不同的设备上可能不生效（不影响常规传感器改写）。
