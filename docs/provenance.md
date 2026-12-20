# 来源说明（Provenance）

## 上游源码

| 项目 | 内容 |
| --- | --- |
| 仓库 | [YiuChoi/SportEditor](https://github.com/YiuChoi/SportEditor)（yuchoi 的同名仓库） |
| 说明 | 「SportEditor 运动修改器 —— 一个通过修改传感器数据进行运动数据修改的 Xposed 模块」 |
| 作者 | 蔡小木（YiuChoi），仓库创建于 2016-02-16，最后提交 2017-08-18 |
| 原始技术栈 | Java、Xposed API 82（`de.robv.android.xposed`）、AppCompat、`compileSdk 25` |
| 原始包名 | `name.caiyao.sporteditor`（`MainHook.java` 位于 `name.caiyao.tencentsport`） |
| 原始版本 | `versionName 1.2.11` / `versionCode 130`（以 `app/build.gradle` 为准） |
| 许可证 | 原仓库**未包含 LICENSE 文件** |

原仓库的核心文件：

- `app/src/main/java/name/caiyao/tencentsport/MainHook.java`：`IXposedHookLoadPackage` + `IXposedHookZygoteInit`，Hook `SystemSensorManager$SensorEventQueue.dispatchSensorEvent`，按目标包名操作计步 / 加速度传感器事件，并对微信、支付宝使用专属逻辑。
- `SettingFragment.java` / `SettingsActivity.java`：模块设置页面。
- `res/xml/preference.xml`：偏好项定义。

## 发布版 APK 交叉验证

除上游源码外，本仓库还参考了「运动修改器 2.5.1」（`name.caiyao.sporteditor`）发布包的静态分析结果
（`rea_work/运动修改器_2.5.1_APK分析报告.md`），用于补全：

- 29 个目标应用及顺序（`xposed_scope`）；
- `m` / `max` / `is_auto` / `is_on` / `end_time` 配置字段的默认值与语义；
- 微信 `MicroMsg/*stepcounter.cfg` 文件路径、支付宝 `dailyCount` / `readDailyStep` Hook 点；
- 加速度计三相位扰动与自动阶梯 `value + m × n` 的精确算法。

## 保留自上游的部分

- **核心思路**：通过 Hook 框架传感器事件（`dispatchSensorEvent`）改写加速度计与计步数据，使目标应用在静止时也持续计步。
- **目标应用清单**：微信、QQ、悦动圈、乐动力、平安、咕咚、微博、支付宝等，以及后续 2.5.1 中的华为 / 小米 / OPPO / 三星健康、Keep、拼多多、淘宝、京东、学习强国等共 29 个。
- **策略划分**：通用传感器 Hook、微信计步文件改写、支付宝计步 SDK Hook。
- **参数模型**：`m`（步数基数 / 倍率）、`max`（上限）、`is_auto`（自动阶梯 / 倍率）、`is_on`（开关）、`end_time`（截止小时）。
- **模块定位与名称**：「运动修改器 / SportEditor」，模块入口在 Xposed / LSPosed 中启用后对作用域内应用生效。

## 本仓库的重写与增强

| 方面 | 上游 `YiuChoi/SportEditor` | 本仓库 `uuapi/sporteditor` |
| --- | --- | --- |
| 包名 | `name.caiyao.sporteditor` | `io.github.uuapi.sporteditor` |
| 框架 | Xposed API 82（已停止维护） | libxposed API 102（LSPosed 现代 API） |
| 语言 | Java | Kotlin 2.4（AGP 9.1，JVM 17） |
| 界面 | AppCompat + Preference | Jetpack Compose，apkuikit 0.11.0 的 COUI / MIUIX / Mochi / Material 四套原生皮肤 |
| 配置同步 | Xposed 传统偏好与广播 | 本地 `SharedPreferences` 权威源 + libxposed remote preferences（`XposedServiceHelper`），连接后 `pushAll()` 重放 |
| 策略实现 | 集中在 `MainHook.java` | 拆分 `SensorHooks` / `WeChatHook` / `AlipayHook` / `HookInstaller`，新增 `SENSOR_LISTENER`（`registerListener` 监听器替换） |
| 算法 | 多目标共用一个静态 `count` 字段 | `StepEngine` 纯函数：阶梯 / 倍率 / 上限 / 时间窗 / 加速度计相位，独立计数器，14 项 JVM 单测 |
| 健壮性 | Hook 回调内直接操作 | 所有反射与回调 fail-open，异常仅记日志；daemon 线程命名并随进程退出 |
| 工程化 | 单模块 Gradle 脚本 | CI、Release 工作流、R8 规则、Issue 模板、`update.json`、三份设计文档 |

## 许可证与署名

- 上游 `YiuChoi/SportEditor` **没有 LICENSE 文件**，因此本项目不声称拥有上游代码的版权；原始思路、目标列表与参数模型归原作者蔡小木所有，并在 README、NOTICE 与设置界面「关于 → 源码来源」中署名。
- 本仓库新增的 Kotlin / Compose 代码、文档与工程配置按 **GPL-3.0** 发布（同时受 `uuapi/apkuikit` 的 GPL-3.0 依赖约束）。
- 若原作者对复用方式或署名有异议，请提交 Issue，我们会及时调整署名、补充许可信息或移除相关衍生内容。

## 相关链接

- 上游仓库：https://github.com/YiuChoi/SportEditor
- ApkUiKit：https://github.com/uuapi/apkuikit
- COUI-Kit：https://github.com/itoseo/COUI-Kit
- Mochi Compose：https://github.com/feice11/mochi
- Miuix：https://github.com/compose-miuix-ui/miuix
- libxposed API：https://github.com/libxposed/api
