# Changelog

本文件遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 格式，版本号遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。

## [未发布]

### 文档
- 新增 [docs/hook-porting-guide.md](docs/hook-porting-guide.md)「可移植文档：步数 Hook 新技术移植指南」：汇总 2026 年同类项目的 8 项可移植技术（T1 handle→type 映射、T2 监听器接管与合成事件直投、T3 每日预算计数、T4 应用专属 Hook、T5 虚拟传感器与 IMU、T6 Health Connect、T7 libxposed 102 工程细节、T8 配置通道），附代码骨架、落点文件、配置键表、测试矩阵与移植检查清单。
- README 增加移植指南入口。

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
