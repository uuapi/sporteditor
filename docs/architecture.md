# 架构

## 1. 模块划分

```text
io.github.uuapi.sporteditor
├── SportEditorApp                    Application：ApkUiKit.initialize()，只做 COUI-Kit 的全局初始化
├── core/                             纯 Kotlin，无 Android 依赖（除 ConfigCodec 使用 SharedPreferences）
│   ├── StepConfig                    配置数据类 + 归一化（m / max / auto / enabled / endHour）
│   ├── StepEngine                    每日预算变换（transformDaily）与旧阶梯算法
│   ├── ActivityRhythm                活动节律 / 步幅-速度模型（纯函数）
│   ├── HealthSessionPlanner          Health Connect 会话分片规划（纯函数）
│   ├── ConfigJson                    Settings.Secure JSON 编解码
│   ├── ConfigKeys                    remote preferences 键名协议
│   └── ConfigCodec                   StepConfig ↔ SharedPreferences
├── target/
│   ├── HookStrategy                  策略枚举：SENSOR / SENSOR_LISTENER / WECHAT / ALIPAY
│   ├── TargetApp                     目标应用描述
│   └── TargetCatalog                 31 个目标应用（顺序 = xposed_scope）
├── module/                           运行在目标进程中的 Hook 侧代码
│   ├── SportEditorModule             XposedModule 入口（onModuleLoaded / onPackageReady，旧框架 onPackageLoaded 兜底）
│   ├── RemoteConfig                  远程偏好 → Settings.Secure（1s TTL）→ 默认值，500ms 快照缓存
│   ├── SecureConfigPublisher         设置 App 侧 root 发布 sporteditor_config
│   └── ModuleLog                     双通道日志：logcat + libxposed log
├── hook/
│   ├── HookInstaller                 按 HookStrategy 分派
│   ├── SensorHooks                   dispatchSensorEvent：REWRITE 改写步数/IMU，REPLACE 仅活动期阻断
│   ├── SensorRegistry                registerListener 映射与 handle→type
│   ├── StepDelivery                  活动节律合成投递 + 50Hz IMU 线程 + 每日预算
│   ├── WeChatHook                    微信 MicroMsg stepcounter 文件补丁线程
│   └── AlipayHook                    支付宝计步 SDK 两个方法
└── ui/                               设置 App（Compose + apkuikit 0.11.0）
    ├── MainActivity                  Activity、XposedServiceHelper 绑定、三页签导航
    ├── SettingsRepository            本地 SharedPreferences 为权威数据源，镜像到 remote prefs
    ├── AppearancePrefs               外观设置持久化（apkuikit 四皮肤；旧 uiStyle 键自动迁移）
    ├── Toast                         LocalToastHost，全屏共用 ToastHost 状态
    ├── components/Controls.kt        StepperRow、SliderRow、StatTile
    ├── components/StepConfigEditor.kt 默认 / 单应用共用步数参数表单
    └── screens/                      OverviewScreen · OverviewController · OverviewHealth · AppsScreen · AppearanceScreen · AboutScreen
```

## 2. 进程与生命周期

```text
┌──────────────────────────── 设置 App 进程 ────────────────────────────┐
│ MainActivity.onCreate                                                │
│   ├─ SettingsRepository(applicationContext)                          │
│   ├─ XposedServiceHelper.registerListener(...)                       │
│   │      onServiceBind  → repo.attachService(service) → pushAll()     │
│   │      onServiceDied  → repo.attachService(null)                   │
│   └─ setContent { SportEditorRoot(...) }                             │
│ SportEditorApp 进程                                                 │
│   └─ SportEditorApp.onCreate → UiKit.initialize()                     │
└───────────────────────────────────────────────────────────────────────┘
                              │ remote preferences (group=sporteditor)
                              ▼
┌──────────────────────── 目标应用进程 (LSPosed 注入) ──────────────────┐
│ onModuleLoaded → ModuleLog.bind / RemoteConfig.bind                  │
│ onPackageLoaded(packageName)                                         │
│   ├─ TargetCatalog.find(packageName) ?: return                       │
│   ├─ installed.add(packageName) 防止重复安装                          │
│   ├─ RemoteConfig.bind(this)                                         │
│   └─ HookInstaller.install(module, defaultClassLoader, dataDir, app) │
│          ├─ SENSOR           → SensorHooks.installDispatch(+inject)  │
│          ├─ SENSOR_LISTENER  → 上一行 + installRegisterListener       │
│          ├─ WECHAT           → 上一行 + WeChatHook.install            │
│          └─ ALIPAY           → AlipayHook.install                     │
└───────────────────────────────────────────────────────────────────────┘
```

## 3. 配置同步模型

- **本地权威**：`SettingsRepository` 把用户设置写入 App 私有 `SharedPreferences("sporteditor_local")`，键名与远程偏好完全一致，方便整段复制。
- **远程镜像**：每次写入同时写 `remote.edit()`；写入后附 `pref_sync_time` 时间戳。
- **连接重放**：`attachService` 成功后调用 `pushAll()`，把默认值、所有单应用覆盖重新写入远程偏好——覆盖“守护进程重启丢内存数据”的场景。
- **读取回退**：`RemoteConfig.forPackage()` 先尝试 `app.<pkg>.m`，不存在则读 `default.*` 各键，缺键用 `StepConfig` 默认值；任何读取异常返回默认值。

## 4. Hook 侧设计要点

1. **所有反射与回调 fail-open**：入口安装、每条 Hook 回调都用 `runCatching` 包裹，失败只记日志。
2. **反射缓存**：`dispatchSensorEvent` 的 `Method` 与 `mSensorsEvents` 的 `Field` 在安装时解析一次，事件回调中只做 `Field.get`。
3. **独立状态**：`StepEngine.DailyStepState` 按传感器类型（或合成流键 `-1`）独立持久化；合成流首次接管继承 REWRITE 的 `lastReported`，切换模式不回跳。
4. **定时线程**：步数合成走主线程 `Handler`（按活动节律自适应间隔），IMU 合成走 `HandlerThread("SportEditorImu")` 20ms（50Hz），微信文件补丁为守护线程 `SportEditor-WeChat`。
5. **进程内幂等**：`SportEditorModule.installed` 是 `ConcurrentHashMap.newKeySet<String>()`，同一包名在同一进程只安装一次。

## 5. UI 设计要点

- 单个 Activity + `AnimatedContent` 三页签，状态用 `rememberSaveable` 保存，皮肤切换由 `UiKitTheme` 内部的 `movableContentOf` 保留。
- `revision: Int` 是简单的失效标记：设置写入后 `revision++`，依赖它的 `remember(revision)` 重新读取 `SettingsRepository`。
- 应用详情页使用 `BackHandler` 接管系统返回键；`draft` 状态以 `(packageName, revision)` 为 key，保存后自动从仓库重读。
- 外观持久化接受 apkuikit 的四个 `ApkUiStyle`（COUI / MIUIX / MOCHI / MATERIAL）；旧键 `uiStyle` 与旧值（含 `nothing` → MOCHI）自动兼容，未知值回退 COUI。

## 6. v1.1.0 新增组件（T1–T8）

| 文件 | 职责 |
| --- | --- |
| `core/StepModes.kt` | `StepMode`（multiply/add/auto/replace）、`DeliveryMode`（rewrite/replace）、`SimulateMode`（off/imu/full） |
| `core/StepEngine.kt` | 新增 `DailyStepState` + `transformDaily`（每日预算、抖动、跨天连续、重启重基准）；旧 `nextStep` 保留兼容 |
| `core/ConfigKeys.kt` / `ConfigCodec.kt` | 新增 `mode / delivery / dailyLimit / jitter / cadence / simulate` 键，`remove()` 清理整组前缀 |
| `core/HandleTypeMap.kt` | 纯 Kotlin 的 handle → sensor type 映射表 |
| `core/ImuSynth.kt` | 纯函数合成加速度计 / 陀螺仪 / 旋转矢量 |
| `hook/SensorRegistry.kt` | Hook `registerListener*` / `unregisterListener*`，`getHandle()`、`mHandleToSensor`、`mSensorsEvents` 三级解析 |
| `hook/StepDelivery.kt` | listener 注册表 + `SensorEvent(int)` 合成事件 + Handler 投递 + 活动节律步数 + 50Hz IMU |
| `hook/SensorHooks.kt` | 按 `delivery` 分流：rewrite 走 `transformDaily`（simulate 时替换 IMU/气压）；replace 仅在启用且活动窗口内阻断真实事件；接入 registry / delivery / 虚拟传感器 |
| `hook/DailyStateStore.kt` | 目标应用私有偏好持久化每日状态（schema 3） |
| `hook/VirtualSensorProvider.kt` | `getDefaultSensor` / `getSensorList` 返回 mock `Sensor` |
| `hook/target/*.kt` | 悦动圈 / 微信 / 华为 / OPPO 专属 Hook 与 `TargetHooks` 分派 |
| `module/TargetContext.kt` | Hook `Application.attach(Context)` 捕获目标 Context（兜底 `ActivityThread.currentApplication()`） |
| `module/RemoteConfig.kt` | 远程偏好 + `Settings.Secure` 的 `SecureConfigSource`（`sporteditor_config`，1s TTL）+ 500ms 解析快照缓存 |
| `module/SportEditorModule.kt` | `onPackageReady` 入口、`PROP_CAP_REMOTE` 检测、热重载保存 handle 映射 |
| `health/HealthConnectWriter.kt` | 按 `HealthSessionPlanner` 分时段写入 `StepsRecord`、确定性 clientRecordId 清理、写后回读（v1.2.0） |

## 7. v1.2.0 新增组件与修订

| 文件 | 职责 |
| --- | --- |
| `core/ActivityRhythm.kt` | 分钟块活动节律（burst / 静息、睡眠时段为 0）、`cadence` 上限、步幅-速度模型 |
| `core/HealthSessionPlanner.kt` | Health Connect 当日会话规划：6–70 分钟、1–16 段、无重叠、不跨未来 |
| `core/ConfigJson.kt` | `StepConfig` ↔ `Settings.Secure` JSON 文档编解码 |
| `module/SecureConfigPublisher.kt` | root `settings put secure sporteditor_config '<json>'` 发布 |
| `hook/StepDelivery.kt` | 取代 `SensorDelivery.kt`：合成步数接入 `transformDaily`、活动节律驱动、50Hz IMU 线程、模式切换与重启重锚 |
| `core/ImuSynth.kt` | 新增 `altitude` / `pressure`（标准大气压换算） |
| `hook/VirtualSensorProvider.kt` | 通用硬件命名 mock Sensor、`TYPE_PRESSURE`、`getDefaultSensor(int, boolean)` 重载 |
| `core/StepEngine.kt` | 移除无调用方的 `applyAccel`（加速度计合成改由 `ImuSynth` 在 `simulate != off` 时完成） |
| `hook/SensorHooks.kt` | REPLACE 仅在 `active` 时抑制；活动期 REPLACE+simulate 同时抑制真实 IMU；REWRITE+simulate 替换 IMU/气压样本 |
| `core/StepConfig.kt` / `ConfigCodec.kt` | `enabled` 默认 `false` |
| `app/src/test/.../RhythmAndHealthTest.kt` | 节律、气压、Health 分片与默认值测试 |
| `app/src/test/.../ConfigJsonAndCodecTest.kt` | JSON 文档往返 / 容错、旧字段默认与归一化、SharedPreferences 编解码（v1.4.2） |
| `app/src/test/.../SettingsRepositoryTest.kt` | 默认与覆盖、activeCount、导入导出与清空旧覆盖、非法文档拒绝 |
| `app/src/test/.../DiagnosticsParseTest.kt` | 状态文件解析（lastReported / day、多类型与异常行） |

## 8. v1.3.0 新增组件

| 文件 | 职责 |
| --- | --- |
| `hook/StepSource.kt` | REWRITE 统一流：counter 增量 + detector（counter 权威 2s 窗口）合并为 `virtualRaw`，单一状态存 `UNIFIED_STATE_KEY = -2` |
| `hook/SelfHiding.kt` | 过滤 `ApplicationPackageManager` 的包/应用/Intent 列表与 `Throwable.getStackTrace()` 中的模块与框架帧 |
| `module/Diagnostics.kt` | root 读取目标 `sporteditor_state.xml`（`Diagnostics.readTargetStates`）与 `logcat -s SportEditor`（`readLogs`） |
| `ui/SportEditorTileService.kt` | 快捷设置磁贴，切换默认启停并绑定远程偏好 |
| `core/ConfigJson.kt` | 新增 `parseDocument` / `Document`，支撑配置 JSON 导入 |
| `ui/SettingsRepository.kt` | 新增 `importConfigJson`：校验后替换默认值与全部单应用覆盖并镜像远程偏好 |
| `core/StepConfig.kt` / `ConfigCodec.kt` / `ConfigKeys.kt` | 新增 `dailyReset`（跨天归零，默认 false） |
| `hook/SensorHooks.kt` | REWRITE 步数改写委托 `StepSource`；安装 `SelfHiding`（经 `HookInstaller`） |

## 9. v1.3.1 真机验证修订

- `hook/StepSource.kt`：首个 counter 事件作为基线（不加 `m`、返回硬件原始值）；被忽略的 detector 事件直接返回 `lastReported`，避免 `AUTO` 重复计步；进程重启后不把停止期间真实步数计入增量。
- `hook/SensorRegistry.kt`：`VirtualSensorProvider.isMock(sensor)` 为真时，即使框架 `registerListenerImpl` 返回 `false` 也接入 `StepDelivery` 并返回 `true`。
- `target/TargetApp.kt`：策略描述同步为 v1.3 行为。
- `docs/device-verification.md`：记录 OPPO Pad 3（Android 16 / LSPosed 2.2.2）测试目标 `com.my.mypedometer` 的验证结果与未覆盖项。

## 10. v1.4.0 设置界面（apkuikit 0.11.0）

| 文件 | 职责 |
| --- | --- |
| `ui/MainActivity.kt` | `ApkUiScaffold` 外壳（标题 / 返回 / 快捷开关 / `FloatingCapsuleBar` 底栏 / 900dp 限宽）、`ApkUiKitTheme`、`LocalToastHost` + `ToastHost`、`FirstRunGuide`、根状态（tab / selectedPackage / showAbout）与 `BackHandler` |
| `ui/Toast.kt` | `LocalToastHost`（`staticCompositionLocalOf<ToastHostState>`） |
| `ui/UrlOpener.kt` | 共享的外链打开函数 `openExternalUrl` |
| `ui/AppearancePrefs.kt` | 四皮肤外观持久化（`apkUiStyle` 新键 + 旧 `uiStyle` 兼容） |
| `ui/SettingsRepository.kt` | 配置仓库；服务连接后在 IO 线程回放本地配置，覆盖修改同步更新 `pref_sync_time`；概览下拉刷新调用 `pushAll()`，导入确认调用 `importConfigJson()` |
| `ui/components/Controls.kt` | `StepperRow` → `StyleStepper`；`SliderRow` → `StyleSlider`；`StatTile` → `styleSurface` + `AnimatedNumber` |
| `ui/screens/OverviewScreen.kt` | `ApkUiPullRefresh`；Hero（`ClickSparkBox` + `SpotlightCard` + `AuroraBackground` + `ApkUiAvatar` + `GradientText` + `ShimmerText`）；`SettingsCategoryGrid`；四列 / 2×2 指标；默认策略（`StepConfigEditor`）；工具入口；应用概况统计（`SegmentedTabs` + `DotGridBackground` + `WaveChart` + `Pill`）；v1.4.2 起只负责布局 |
| `ui/screens/OverviewController.kt` | 概览动作状态：下拉刷新、工具面板（`ActionBottomSheet` + `ConfirmDialog`）、配置导出 / 导入、系统设置备份、日志与诊断（`ApkUiState` + `AsyncContent` + `SkeletonList` + `ApkUiNotice`） |
| `ui/screens/OverviewHealth.kt` | `rememberHealthSync`：Health Connect 权限请求与写入反馈 |
| `ui/components/StepConfigEditor.kt` | `GroupCardScope.StepConfigEditor`：步数模式 / 接管 / 模拟 / 基数 / 上限 / 预算 / 抖动 / 步频 / 跨天 / 截止时间共用行，滑杆松手提交 |
| `ui/screens/AppsScreen.kt` | `StyleSearchField` + `StyleFilterChipRow` + `ListDetailTemplate` / `ListDetailEntry` 自适应双栏；`AppDetail` 参数编辑复用 `StepConfigEditor` + `ClickSparkBox` / `ConfirmDialog` |
| `ui/screens/AppearanceScreen.kt` | `MovingBorderBox` 当前外观预览、四皮肤与配色下拉、`KeyColorSwatch`、关于入口 |
| `ui/screens/AboutScreen.kt` | `AboutTemplate` + `AboutLink` + 开源许可 `ConfirmDialog` |
| `res/values/strings.xml` | 全部用户可见文案（导航、引导、参数说明、工具、弹窗、通知、外观与关于）集中管理，代码中不再硬编码中文文案 |
| `app/build.gradle` | 唯一 UI 依赖 `com.github.uuapi:apkuikit:0.11.0`（依赖树见 `docs/design-system.md` §1） |
