# 真机验证记录（v1.3.1）

- 日期：2026-12-20 / 21（Asia/Shanghai）
- 设备：OPPO Pad 3（型号 `OPD2415`，`OP6190L1`），ColorOS / Android 16（API 36），arm64-v8a
- 框架：LSPosed 2.2.2 (7954)，libxposed API 102，`remote=true`
- 测试目标：`com.my.mypedometer`（最小 Java 计步 App，位于工作区 `rea_work/test_target`，不随仓库发布），实现与目标 App 相同的用法：
  - `getDefaultSensor` 枚举并注册 `TYPE_STEP_COUNTER` / `TYPE_STEP_DETECTOR` / `TYPE_ACCELEROMETER` / `TYPE_PRESSURE`；
  - 主 listener 同时注册 counter + accel（压力同样走主 listener），**独立 detector listener** 单独注册 `TYPE_STEP_DETECTOR`；
  - 所有事件写入 logcat（tag `TestTarget`），并探测包列表与栈帧泄漏（`HIDE` 日志）。
- 为在本地凌晨测试活动节律，临时把设备时区切到 `America/New_York`（11:43，午间活动窗），测试后已恢复 `Asia/Shanghai`，并恢复默认关闭、卸载测试目标。

> 设备上 31 个目标应用均未安装，因此以目录内的 `com.my.mypedometer` 作为端到端测试目标；微信 / 支付宝 / 悦动圈 / 华为 / OPPO 专属 Hook 未在真机覆盖。

## 1. 结果总览

| 项目 | 结果 | 关键证据 |
| --- | --- | --- |
| 管理 App 安装与启动 | ✅ | 首次引导、概览、应用列表、详情页在平板 COUI 皮肤下正常渲染，无崩溃 |
| LSPosed 连接与远程偏好 | ✅ | 概览显示「模块已连接 LSPosed」；切换默认开关后 `生效中 31 → 0`，列表摘要同步为「已停用」 |
| 模块注入与 Hook 安装 | ✅ | `module loaded api=102 framework=LSPosed 2.2.2 remote=true`；`dispatchSensorEvent hooks=1`；`listener mapping hooks register=1 unregister=1`；`virtual sensor hooks installed=4`；`SelfHiding package filters=16 / stack trace filters=1` |
| 默认关闭（透传） | ✅ | `DISCOVER type=6 -> null`；真实 `counter=0.0`、`detector=1.0`、`accel ≈ (3.06, -0.06, 9.23)`，无合成事件 |
| REWRITE 改写 + 持久化 | ✅ | 默认启用后 detector 值由 `1.0` 变为统一流上报值；目标私有 `sporteditor_state.xml` 生成 `com.my.mypedometer.-2.*`（schema 3，`lastReported` / `day` / `baseline` 等） |
| REPLACE 阻断 + 活动节律 + 每日预算 | ✅ | 真实 counter / detector 初始事件不再送达；合成 counter `101, 201, 301, …`，间隔约 0.84s（午间窗约 71 步/分），detector 独立 listener 每步收到 `1.0`；状态 `budget=80001`（预算 80000 + 抖动 1）、`autoCount` 与 `lastReported` 同步增长；进程重启后数值从 29301 继续到 29401…，不回跳 |
| REPLACE 下真实 IMU 阻断 + 合成 50Hz | ✅ | 加速度计样本变为 `ImuSynth` 形态（如 `(0.38, 1.07, 10.03)`、`(0.51, 0.99, 10.09)`），约 50Hz 投递 |
| 虚拟传感器 + 气压（T5） | ✅ | 设备无气压计，`getDefaultSensor(6)` 返回 `BMP390 Pressure`（STMicroelectronics）；修复 mock 注册放行后 `REGISTER type=6 ok=true`，压力事件 50Hz（n=1/50/100 时间戳间隔 20ms，约 `1008.10 hPa` 缓慢变化，与 altitude 换算一致） |
| 关闭单应用覆盖（恢复透传） | ✅ | 关闭「启用此应用」并保存后：`type=6` 恢复 `null`、无压力/合成事件；真实 counter `0.0`、detector `1.0`、accel `≈ (3.17, 0.06, 9.21)` 恢复直达 |
| 自隐藏（SelfHiding） | ⚠️ 部分 | `getInstalledPackages(0)` / `getInstalledApplications(0)` 查找 `io.github.uuapi.sporteditor` 命中 0（测试目标已声明 `<queries>`）；栈探针匹配模块 / xposed 帧为 0；**直接 `getPackageInfo` 仍可见**（仅过滤列表与 `getStackTrace`，已在 README 说明） |
| 单应用覆盖持久性 | ✅ | 概览显示「1 个已自定义」，重启目标后覆盖仍生效；「恢复默认」后列表全部「已停用」 |

## 2. 真机发现并修复的问题

1. **`StepSource` 计数边界**（v1.3.1）：
   - 首帧 counter 事件仅作基线，直接返回硬件原始值（`REPLACE` 固定值模式除外），避免基线事件额外 `+m`；
   - detector 在 counter 权威 2 秒窗口内被忽略时直接返回上次上报值，不再触发 `AUTO` 的 `+m`（此前同一物理步会被 counter 与 detector 各计一次）；
   - counter 重复值不推进状态；进程重启后静默采用新的硬件基线，不把目标进程停止期间的真实步数算入改写/合成增量。
2. **mock Sensor 注册被框架拒绝**（v1.3.1）：
   - 实测 `getDefaultSensor(6)` 能返回 `BMP390 Pressure`，但 `registerListener` 返回 `false`，导致虚拟气压/IMU 收不到数据；
   - 修复：`VirtualSensorProvider.isMock()` 标识 mock 实例；`SensorRegistry` 在 `registerListenerImpl` 对 mock 返回 `false` 时仍注册到 `StepDelivery` 并返回 `true`。修复后压力事件以 50Hz 送达 listener。

## 3. 已修复但仍需注意

- 设备 `pm grant` / `pm clear` 受 ROM 限制（shell 无 `GRANT_RUNTIME_PERMISSIONS` / `CLEAR_APP_USER_DATA`），测试 App 通过在应用内 `requestPermissions` + 系统弹窗完成授权；普通用户安装时应在 App 内引导授权。
- 真机验证时设备本地为凌晨（活动节律的睡眠时段 23:30–06:30 合法地不产步），因此通过临时切换时区到白天窗口验证节律；恢复时区后未再对白天窗口做重复验证（纯函数 `ActivityRhythmTest` 已覆盖全天分钟）。
- 直接 `getPackageInfo("io.github.uuapi.sporteditor")` 仍可查到模块包；`SelfHiding` 目前只过滤 `PackageManager` 列表类查询与 `Throwable.getStackTrace()`，不覆盖 `Thread.getAllStackTraces()`、native / `/proc` 与设备指纹。

## 4. 未在真机覆盖

| 项目 | 原因 |
| --- | --- |
| Health Connect 写入 / 回读 | 会向测试设备健康 Connect 写入伪造步数记录，未在用户设备执行；逻辑由 JVM 单测（`HealthSessionPlannerTest`）覆盖 |
| `Settings.Secure` 发布、`诊断 → 读取目标状态 / 复制日志` | 依赖 `su`；测试环境 adb shell 无可用 `su`（LSPosed 守护进程以 root 运行，但未向 shell/应用暴露 `su`） |
| 快捷设置磁贴点击 | 未在系统 QS 面板中手动添加磁贴 |
| 配置 JSON 复制 / 剪贴板导入 | 未做真机交互验证 |
| 应用专属 Hook（微信/支付宝/悦动圈/华为/OPPO 等） | 设备未安装这些目标应用 |
| `dailyReset` 跨天真机行为 | 仅单元测试覆盖；未做跨日时钟切换验证 |

## 5. 复现用测试目标

测试目标源码位于工作区 `rea_work/test_target`（应用 ID `com.my.mypedometer`，不属于本仓库发布内容），构建命令：

```bash
cd rea_work/test_target
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

首次启动在系统弹窗允许「身体活动数据」，然后在 LSPosed 管理器启用本模块并勾选 Test Pedometer，即可通过 `adb logcat -s TestTarget SportEditor` 复现上表。

## 6. v1.4.0 界面重构真机冒烟（OPD2415）

在同一台 OPPO Pad 3（OPD2415，Android 16 / API 36，LSPosed 2.2.2 / API 102）上安装 v1.4.0(7) 后，对基于 apkuikit 0.11.0 重构的设置界面做了交互冒烟（不涉及 Hook 链路，Hook 验证见 §1–§3）：

| 项目 | 结果 |
| --- | --- |
| 四套皮肤切换 | ✅ COUI / MIUIX / Mochi / Material 之间切换并重启进程后保持；状态栏图标明暗随 `LocalAppDark` 更新 |
| `ApkUiScaffold` 外壳 | ✅ 标题 / 副标题随页签与选中应用变化；应用详情与关于页出现返回箭头；内容区 900dp 居中限宽；右上角「默认启用」快捷开关可用 |
| 概览 Hero 动效 | ✅ `ClickSparkBox` + `SpotlightCard` + `AuroraBackground` + `ApkUiAvatar` + `GradientText` + `ShimmerText` + `StatusTag` / `Pill` 正常渲染，无闪退 |
| 快捷入口 | ✅ `SettingsCategoryGrid` 四项（目标应用 / 外观皮肤 / 配置工具 / 健康同步）可点击并跳转对应页签或动作 |
| 指标 | ✅ 宽屏四列一行；`AnimatedNumber` 在首次进入与数值变化时滚动计数（31 / 100 / 80000） |
| `StyleStepper` / `StyleSlider` | ✅ 概览与详情步进器工作；`StyleSlider`（每日抖动 / 步频上限 / 截止时间）可拖动并更新数值文本 |
| `ApkUiPullRefresh` | ⚠️ 仅确认不干扰滚动与布局，未在设备上完成下拉刷新手势的截图取证 |
| `ActionBottomSheet` 工具面板 | ✅ 六个 `SheetAction` 正常展开；「读取目标状态」无 root 时经 `AsyncContent` + `SkeletonList` 转到 `ApkUiNotice` 提示「没有已启用的目标应用」 |
| `ConfirmDialog` | ✅ 「恢复默认」弹出破坏性确认（实际删除微信覆盖配置）；开源许可弹窗正常 |
| `ToastHost` | ✅ 保存配置后底部出现皮肤化提示「已保存 微信 的配置」（应用内，非系统 Toast） |
| `ListDetailTemplate` | ✅ 宽屏左 340dp 列表 + 右详情双栏；选中微信后右侧展示参数卡与策略卡；列表项显示策略徽标与「已自定义 / 已停用」摘要；窄屏切换逻辑由模板承担（未单独在窄窗口验证） |
| `StyleSearchField` / `StyleFilterChipRow` | ✅ 搜索框与「全部 / 4 类策略」筛选胶囊正常渲染；筛选与搜索状态由 `rememberSaveable` 保留（未逐项做输入法回车验证） |
| `MovingBorderBox` 外观预览 | ✅ 外观页顶部预览卡显示当前皮肤 / 配色 / 调色板 / 对比度 / 磨砂底栏 |
| `AboutTemplate` | ✅ 应用头像、名称、版本、描述、项目主页 / 源码来源 / 组件库链接与「开源许可」行完整渲染 |
| `SegmentedTabs` + `DotGridBackground` + `WaveChart` | ✅ 两种统计口径可切换，图例 `Pill` 随之更新；终版图表内层加 `surfaceContainerLow` 面板后在点阵背景上复测通过 |
| 崩溃 | ✅ `logcat -b crash` 无记录 |

> 说明：设备上的 `pm clear` / `pm grant` 受 ROM 限制（见 §3），因此界面冒烟产生的本地状态（如皮肤选择、默认基数临时变动）通过应用内操作与重装恢复；如需完全干净的初始状态，可在系统设置中清除应用数据。
