# 运动修改器 · SportEditor

[![Android CI](https://github.com/uuapi/sporteditor/actions/workflows/android.yml/badge.svg)](https://github.com/uuapi/sporteditor/actions/workflows/android.yml)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![libxposed API](https://img.shields.io/badge/libxposed-API%20102-6f42c1.svg)](https://github.com/libxposed/api)
[![minSdk](https://img.shields.io/badge/minSdk-31-3ddc84.svg)](#兼容性)
[![UI](https://img.shields.io/badge/UI-COUI%20%C2%B7%20Miuix-ff6a00.svg)](docs/design-system.md)

> 基于 **LSPosed libxposed API 102** 的运动计步改装模块，包名 `io.github.uuapi.sporteditor`。
> 界面直接复刻 [uuapi/uikit](https://github.com/uuapi/uikit) 的 **COUI（ColorOS 风格）** 与 **Miuix（HyperOS 风格）** 两套原生 Compose 组件库，并沿用其 `AppearanceSettings` + MaterialKolor 配色管线。

---

## 源码来源

**本项目源码来源于 yuchoi 的同名仓库：[YiuChoi/SportEditor](https://github.com/YiuChoi/SportEditor)**（「SportEditor 运动修改器」，作者蔡小木，2016-02-16 创建，Java + Xposed API 82，`applicationId` 同为 `name.caiyao.sporteditor`）。

本仓库是在原项目源码与设计之上的现代化复刻，对应关系如下：

| 维度 | 原仓库 `YiuChoi/SportEditor` | 本仓库 `uuapi/sporteditor` |
| --- | --- | --- |
| 包名 | `name.caiyao.sporteditor` | `io.github.uuapi.sporteditor` |
| 框架 | Xposed API 82（`de.robv.android.xposed`） | LSPosed libxposed API 102（`io.github.libxposed`） |
| 语言 / 界面 | Java + AppCompat | Kotlin + Jetpack Compose（COUI / Miuix，来自 `uuapi/uikit`） |
| 配置同步 | Xposed 传统偏好与广播 | 本地 `SharedPreferences` + libxposed remote preferences（`XposedServiceHelper`） |
| 目标与策略 | 传感器 `dispatchSensorEvent` Hook、加速度计 / 计步器改写、微信计步文件、支付宝计步 SDK | 沿用同一思路与 29 个目标应用，拆分为 `SENSOR` / `SENSOR_LISTENER` / `WECHAT` / `ALIPAY` 四类策略 |
| 参数模型 | `m` / `max` / `is_auto` / `is_on` / `end_time` | `StepConfig(m, max, auto, enabled, endHour)`，语义一致并做归一化 |

补充说明：

- 除原仓库源码外，本仓库还参考了「运动修改器 2.5.1」发布版 APK 的静态分析结果（详见 `rea_work/运动修改器_2.5.1_APK分析报告.md`），用于补全目标应用清单与配置语义。
- **许可提示**：原仓库 `YiuChoi/SportEditor` **未随附 LICENSE 文件**。本仓库对上游作者蔡小木及原项目致以感谢；本仓库新增的 Kotlin / Compose 代码、文档与工程配置按 **GPL-3.0** 发布（同时受 `uuapi/uikit` 的 GPL-3.0 依赖约束）。若原作者对复用或署名方式有异议，请通过 Issues 联系，我们会及时调整署名或移除相关衍生内容。
- 更详细的来源梳理、保留内容与重写内容见 [docs/provenance.md](docs/provenance.md)。

---

## 功能

| 能力 | 说明 |
| --- | --- |
| 29 个目标应用 | 微信、支付宝、QQ、钉钉、华为运动健康、小米运动健康、OPPO 健康、三星健康、Keep、悦动圈、乐动力、咕咚、拼多多、淘宝、京东、微博、学习强国、平安系、抖音极速版等 |
| 传感器 Hook | 拦截 `SystemSensorManager$SensorEventQueue.dispatchSensorEvent`，改写加速度计与计步器事件值，并按 100ms 节拍注入合成事件 |
| 监听器替换 | 对 QQ / 钉钉 / OPPO 健康额外替换 `SensorManager.registerListener` 的 `SensorEventListener` |
| 微信计步文件 | 传感器 Hook 之外，改写 `MicroMsg/` 下的 `stepcounter.cfg` 等序列化计步文件 |
| 支付宝计步 SDK | Hook `SyncRequestBuilder.dailyCount(int)` 与 `PedometerAgent.readDailyStep()`，从 06:00 起把上报步数抬升到上限 |
| 精细参数 | 每个应用可单独设置基数 `m`、上限 `max`、自动阶梯 / 倍率、开关、截止小时 `end_time` |
| 远程偏好同步 | 设置 App 通过 `XposedServiceHelper` 写入 libxposed remote preferences，免重启同步到目标进程 |
| 双皮肤设置界面 | COUI / Miuix 一键切换，支持配色模式、15 个主色种子、9 种调色板、3 档对比度、磨砂玻璃底栏 |
| 完整工程化 | Gradle 9.7.1 构建、14 项 JVM 单测、lint、R8 release 构建、GitHub Actions CI 与 release 流程 |

## 界面与设计体系

设置界面完全由真实原生组件驱动，而不是换色模拟：

| 皮肤（`UiStyle`） | 原生组件库 | 视觉要点 |
| --- | --- | --- |
| `COUI` | [COUI-Kit](https://github.com/itoseo/COUI-Kit) 17.0.1（`coui-material3` / `coui-icons`，MPL-2.0） | ColorOS 连续圆角、凝光表面、弹性按压 |
| `MIUIX` | [Miuix](https://github.com/compose-miuix-ui/miuix) 0.9.4（`miuix-ui` / `miuix-preference` / `miuix-icons`，Apache-2.0） | HyperOS 大圆角卡片、响应曲线与触感 |

三个页签共用一套组件桥接（来自 `com.github.uuapi:uikit:0.5.3`）：

- **概览**：连接状态、目标总数 / 生效数、默认 `m` / `max`、默认策略开关、阶梯 / 倍率模式、策略分布波线图。
- **应用**：按策略分组的目标应用列表、搜索、单应用详情编辑（开关 / 模式 / 步数基数 / 上限 / 截止时间 / 恢复默认）。
- **外观**：皮肤、配色模式、主色种子、调色板样式、颜色规格、对比度、磨砂玻璃底栏、关于与项目链接。

> 页面骨架使用 uikit 的 `UiKitTheme`、`GroupCard`、`PageColumn`、`SettingsSwitchRow`、`SettingsActionRow`、`FolkDropdownRow`、`KeyColorSwatch`、`FloatingCapsuleBar`、`FirstRunGuide`、`WaveChart`、`StatusTag`、`Pill` 等组件；皮肤切换通过 `movableContentOf` 保留页签、滚动位置与引导状态。

更多实现说明见 [docs/design-system.md](docs/design-system.md)。

## 工作原理

```mermaid
flowchart LR
    subgraph APP["设置 App · io.github.uuapi.sporteditor"]
        UI["Compose UI<br/>COUI / Miuix"] --> REPO["SettingsRepository<br/>本地 SharedPreferences"]
        UI --> SVC["XposedServiceHelper"]
        REPO -->|"每次写入镜像"| REMOTE["libxposed RemotePreferences<br/>group = sporteditor"]
        SVC --> REMOTE
    end

    subgraph TARGET["目标应用进程 (作用域内)"]
        MOD["SportEditorModule<br/>onPackageLoaded"] --> RC["RemoteConfig<br/>读取 default.* / app.&lt;pkg&gt;.*"]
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

### 三套 Hook 策略

| 策略 | 目标数 | 入口 | 行为 |
| --- | --- | --- | --- |
| `SENSOR` | 24 | `dispatchSensorEvent(int, float[], int, long)` | 加速度计（type 1）：循环 ×10 / ×100 / ×1000 并偏移 y、z；计步器 / 步数检测（type 18、19）：按配置改写 `values[0]`；后台线程每 100ms 在拿到队列引用后向 handle 5 注入 `{n, 0, 0}` |
| `SENSOR_LISTENER` | 3 | 上述 + `SensorManager.registerListener(...)` | 对 `STEP_COUNTER` / `STEP_DETECTOR` 把监听器替换为包装器，接管 `onSensorChanged` |
| `WECHAT` | 1 | 上述 + `WeChatHook` | 守护线程每 5s 读取 `MicroMsg/{MM_stepcounter.cfg, PUSH_stepcounter.cfg, stepcounter.cfg}` 中的序列化数字并回写 |
| `ALIPAY` | 1 | `SyncRequestBuilder.dailyCount(int)`、`PedometerAgent.readDailyStep()` | 06:00 之后把小于 `max` 的参数 / 返回值直接抬升为 `max` |

### 步数算法

`StepEngine`（纯 Kotlin，无 Android 依赖，14 项单测覆盖）：

- **自动阶梯**（`auto = true`）：第 n 个事件 `value + m × n`，若结果不超过 `max` 则写入并令 `n ← n + 1`，否则保持原值并把阶梯归零。
- **倍率放大**（`auto = false`）：`value × m`，不超过 `max` 才采用，否则保持原值。
- **时间窗**：`Calendar.HOUR_OF_DAY >= end_time` 时停止改写；`end_time = 24` 表示全天。
- **禁用 / 非法值**：`enabled = false` 或 `m < 1` 时不改写。

与原模块的差异（有意改进）：

1. 加速度计计数、步数阶梯、合成事件计数拆成三个独立计数器，不再共用一个字段导致相互干扰。
2. 合成事件注入仅在 `auto = true` 时运行，且 `tick` 超过 `max` 后归零，避免 100ms 一次的数值无限增长。
3. 所有 Hook 回调内的异常被捕获并记录日志，不会向目标应用抛出。

更细的协议见 [docs/hook-protocol.md](docs/hook-protocol.md)；同类项目新 Hook 方法与本仓库的移植路线见 [docs/hook-porting-guide.md](docs/hook-porting-guide.md)。

## 目标应用

| 策略 | 应用 |
| --- | --- |
| `WECHAT` | 微信 `com.tencent.mm` |
| `ALIPAY` | 支付宝 `com.eg.android.AlipayGphone` |
| `SENSOR_LISTENER` | 钉钉 `com.alibaba.android.rimet`、QQ `com.tencent.mobileqq`、OPPO 健康 `com.heytap.health` |
| `SENSOR` | 华为运动健康 `com.huawei.health`、悦动圈 `com.yuedong.sport`、拼多多 `com.xunmeng.pinduoduo`、WalkMonkey `com.qsmy.walkmonkey`、平安健康 `com.pa.health`、乐动力 `cn.ledongli.ldl`、平安 PAPD `com.pingan.papd`、三星健康 `com.sec.android.app.shealth`、咕咚 `com.codoon.gps`、春雨计步器 `me.chunyu.Pedometer`、平安人寿 `com.pingan.lifeinsurance`、微博 `com.sina.weibo`、学习强国 `cn.xuexi.android`、乐心健康 `gz.lifesense.weidong`、运动圈 `com.yundongquan.sya`、SG Home `cn.lnts.android.sghome`、博瑞健康 `com.borui.gsjk`、Runner `co.runner.app`、My Pedometer `com.my.mypedometer`、抖音极速版 `com.ss.android.ugc.aweme.lite`、Keep `com.gotokeep.keep`、小米运动健康 `com.xiaomi.hm.health`、淘宝 `com.taobao.taobao`、京东 `com.jingdong.app.mall` |

完整清单与顺序同时维护在：

- `app/src/main/java/io/github/uuapi/sporteditor/target/TargetCatalog.kt`
- `app/src/main/resources/META-INF/xposed/scope.list`（libxposed 静态作用域）
- `app/src/main/res/values/arrays.xml`（旧版 Xposed 管理器兼容）

三处一致性由 `TargetCatalogTest` 守卫。

## 安装与使用

1. 准备已安装 **LSPosed（libxposed API 102）** 的 Android 12+ 设备（Android 12 = API 31）。
2. 安装 `app-release.apk`（见 [Releases](https://github.com/uuapi/sporteditor/releases)）。
3. 在 LSPosed 管理器中启用「运动修改器」，确认作用域已勾选目标应用（模块声明了静态作用域，默认 29 个）。
4. 强停并重新打开目标应用。
5. 打开「运动修改器」：
   - 概览页顶部显示 **模块已连接 LSPosed** 表示远程偏好已绑定；
   - 在「概览」调整默认参数，或在「应用」里为单个应用保存独立配置；
   - 修改会立即写入远程偏好并同步到目标进程，无需重启模块。
6. 如需排查，可在 LSPosed 日志或 `adb logcat -s SportEditor` 中筛选 `SportEditor`。

> 首次启动会展示三页引导（`FirstRunGuide`），之后可在外观页切换 COUI / Miuix 皮肤。

## 构建

要求：

- JDK 17+（CI 使用 21）
- Android SDK：`platforms;android-37.2`、`build-tools;37.0.0`（COUI-Kit / Miuix 抬高编译 SDK）
- Gradle 9.7.1（仓库自带 wrapper）

```bash
# 本地配置 SDK 路径（不要提交）
echo "sdk.dir=/path/to/android-sdk" > local.properties

./gradlew :app:testDebugUnitTest   # 14 项 JVM 单测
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

版本号可由 `SPORTEDITOR_VERSION_CODE` / `SPORTEDITOR_VERSION_NAME` 或 `-Psporteditor.versionCode` / `-Psporteditor.versionName` 覆盖；默认 `2 / 1.0.1`（与 `module.prop` 一致）。

### 远程偏好键

`group = "sporteditor"`：

| 键 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `default.m` / `app.<pkg>.m` | Int | `100` | 步数基数 / 倍率 |
| `default.max` / `app.<pkg>.max` | Int | `80000` | 步数上限 |
| `default.auto` / `app.<pkg>.auto` | Bool | `true` | `true` 自动阶梯，`false` 倍率 |
| `default.on` / `app.<pkg>.on` | Bool | `true` | 是否改写 |
| `default.end` / `app.<pkg>.end` | Int | `23` | 截止小时（0–24） |
| `pref_sync_time` | Long | — | 最近一次写入时间戳 |

目标应用读取时优先 `app.<pkg>.m`（不存在则回退 `default.*`）。

## 仓库结构

```text
sporteditor/
├── app/
│   ├── build.gradle                     # AGP 9.1 · Kotlin 2.4 · uikit 0.5.3 · libxposed 102
│   ├── proguard-rules.pro               # 保留模块入口与 Hook 类
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml      # Activity + 旧版 Xposed meta-data
│       │   ├── java/io/github/uuapi/sporteditor/
│       │   │   ├── SportEditorApp.kt    # UiKit.initialize()
│       │   │   ├── core/                # StepConfig · StepEngine · ConfigKeys · ConfigCodec
│       │   │   ├── module/              # SportEditorModule · RemoteConfig · ModuleLog
│       │   │   ├── hook/                # SensorHooks · WeChatHook · AlipayHook · HookInstaller
│       │   │   ├── target/              # TargetApp · TargetCatalog（29 个目标）
│       │   │   └── ui/                  # MainActivity · SettingsRepository · screens · components
│       │   ├── resources/META-INF/xposed/  # module.prop · java_init.list · scope.list
│       │   └── res/                     # 字符串、主题、向量图标
│       └── test/java/…                  # StepEngineTest · TargetCatalogTest
├── docs/                                # 架构 · Hook 协议 · 移植指南 · 设计体系 · 来源说明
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

- libxposed remote preferences 在部分实现中是内存态：设备重启后、在打开设置 App 之前，目标进程会回退到默认参数；打开 App 后会自动重新推送全部本地设置（`SettingsRepository.pushAll`）。
- 微信计步文件格式随版本变化，`WeChatHook` 仅在能读出 Java 序列化数字对象时生效。
- 合成事件注入使用原模块沿用的 handle `5`，在传感器槽位不同的设备上可能无效，不影响正常传感器改写。

## 许可与致谢

- **源码来源**：[YiuChoi/SportEditor](https://github.com/YiuChoi/SportEditor)（原作者蔡小木，2016）——本项目的 Hook 思路、目标应用与参数模型源于该同名仓库，原仓库未附 LICENSE 文件，详见上方「源码来源」与 [docs/provenance.md](docs/provenance.md)。
- **界面组件**：[uuapi/uikit](https://github.com/uuapi/uikit)（GPL-3.0）及其使用的 COUI-Kit（MPL-2.0）、Miuix（Apache-2.0）、MaterialKolor（Apache-2.0）等。
- **运行框架**：LSPosed / libxposed API 102（Apache-2.0）。

本项目新增代码与文档以 **GPL-3.0** 发布，第三方组件许可与完整归属见 [NOTICE](NOTICE)。

> 本项目仅供学习 Xposed / LSPosed Hook 技术与 Compose 多设计体系集成，请勿用于违反目标应用服务条款、绕过付费或保险理赔等场景。
