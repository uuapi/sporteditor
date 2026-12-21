# 运动修改器 · SportEditor

[![Android CI](https://github.com/uuapi/sporteditor/actions/workflows/android.yml/badge.svg)](https://github.com/uuapi/sporteditor/actions/workflows/android.yml)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![libxposed API](https://img.shields.io/badge/libxposed-API%20102-6f42c1.svg)](https://github.com/libxposed/api)
[![minSdk](https://img.shields.io/badge/minSdk-31-3ddc84.svg)](#兼容性)
[![UI](https://img.shields.io/badge/UI-apkuikit%20%C2%B7%204%20skins-ff6a00.svg)](docs/design-system.md)

> 基于 **LSPosed libxposed API 102** 的运动计步改装模块，包名 `io.github.uuapi.sporteditor`。
> 界面基于 [uuapi/apkuikit](https://github.com/uuapi/apkuikit) 0.11.0 的 **COUI（ColorOS）**、**MIUIX（HyperOS）**、**Mochi（iOS 26 液态玻璃）** 与 **Material 3** 四套真实原生 Compose 皮肤，并沿用其 `AppearanceSettings` + MaterialKolor 配色管线。

---

## 源码来源

**本项目源码来源于 yuchoi 的同名仓库：[YiuChoi/SportEditor](https://github.com/YiuChoi/SportEditor)**（「SportEditor 运动修改器」，作者蔡小木，2016-02-16 创建，Java + Xposed API 82，`applicationId` 同为 `name.caiyao.sporteditor`）。

本仓库是在原项目源码与设计之上的现代化复刻，对应关系如下：

| 维度 | 原仓库 `YiuChoi/SportEditor` | 本仓库 `uuapi/sporteditor` |
| --- | --- | --- |
| 包名 | `name.caiyao.sporteditor` | `io.github.uuapi.sporteditor` |
| 框架 | Xposed API 82（`de.robv.android.xposed`） | LSPosed libxposed API 102（`io.github.libxposed`） |
| 语言 / 界面 | Java + AppCompat | Kotlin + Jetpack Compose（apkuikit 四皮肤：COUI / MIUIX / Mochi / Material） |
| 配置同步 | Xposed 传统偏好与广播 | 本地 `SharedPreferences` + libxposed remote preferences（`XposedServiceHelper`） |
| 目标与策略 | 传感器 `dispatchSensorEvent` Hook、加速度计 / 计步器改写、微信计步文件、支付宝计步 SDK | 沿用同一思路并扩展到 31 个目标应用，拆分为 `SENSOR` / `SENSOR_LISTENER` / `WECHAT` / `ALIPAY` 四类策略 |
| 参数模型 | `m` / `max` / `is_auto` / `is_on` / `end_time` | `StepConfig(m, max, auto, enabled, endHour)`，语义一致并做归一化 |

补充说明：

- 除原仓库源码外，本仓库还参考了「运动修改器 2.5.1」发布版 APK 的静态分析结果（详见 `rea_work/运动修改器_2.5.1_APK分析报告.md`），用于补全目标应用清单与配置语义。
- **许可提示**：原仓库 `YiuChoi/SportEditor` **未随附 LICENSE 文件**。本仓库对上游作者蔡小木及原项目致以感谢；本仓库新增的 Kotlin / Compose 代码、文档与工程配置按 **GPL-3.0** 发布（同时受 `uuapi/apkuikit` 的 GPL-3.0 依赖约束）。若原作者对复用或署名方式有异议，请通过 Issues 联系，我们会及时调整署名或移除相关衍生内容。
- 更详细的来源梳理、保留内容与重写内容见 [docs/provenance.md](docs/provenance.md)。

---

## 功能

| 能力 | 说明 |
| --- | --- |
| 31 个目标应用 | 微信、支付宝、QQ、钉钉、华为运动健康、小米运动健康、OPPO 健康、三星健康、Keep、悦动圈、乐动力、咕咚、拼多多、淘宝、京东、微博、学习强国、平安系、抖音极速版等；v1.2.0 新增运动世界校园、体适能（通用传感器链路） |
| handle → type 映射（T1） | Hook `SystemSensorManager.registerListener*` 用 `Sensor.getHandle()` 建立主映射，`mHandleToSensor`、`mSensorsEvents` 两级兜底；注销按 Sensor 实例精确处理 |
| 改写 / 接管双模式（T2） | `REWRITE` 只改写真实事件；`REPLACE` 仅在**已启用且在时间窗内**阻断真实步数事件，由后台按活动节律向每个已注册 listener 直投合成 `SensorEvent`（`SensorEvent(int)` + `Handler`），合成步数同样经过每日预算与步数模式；关闭或过时后自动放行真实事件 |
| 每日预算 + 抖动（T3） | 每日预算 `dailyLimit` + 0..`jitter` 稳定抖动；跨天、重启、传感器重置均保持对外值单调递增；`STEP_DETECTOR` 按增量处理；进度持久化到目标应用私有偏好；切换 `REWRITE ↔ REPLACE` 时延续已上报值，不回跳 |
| 活动节律（v1.2.0） | 接管模式不再 24 小时恒定步频：`ActivityRhythm` 按分钟块生成活动 burst 与静息段（23:30–06:30 全静息），步幅模型给出 0.66–0.80m 步行 / 1.10–1.34m 跑步对应的隐含速度，步频在 46–104 步/分之间自然变化 |
| 四种步数模式 | 倍率 `MULTIPLY`、固定增加 `ADD`、自动阶梯 `AUTO`、固定值 `REPLACE`，每个应用独立配置 |
| 统一改写流（v1.3.0） | `REWRITE` 下 `STEP_COUNTER` 与 `STEP_DETECTOR` 共享同一 `StepSource` 虚拟原始计数与 `DailyStateStore` 状态（key `-2`），同一应用同时注册两种传感器时对外上报值一致且不双计（counter 权威，detector 仅在 2 秒内无 counter 时累计）；可选「跨天归零」（`dailyReset`，默认关闭，延续昨日值不回跳） |
| 防检测自隐藏（v1.3.0） | `SelfHiding` 从 `ApplicationPackageManager` 的 `getInstalledPackages / getInstalledApplications / queryIntent*` 结果中过滤本模块包名，并从 `Throwable.getStackTrace()` 移除 `io.github.uuapi.sporteditor` / `libxposed` / `xposed` / `LSPosed` 等栈帧；任何失败仅记录日志 |
| 诊断与配置管理（v1.3.0） | 概览页「诊断」支持 root 读取已启用目标的 `sporteditor_state.xml`（各目标最近上报值）与复制最近模块日志；「配置通道」支持复制配置 JSON 到剪贴板、从剪贴板导入并同步（替换默认值与全部单应用覆盖）；快捷设置磁贴可一键切换默认启用开关 |
| 专属 Hook 链路（T4） | 悦动圈 `ServiceAutoStep.onStepDetectAdd`（业务漏斗）、微信 `SportUtil` getter + `MMSportStepDetector`/`PushSportStepDetector`、华为 `SportBasicInfo` 模型 getter（仅改显示 + MMKV 清理）、OPPO `SportHealthDataAPI.insertSportHealthData` |
| 虚拟传感器 + IMU（T5） | `getDefaultSensor`（含 wakeUp 重载）/ `getSensorList` 在缺少传感器时返回通用硬件命名的 mock `Sensor`；`simulate != off` 时以 50Hz 独立线程合成加速度计 / 陀螺仪 / 旋转矢量 / 气压（随海拔换算），`REWRITE` 同步替换 IMU 与气压样本，`REPLACE` 阻断真实 IMU 只投递合成值 |
| Health Connect（T6） | 今日目标 = 默认预算 + 当日抖动（固定值模式取 `m`）；`HealthSessionPlanner` 按活动时段拆成多条 6–70 分钟且节奏合理的 `StepsRecord`，不写入未来时间，先删旧记录（保存的 record id + 确定性 `clientRecordId`）再插入，写后 `COUNT_TOTAL` 回读确认 |
| libxposed 102 细节（T7） | `onPackageReady` 入口、`PROP_CAP_REMOTE` 能力检测、`ExceptionMode.PROTECTIVE`、热重载保存 handle 映射 |
| 配置通道（T8） | 配置读取优先级：libxposed 远程偏好 → `Settings.Secure` 的 `sporteditor_config`（JSON，目标进程 `ContentResolver` 免权限读取，1s TTL 缓存）→ 内置默认值；设置页「概览 → 配置通道」可经 root 一键发布并回读校验；Hook 侧有 500ms 解析快照缓存 |
| 微信计步文件 / 支付宝 SDK | 保留原策略：`MicroMsg/*stepcounter.cfg` 序列化回写；`SyncRequestBuilder.dailyCount(int)` 与 `PedometerAgent.readDailyStep()` |
| 四皮肤设置界面（v1.4.0） | 基于 apkuikit 0.11.0 重构：COUI / MIUIX / Mochi / Material 一键切换，配色模式、15 个主色种子、9 种调色板、3 档对比度、磨砂玻璃底栏；旧 `uiStyle` 偏好自动迁移，切换皮肤保留当前页签与滚动位置 |
| apkuikit 素材重构（v1.4.0） | **外壳** `ApkUiScaffold`（统一标题 / 返回 / 动作 / 底栏 / 900dp 限宽）；**应用页** `ListDetailTemplate` 自适应双栏 + `StyleSearchField` + `StyleFilterChipRow`；**概览** `ApkUiPullRefresh`、`ClickSparkBox` + `SpotlightCard` + `AuroraBackground` + `GradientText` + `ShimmerText`、`SettingsCategoryGrid`、`AnimatedNumber` 指标、`ActionBottomSheet` 工具面板、`ConfirmDialog`、`ApkUiState` / `AsyncContent` / `SkeletonList` 诊断、`ApkUiNotice`、`SegmentedTabs` + `DotGridBackground` + `WaveChart`；**输入** `StyleStepper`（步进）+ `StyleSlider`（滑杆）；**外观** `MovingBorderBox` 预览卡 + `ApkUiAvatar` + `Pill`；**关于** `AboutTemplate`；**动效** `ClickSparkBox`、`SpotlightCard`、`AuroraBackground`、`MovingBorderBox`、`DotGridBackground`、`GradientText`、`ShimmerText`、`AnimatedNumber`；**反馈** `ToastHost` 替代系统 Toast |
| 文案与结构优化（v1.4.2） | 全部界面文案迁入 `strings.xml`；工具面板改为功能化表述并区分「需 root」项；共用 `StepConfigEditor` 消除概览 / 应用详情重复表单；概览页动作拆分到 `OverviewController` / `rememberHealthSync`；`SettingsRepository` 服务连接后后台推送、`clearOverride` 更新同步戳；开启 `shrinkResources`，lint 清零，补配置 / 诊断 / 仓库单测 |
| 功能缺陷修复（v1.4.3） | `StepMode.REPLACE` 新流从 0 计起，真实计数大于 m 时仍上报固定 m；`REWRITE + FULL` 下虚拟传感器监听器同样获得合成步数 / IMU；远端偏好写入串行化到单并发 IO 队列消除旧快照覆盖；Health Connect 删除失败中止、插入失败按上次成功计划恢复；诊断命令 8 秒超时；状态写入 2 秒节流合并；detector 首步与 counter 静默期重复计步修正 |
| 安全默认 | 所有应用默认关闭（`enabled = false`），在 LSPosed 作用域之外还需显式开启默认开关或单应用开关才会改写；旧版已写入 `default.on=true` 的用户配置不受影响 |
| 完整工程化 | Gradle 9.7.1 构建、60 项 JVM 单测、lint 0 error / 0 warning、R8 压缩与资源裁剪、GitHub Actions CI 与 release 流程；OPPO Pad 3（Android 16 / LSPosed 2.2.2）真机端到端验证通过（见 [docs/device-verification.md](docs/device-verification.md)） |

## 界面与设计体系

设置界面完全由真实原生组件驱动，而不是换色模拟：

| 皮肤（`ApkUiStyle`） | 原生组件库（经 apkuikit 0.11.0 桥接） | 视觉要点 |
| --- | --- | --- |
| `COUI` | [COUI-Kit](https://github.com/itoseo/COUI-Kit) 17.0.1（`coui-material3` / `coui-icons`，MPL-2.0） | ColorOS 连续圆角、凝光表面、弹性按压 |
| `MIUIX` | [Miuix](https://github.com/compose-miuix-ui/miuix) 0.9.4（`miuix-ui` / `miuix-preference` / `miuix-icons`，Apache-2.0） | HyperOS 大圆角卡片、响应曲线与触感 |
| `MOCHI` | [Mochi Compose](https://github.com/feice11/mochi) 0.5.0（`mochi-compose` / `mochi-ios` / `mochi-icons`，Apache-2.0） | iOS 26 液态玻璃、真实 `MochiListRow` / `MochiSwitch` / `MochiSheet` / `MochiDropdown` |
| `MATERIAL` | AndroidX Material 3 1.5.0 | 原生 `ListItem` / `Switch` / `FilledTonalButton` / `DropdownMenu` |

三个页签共用一套组件桥接（来自 `com.github.uuapi:apkuikit:0.11.0`，四种原生库由 apkuikit 以 `api` 传递依赖，无需单独声明）：

- **概览**：连接状态、目标总数 / 生效数、默认 `m` / `dailyLimit`、默认策略开关（默认关闭）、模式 / 抖动 / 跨天归零 / 截止时间、配置通道（Settings.Secure 发布、复制 / 导入 JSON）、诊断（读取目标状态 / 复制日志）、Health Connect 同步、策略分布波线图。
- **应用**：按策略分组的目标应用列表、搜索、单应用详情编辑（开关 / 模式 / 步数基数 / 上限 / 截止时间 / 恢复默认）。
- **外观**：皮肤、配色模式、主色种子、调色板样式、颜色规格、对比度、磨砂玻璃底栏、关于与项目链接。

> 页面由 apkuikit 的 `ApkUiKitTheme`、`ApkUiScaffold`、`GroupCard`、`PageColumn`、`SettingsSwitchRow`、`SettingsActionRow`、`FolkDropdownRow`、`KeyColorSwatch`、`FloatingCapsuleBar`、`FirstRunGuide`、`WaveChart`、`StatusTag`、`Pill` 搭建，并采用 `ListDetailTemplate`、`AboutTemplate`、`StyleSearchField`、`StyleFilterChipRow`、`StyleStepper`、`StyleSlider`、`ActionBottomSheet`、`ConfirmDialog`、`ApkUiNotice`、`ToastHost`、`ApkUiState` / `AsyncContent`、`SettingsCategoryGrid`、`SegmentedTabs`，以及 `SpotlightCard`、`ClickSparkBox`、`AuroraBackground`、`MovingBorderBox`、`DotGridBackground`、`GradientText`、`ShimmerText`、`AnimatedNumber` 等动效组件；皮肤切换通过 `movableContentOf` 保留页签、滚动位置与引导状态。全部素材采用清单见 [docs/design-system.md](docs/design-system.md)。

更多实现说明见 [docs/design-system.md](docs/design-system.md)。

## 工作原理

```mermaid
flowchart LR
    subgraph APP["设置 App · io.github.uuapi.sporteditor"]
        UI["Compose UI<br/>COUI · MIUIX · Mochi · Material"] --> REPO["SettingsRepository<br/>本地 SharedPreferences"]
        UI --> SVC["XposedServiceHelper"]
        REPO -->|"每次写入镜像"| REMOTE["libxposed RemotePreferences<br/>group = sporteditor"]
        SVC --> REMOTE
    end

    subgraph TARGET["目标应用进程 (作用域内)"]
        MOD["SportEditorModule<br/>onPackageReady"] --> RC["RemoteConfig<br/>远程偏好 + Settings.Secure"]
        RC --> ENGINE["StepEngine<br/>纯函数步数算法"]
        MOD --> SH["SensorHooks<br/>dispatchSensorEvent / registerListener"]
        MOD --> WX["WeChatHook<br/>stepcounter.cfg"]
        MOD --> ALI["AlipayHook<br/>dailyCount / readDailyStep"]
        ENGINE --> SH
        ENGINE --> ALI
        ENGINE --> WX
    end

    REMOTE -. "LSPosed 同步" .-> RC
```

### Hook 策略与处理链路

| 策略 | 目标数 | 入口 | 行为 |
| --- | --- | --- | --- |
| `SENSOR` | 26 | `dispatchSensorEvent(int, float[], int, long)` | `REWRITE`：按 handle→type 改写计步值（`STEP_COUNTER`/`STEP_DETECTOR`），`simulate != off` 时同步替换 IMU / 气压样本；`REPLACE`：仅在启用且处于时间窗内时阻断真实步数事件（`simulate != off` 也阻断真实 IMU），由 `StepDelivery` 按活动节律 + 每日预算合成事件直投 listener；关闭或过截止时间后放行真实事件 |
| `SENSOR_LISTENER` | 3 | 上述 + `registerListener*` 监听器注册表 | QQ / 钉钉 / OPPO 健康同样被监听器注册表接管，可随时切到 `REPLACE` 模式 |
| `WECHAT` | 1 | 上述 + `WeChatStepHook` + `WeChatHook` | 优先 Hook 微信 `SportUtil` getter 与 `MMSportStepDetector`/`PushSportStepDetector`；兜底改写 `MicroMsg/{MM,PUSH_,}stepcounter.cfg` |
| `ALIPAY` | 1 | `SyncRequestBuilder.dailyCount(int)`、`PedometerAgent.readDailyStep()` | 06:00 之后把小于 `max` 的参数 / 返回值直接抬升为 `max` |

### 步数算法（T3 每日预算）

`StepEngine.transformDaily`（纯 Kotlin，无 Android 依赖；连同配置编解码、仓库、诊断解析、健康计划及各模块测试共 60 项 JVM 单测覆盖）：

- **四种模式**：
  - `MULTIPLY`：`dayStart + 原始增量 × m`
  - `ADD`：`dayStart + 原始增量 + m`
  - `AUTO`：每个事件 `+m`
  - `REPLACE`：固定上报 `m`（受每日预算约束）
- **每日预算**：`dailyLimit + dailyJitter(epochDay, seed)`，抖动由日期哈希得到、同一天稳定；`STEP_DETECTOR` 按增量事件处理。
- **不回跳**：跨天把 `lastReported` 作为新一天起点；设备重启（`elapsedRealtime` 变小）或原始值回退时通过 `rawDeltaOffset` 保留已累计增量；降低预算时数值冻结但不回退。
- **时间窗**：`Calendar.HOUR_OF_DAY >= end_time` 时停止改写；`end_time = 24` 表示全天。
- **持久化**：`DailyStateStore` 把状态写入目标应用私有 `SharedPreferences("sporteditor_state")`，带 schema 版本。

更细的协议见 [docs/hook-protocol.md](docs/hook-protocol.md)；T1–T8 的移植说明见 [docs/hook-porting-guide.md](docs/hook-porting-guide.md)。

## 目标应用

| 策略 | 应用 |
| --- | --- |
| `WECHAT` | 微信 `com.tencent.mm`（专属：`SportUtil` getter + `MMSportStepDetector` / `PushSportStepDetector`） |
| `ALIPAY` | 支付宝 `com.eg.android.AlipayGphone` |
| `SENSOR_LISTENER` | 钉钉 `com.alibaba.android.rimet`、QQ `com.tencent.mobileqq`、OPPO 健康 `com.heytap.health`（专属：`SportHealthDataAPI` 数据引擎） |
| `SENSOR` | 华为运动健康 `com.huawei.health`（专属：`SportBasicInfo` getter）、悦动圈 `com.yuedong.sport`（专属：`ServiceAutoStep.onStepDetectAdd`）、拼多多 `com.xunmeng.pinduoduo`、WalkMonkey `com.qsmy.walkmonkey`、平安健康 `com.pa.health`、乐动力 `cn.ledongli.ldl`、平安 PAPD `com.pingan.papd`、三星健康 `com.sec.android.app.shealth`、咕咚 `com.codoon.gps`、春雨计步器 `me.chunyu.Pedometer`、平安人寿 `com.pingan.lifeinsurance`、微博 `com.sina.weibo`、学习强国 `cn.xuexi.android`、乐心健康 `gz.lifesense.weidong`、运动圈 `com.yundongquan.sya`、SG Home `cn.lnts.android.sghome`、博瑞健康 `com.borui.gsjk`、Runner `co.runner.app`、My Pedometer `com.my.mypedometer`、抖音极速版 `com.ss.android.ugc.aweme.lite`、Keep `com.gotokeep.keep`、小米运动健康 `com.xiaomi.hm.health`、淘宝 `com.taobao.taobao`、京东 `com.jingdong.app.mall`、运动世界校园 `com.zjwh.android_wh_physicalfitness`（仅通用传感器链路）、体适能 `com.bxkj.student`（仅通用传感器链路） |

完整清单与顺序同时维护在：

- `app/src/main/java/io/github/uuapi/sporteditor/target/TargetCatalog.kt`
- `app/src/main/resources/META-INF/xposed/scope.list`（libxposed 静态作用域）
- `app/src/main/res/values/arrays.xml`（旧版 Xposed 管理器兼容）

三处一致性由 `TargetCatalogTest` 守卫。

## 安装与使用

1. 准备已安装 **LSPosed（libxposed API 102）** 的 Android 12+ 设备（Android 12 = API 31）。
2. 安装 `app-release.apk`（见 [Releases](https://github.com/uuapi/sporteditor/releases)）。
3. 在 LSPosed 管理器中启用「运动修改器」，确认作用域已勾选目标应用（模块声明了静态作用域，共 31 个）。目标应用**默认关闭**，需在 App 内打开默认开关或逐应用开启后才会改写。
4. 强停并重新打开目标应用。
5. 打开「运动修改器」：
   - 概览页顶部显示 **模块已连接 LSPosed** 表示远程偏好已绑定；
   - 在「概览」调整默认参数，或在「应用」里为单个应用保存独立配置；
   - 修改会立即写入远程偏好并同步到目标进程，无需重启模块。
6. 如需在远程偏好不可用时仍生效（如重启后未打开设置 App）：在「概览 → 配置通道」点击「发布配置到 Settings.Secure」，或执行 `su -c "settings put secure sporteditor_config '<配置 JSON>'"`（该键任意应用可读，Hook 侧 1 秒缓存）。
7. 如需排查，可在 LSPosed 日志或 `adb logcat -s SportEditor` 中筛选 `SportEditor`。

> 首次启动会展示三页引导（`FirstRunGuide`），之后可在外观页在 COUI / MIUIX / Mochi / Material 四套皮肤间切换。

## 构建

要求：

- JDK 17+（CI 使用 21）
- Android SDK：`platforms;android-37.2`、`build-tools;37.0.0`（apkuikit / COUI-Kit / Miuix 抬高编译 SDK）
- Gradle 9.7.1（仓库自带 wrapper）

```bash
# 本地配置 SDK 路径（不要提交）
echo "sdk.dir=/path/to/android-sdk" > local.properties

./gradlew :app:testDebugUnitTest   # 60 项 JVM 单测
./gradlew :app:lintDebug           # Android lint
./gradlew :app:assembleDebug       # Debug APK
./gradlew :app:assembleRelease     # R8 压缩后的 Release APK（约 5 MB）
```

Release 签名（可选）：通过环境变量或 `local.properties` 提供，四项同时配置或全部留空：

| 环境变量 | local.properties | 说明 |
| --- | --- | --- |
| `SPORTEDITOR_STORE_FILE` | `sporteditor.storeFile` | 密钥库路径 |
| `SPORTEDITOR_STORE_PASSWORD` | `sporteditor.storePassword` | 密钥库密码 |
| `SPORTEDITOR_KEY_ALIAS` | `sporteditor.keyAlias` | 密钥别名 |
| `SPORTEDITOR_KEY_PASSWORD` | `sporteditor.keyPassword` | 密钥密码（缺省同库密码） |

未配置时 Release 包回退为 debug 签名并打印警告，仅用于本地验证。

版本号可由 `SPORTEDITOR_VERSION_CODE` / `SPORTEDITOR_VERSION_NAME` 或 `-Psporteditor.versionCode` / `-Psporteditor.versionName` 覆盖；默认 `10 / 1.4.3`（与 `module.prop` 一致）。

### 远程偏好键

`group = "sporteditor"`：

| 键 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `m` | Int | `100` | 基数 / 倍率 / 固定值（`REPLACE` 允许到 1,000,000） |
| `max` | Int | `80000` | 单值上限 / 默认预算 |
| `auto` | Bool | `true` | 旧模式字段；`mode` 缺省时映射为 AUTO / MULTIPLY |
| `on` | Bool | `false`（v1.2.0 起） | 是否改写；旧配置里已有的 `true` 继续生效 |
| `end` | Int | `23` | 截止小时（0–24） |
| `mode` | String | 继承 `auto` | `multiply` / `add` / `auto` / `replace` |
| `delivery` | String | `rewrite` | `rewrite` 改值 / `replace` 接管事件源 |
| `dailyLimit` | Int | 同 `max` | 每日预算 |
| `jitter` | Int | `100` | 每日随机额度上限（0 关闭） |
| `cadence` | Int | `0` | 接管模式步频上限（步/分钟，0 = 随活动节律在 46–104 间自动变化） |
| `dailyReset` | Bool | `false` | `true` 时跨天从 0 重新累计；`false` 延续昨日上报值不回跳 |
| `simulate` | String | `off` | `off` / `imu` / `full`（虚拟传感器 + IMU） |
| `pref_sync_time` | Long | — | 最近一次写入时间戳 |

每个键同时支持 `default.<key>` 与 `app.<pkg>.<key>`；目标应用有任意 `app.<pkg>.*` 时优先使用，否则回退 `default.*`。
读取优先级：libxposed 远程偏好 > `Settings.Secure`（key `sporteditor_config`，1s TTL）> 内置默认值；解析结果再按 500ms 内存快照缓存。`Settings.Secure` 的 JSON 结构为 `{ "default": {...}, "apps": { "<pkg>": {...} } }`，字段与上表去掉前缀后同名，可通过设置页一键发布。

## 仓库结构

```text
sporteditor/
├── app/
│   ├── build.gradle                     # AGP 9.1 · Kotlin 2.4 · apkuikit 0.11.0 · libxposed 102
│   ├── proguard-rules.pro               # 保留模块入口与 Hook 类
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml      # Activity + 旧版 Xposed meta-data
│       │   ├── java/io/github/uuapi/sporteditor/
│       │   │   ├── SportEditorApp.kt    # ApkUiKit.initialize()
│       │   │   ├── core/                # StepConfig · StepModes · StepEngine · ConfigKeys · ConfigCodec · ConfigJson · ActivityRhythm · HealthSessionPlanner · HandleTypeMap · ImuSynth
│       │   │   ├── module/              # SportEditorModule · RemoteConfig（SecureConfigSource）· SecureConfigPublisher · Diagnostics · TargetContext · ModuleLog
│       │   │   ├── hook/                # SensorHooks · SensorRegistry · StepSource · StepDelivery · VirtualSensorProvider · SelfHiding · DailyStateStore · WeChatHook · AlipayHook · HookInstaller
│       │   │   │   └── target/          # YueDongHook · WeChatStepHook · HuaweiHealthHook · OppoHealthHook · TargetHooks
│       │   │   ├── health/              # HealthConnectWriter（T6）
│       │   │   ├── target/              # TargetApp · TargetCatalog（31 个目标 · 4 个专属 Hook）
│       │   │   └── ui/                  # MainActivity（ApkUiScaffold 外壳）· SportEditorTileService · SettingsRepository · Toast（LocalToastHost）· UrlOpener · screens（Overview · Apps · Appearance · About）· components（StepperRow · SliderRow · StatTile）
│       │   ├── resources/META-INF/xposed/  # module.prop · java_init.list · scope.list
│       │   └── res/                     # 字符串、主题、向量图标
│       └── test/java/…                  # StepEngineTest · DailyStepEngineTest · RhythmAndHealthTest · TargetCatalogTest · SupportTest
├── docs/                                # 架构 · Hook 协议 · 移植指南 · 设计体系 · 来源说明 · 真机验证
├── .github/                             # CI、Release、Issue 模板
├── update.json                          # LSPosed 仓库更新清单
├── CHANGELOG.md
├── CONTRIBUTING.md
├── LICENSE（GPL-3.0）
└── NOTICE
```

## 兼容性

- **系统**：Android 12+（`minSdk 31`），`targetSdk 35`，`compileSdk 37.2`。
- **框架**：LSPosed / libxposed API 102；旧版 Xposed 管理器仅能识别模块，无法加载 libxposed 模块。
- **架构**：纯 Kotlin / JVM 代码，无自带 native 库，全 ABI 通用。
- **目标应用版本**：传感器 Hook 依赖框架稳定类名 `SystemSensorManager$SensorEventQueue` 与字段 `mSensorsEvents`；支付宝、微信 Hook 依赖其 SDK / 文件格式，应用大版本更新后可能失效，欢迎反馈。

### 已知限制

- 默认关闭：`StepConfig.enabled` 默认 `false`，需在 App 内开启默认开关或单应用开关；旧版配置中已显式写入 `default.on=true` 的不受影响。
- libxposed remote preferences 在部分实现中是内存态：设备重启后、在打开设置 App 之前，目标进程会回退到默认参数；打开 App 后会自动重新推送全部本地设置（`SettingsRepository.pushAll`）。可在「概览 → 配置通道」把当前配置发布到 `Settings.Secure`（key `sporteditor_config`，root `settings put`）作为不依赖远程偏好的兜底；目标应用通过 ContentResolver 免权限读取，Hook 侧 1 秒缓存。
- 活动节律与每日预算是**统计意义上的拟真**：不包含定位/位移数据，无法满足按「配速 / 步频 / 轨迹 / 环境」多维交叉审计的校园跑平台（如运动世界校园的 native 点位校验、人脸抽检、服务端轨迹审计）；新增的运动世界校园、体适能仅启用通用传感器 Hook，不保证通过其风控。
- 微信专属 Hook 绑定了 8.0.72–8.0.80 的混淆类名（`com.tencent.mm.plugin.sport.model.{c0,g,m}`），版本变化时自动退回通用传感器 Hook 与文件补丁。
- 华为模型层 Hook 需要类 `SportBasicInfo` 存在；OPPO 数据引擎 Hook 为版本相关的尽力而为实现，两者失败时都不影响通用传感器 Hook。
- 虚拟传感器（`simulate = full`）依赖反射填充 `Sensor` 字段，个别 ROM 可能不生效并自动回退真实传感器；mock Sensor 使用通用硬件命名（如 LSM6DSO / BMP390），不包含模块标识；`SensorRegistry` 会对 mock `Sensor` 的 `registerListener` 放行并接入合成事件流。
- Health Connect 需要 Android 14+ 或已安装 Health Connect，且用户授予 `WRITE_STEPS` 权限；写入值为默认预算 + 当日抖动（固定值模式取 `m`），按活动时段分片，写后可回读当日总步数。
- 诊断功能（读取目标状态、抓取日志）与配置发布到 `Settings.Secure` 依赖 root（`su`）；无 root 时提示失败，不影响远程偏好主通道。
- 快捷设置磁贴切换的是「默认启用」开关，已单独配置的应用覆盖不受影响；磁贴服务需要系统支持 QS_TILE（Android 7+ 均支持）。
- `SelfHiding` 仅过滤 Java 层包列表与 `Throwable.getStackTrace`，不处理 native 检测、`Thread.getAllStackTraces()`、`/proc` 扫描、设备指纹以及直接 `getPackageInfo` 查询；属于降低风险的轻量措施。
- 已在 OPPO Pad 3（Android 16 / API 36，LSPosed 2.2.2 / API 102）用测试目标 `com.my.mypedometer` 完成核心链路真机验证（注入、透传、REWRITE、REPLACE + 活动节律 + 每日预算 + 50Hz IMU / 气压、虚拟传感器注册、关闭恢复、自隐藏列表过滤）；v1.4.0 界面重构与 v1.4.2 文案/结构优化另在 OPD2415 上完成四皮肤切换、双栏列表详情、工具面板、诊断骨架/通知、确认弹窗、Toast、关于页、许可弹窗与滑杆/步进器冒烟验证；详见 [docs/device-verification.md](docs/device-verification.md)。Health Connect 写入、依赖 root 的 `Settings.Secure` 发布 / 诊断、快捷磁贴点击、配置剪贴板导入导出与专属 Hook 尚未真机覆盖。

## 许可与致谢

- **源码来源**：[YiuChoi/SportEditor](https://github.com/YiuChoi/SportEditor)（原作者蔡小木，2016）——本项目的 Hook 思路、目标应用与参数模型源于该同名仓库，原仓库未附 LICENSE 文件，详见上方「源码来源」与 [docs/provenance.md](docs/provenance.md)。
- **界面组件**：[uuapi/apkuikit](https://github.com/uuapi/apkuikit)（GPL-3.0）及其使用的 COUI-Kit（MPL-2.0）、Miuix（Apache-2.0）、Mochi Compose（Apache-2.0）、MaterialKolor（Apache-2.0）、Liquid（Apache-2.0）等。
- **运行框架**：LSPosed / libxposed API 102（Apache-2.0）。

本项目新增代码与文档以 **GPL-3.0** 发布，第三方组件许可与完整归属见 [NOTICE](NOTICE)。

> 本项目仅供学习 Xposed / LSPosed Hook 技术与 Compose 多设计体系集成，请勿用于违反目标应用服务条款、绕过付费或保险理赔等场景。
