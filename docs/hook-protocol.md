# Hook 协议与算法

> 对应 v1.2.0(4)。配置通道、活动节律与 Health Connect 分片为本版本修订内容。

## 1. Remote preferences 协议

group：`sporteditor`（`ConfigKeys.GROUP`）

| 键模式 | 类型 | 缺省 | 写入方 | 读取方 |
| --- | --- | --- | --- | --- |
| `default.m` / `app.<pkg>.m` | Int | `100` | SettingsRepository | RemoteConfig |
| `default.max` / `app.<pkg>.max` | Int | `80000` | SettingsRepository | RemoteConfig |
| `default.auto` / `app.<pkg>.auto` | Boolean | `true` | SettingsRepository | RemoteConfig |
| `default.on` / `app.<pkg>.on` | Boolean | **`false`**（v1.2.0 起） | SettingsRepository | RemoteConfig |
| `default.end` / `app.<pkg>.end` | Int | `23` | SettingsRepository | RemoteConfig |
| `default.mode` / `app.<pkg>.mode` | String | 由 `auto` 推导 | SettingsRepository | RemoteConfig |
| `default.delivery` / `app.<pkg>.delivery` | String | `rewrite` | SettingsRepository | RemoteConfig |
| `default.dailyLimit` / `app.<pkg>.dailyLimit` | Int | 同 `max` | SettingsRepository | RemoteConfig |
| `default.jitter` / `app.<pkg>.jitter` | Int | `100` | SettingsRepository | RemoteConfig |
| `default.cadence` / `app.<pkg>.cadence` | Int | `0` | SettingsRepository | RemoteConfig |
| `default.simulate` / `app.<pkg>.simulate` | String | `off` | SettingsRepository | RemoteConfig |
| `pref_sync_time` | Long | — | SettingsRepository | 外部调试 |

归一化范围：`m ∈ [1, 10000]`（`REPLACE` 模式允许到 `1,000,000`），`max ∈ [1000, 1000000]`，`dailyLimit ∈ [100, 1000000]`，`jitter ∈ [0, 1000]`，`cadence ∈ [0, 240]`，`end ∈ [0, 24]`。

存在性判定：`app.<pkg>.m != 0` 视为该应用有独立覆盖。

## 2. 配置来源优先级（T8，v1.2.0 修订）

1. **libxposed remote preferences**（`sporteditor` group，由设置 App 写入，`pref_sync_time` 为同步时间戳）；
2. **`Settings.Secure`** key `sporteditor_config`：JSON 文档 `{ "default": {...}, "apps": { "<pkg>": {...} } }`，字段与远程偏好去掉前缀后同名；
   - 设置 App 通过 root `settings put secure sporteditor_config '<json>'` 发布（`SecureConfigPublisher`，概览页可一键发布并回读校验）；
   - 目标进程用 `Settings.Secure.getString(contentResolver, "sporteditor_config")` 读取，无需权限、跨 SELinux 域；`SecureConfigSource` 1 秒 TTL 缓存，无 Context 或解析失败时不缓存失败结果，下一次事件重试；
3. **内置默认值** `StepConfig.DEFAULT`（`enabled = false`）。

`RemoteConfig` 对解析结果再做 500ms 内存快照缓存，避免每个传感器事件重复读偏好。旧版 `/data/local/tmp/sporteditor_config.json` 方案已移除：目标进程是 `untrusted_app`，在 SELinux 下读不到 `shell_data_file`。

## 3. 步数改写算法

### 3.1 旧接口 `StepEngine.nextStep`（保留兼容与单测）

自动模式按阶梯 `value + m × counter`，超 `max` 归零；倍率模式 `value × m` 超 `max` 保持原值；`enabled = false`、`m < 1` 或 `hour >= endHour` 时不改写。

### 3.2 每日预算变换 `StepEngine.transformDaily`（T3）

`transformDaily(raw, config, previous, epochDay, elapsedRealtime, hour, incremental, seed)`：

1. 未启用 / 超出时间窗 / 非法值：原样返回，并返回以当前 `raw` 为基线的新状态（便于重新启用）。
2. 首次使用：`dayStartReported = lastReported = baselineRaw = lastRaw = raw`。
3. 跨天（`epochDay` 变化）：`dayStartReported = lastReported`（超过 `MAX_ABSOLUTE_COUNTER = 1e7` 则归零），`baselineRaw = raw`，`rawDeltaOffset = 0`。
4. 预算：`dailyLimit + dailyJitter(jitter, epochDay, seed)`，`dailyJitter` 为日期 + 种子的稳定哈希。
5. 重启（`elapsedRealtime` 变小）或原始值回退：`rawDeltaOffset += (lastRaw - baselineRaw)`，`baselineRaw = lastRaw = raw`，保留已累计增量与上报值。
6. 原始增量：`STEP_DETECTOR`（`incremental = true`）取 `raw`；`STEP_COUNTER` 取 `rawDeltaOffset + (raw - baselineRaw)`。
7. 上报值：
   - `MULTIPLY`：`dayStart + 增量 × m`（detector：`lastReported + raw × m`）
   - `ADD`：`dayStart + 增量 + m`（detector：`lastReported + raw + m`）
   - `AUTO`：`lastReported + m`
   - `REPLACE`：`m`
   - 最终 `min(candidate, dayStart + budget)` 且 `>= lastReported`（只增不减）。
8. 持久化：`DailyStateStore` 写入目标应用 `SharedPreferences("sporteditor_state")`，key 前缀 `<pkg>.<type>.`，schema = 3；`type` 为传感器类型，合成接管流使用 `-1`。

## 4. 传感器 Hook（`SensorHooks` / `SensorRegistry` / `StepDelivery`）

### 4.1 handle → type 映射（T1）

- Hook `SystemSensorManager` 所有 `registerListener*` / `unregisterListener*`；
- 主映射来自注册钩子：反射 `Sensor.getHandle()` 建立 `handle → type`，同时把 `(listener, sensor, handler)` 交给 `StepDelivery`；
- 兜底一：`queue.mManager.mHandleToSensor[handle].type`；兜底二：`queue.mSensorsEvents.get(handle).sensor.type`；
- `unregisterListener(listener, sensor)` 按 Sensor 实例移除；仅当同类型只剩一条时退回按类型匹配。

### 4.2 `dispatchSensorEvent` 流程

1. 解析 `handle`、`values`，`registry.typeOf` 得到传感器类型；只处理计步（18/19）与 IMU（加速度计 1、陀螺仪 4、旋转矢量 11、气压 6）。
2. 读取 `RemoteConfig` 当前配置与小时，计算 `active = StepEngine.isActive(cfg, hour)`（即 `enabled && m >= 1 && hour < endHour`）。
3. `delivery == REPLACE`：
   - 非活动：不拦截，真实事件原样通过；
   - 活动且为计步：`suppress = true`，计数器事件记录硬件基线 `observeHardwareCounter(values[0])`，返回 `null` 阻断真实事件；
   - 活动且为 IMU 且 `simulate != off`：同样阻断真实事件（改由 50Hz 合成流投递）；`simulate == off` 时 IMU 真实事件通过。
4. `delivery == REWRITE`：
   - 非活动：原样通过；
   - 计步：`transformDaily` 改写 `values[0]`（`STEP_DETECTOR` 走 `incremental = true`），变化/跨天时写回 `DailyStateStore`；
   - IMU 且 `simulate != off`：在活动 burst 内用 `ImuSynth` 替换加速度计 / 陀螺仪 / 旋转矢量 / 气压样本，静息块保留真实值。

### 4.3 合成事件流（T2 / T5）

`StepDelivery`：

- 注册表 `IdentityHashMap<SensorEventListener, MutableList<Subscription(listener, sensor, handler)>>`；
- **步数**：主线程定时器按 `ActivityRhythm.cadenceAt(epochMinute, minuteOfDay, seed, capCadence)` 给出的步频（0 = 静息）逐事件驱动；纯静息时按分钟边界（最长 5s）唤醒；
  - 每产生 1 个合成步，`syntheticRaw += 1`，`raw = (硬件基线 ?: 0) + syntheticRaw`；
  - 以 `transformDaily` 计算上报值（与 REWRITE 同一预算/模式/抖动逻辑），状态持久化为 `DailyStateStore` 的 `-1` 键；
  - 首次接管若本应用已有 REWRITE 状态，则以其 `lastReported` 作为新起点（新预算），避免数值回跳；进程重启或硬件基线晚到时重锚 `baselineRaw`，只把合成步计入增量；
  - 同一 listener 同时注册 counter 与 detector 只投一帧（counter 优先）；counter 帧携带上报累计值，detector 帧携带 `1.0`。
- **IMU**：独立 `HandlerThread("SportEditorImu")`，20ms（50Hz）；`simulate != off` 时合成加速度计 / 陀螺仪 / 旋转矢量 / 气压（`ImuSynth.pressure` 随海拔按标准大气压换算）；非活动或无监听时降频到 250ms 轮询。
- 事件通过反射的 `SensorEvent(int)` 构造并投递到 listener 注册时的 `Handler`（缺省主线程），异常按 listener 隔离。

## 5. 虚拟传感器（T5，`simulate = full`）

- Hook `SensorManager` / `SystemSensorManager` 的 `getDefaultSensor(int)`（含 wakes 重载）与 `getSensorList(int)`；
- 仅当原结果为 `null` / 空列表且目标类型属于计步、加速度计、陀螺仪、旋转矢量、气压时，返回反射创建的 mock `Sensor`；
- 名为通用硬件命名（`Step Counter Sensor`、`LSM6DSO Accelerometer`、`BMP390 Pressure` 等），厂商 `STMicroelectronics` / `Bosch`，不包含模块标识。

## 6. 微信文件 Hook（`WeChatHook`）

- 目录：`<applicationInfo.dataDir>/MicroMsg/`；文件：`MM_stepcounter.cfg`、`PUSH_stepcounter.cfg`、`stepcounter.cfg`。
- 启动后延迟 3s 进入循环，每 5s 执行一次；仅当 `StepEngine.isActive` 时处理。
- 读取 Java 序列化数字对象，按 `mode` 计算新值（`MULTIPLY`：`× m`；`ADD`/`AUTO`：`+ m`；`REPLACE`：`m`），`after == before` 或 `after > dailyLimit` 时跳过，按原数字类型回写。

## 7. 支付宝 Hook（`AlipayHook`）

- `com.alibaba.health.pedometer.intergation.rpc.SyncRequestBuilder.dailyCount(int)`：`hour >= 6 && isActive && arg0 < max` 时用 `max` 替换参数；
- `com.alibaba.health.pedometer.core.datasource.PedometerAgent.readDailyStep()`：返回值 `< max` 时返回 `max`；
- 类或方法不存在时只记录警告，不抛异常。

## 8. 应用专属 Hook（T4）

| 应用 | 目标 | 说明 |
| --- | --- | --- |
| 悦动圈 | `com.yuedong.sport.controller.stepdetect.ServiceAutoStep.onStepDetectAdd(int, long, long)` | `args[0] = min(step × m, max)`，不修改 `st/et` |
| 微信 | `com.tencent.mm.plugin.sport.model.c0` 的 0 参 int/long getter；`...model.g`、`...model.m` 的 `onSensorChanged` | getter 值需在 100..300000 才处理；getter 命中后不再改 detector 事件 |
| 华为健康 | `com.huawei.hwcloudmodel.model.unite.SportBasicInfo` 中名字含 `step` 的 0 参数字 getter | 返回 `config.max`；停用时清理 `files/mmkv`、`mmkv` 下的 `10000/10100/20012/20015/xiaomi_step` 及 `.crc` |
| OPPO 健康 | `com.heytap.databaseengine.api.SportHealthDataAPI.insertSportHealthData` | 对参数对象调用 `setSteps(int/long)` 抬升到 `config.max`（版本相关，尽力而为） |

## 9. 活动节律与 Health Connect

- `ActivityRhythm`：每 4 分钟一个块，按本地分钟落入窗口概率（06:30–09:00 55%、11:30–14:00 60%、17:00–22:30 65%、09:00–11:30 22%、14:00–17:00 25%、其余 0）决定 burst；burst 内步频 46–104 步/分，受 `cadence` 上限约束；首分钟有 75% 热身系数；同（epochMinute, seed）结果确定。`impliedSpeedMps`：步频 < 140 时步幅 0.66–0.80m，≥ 140 时 1.10–1.34m。
- `HealthSessionPlanner.plan(totalSteps, dayStartMillis, nowMillis)`：按 95 步/分估算所需活动分钟，拆成 1–16 段（每段 6–70 分钟，两次会话间留空档），从 06:30 起排布且结束不晚于 `now`；步数按会话时长比例分配、余数并入末段并保证每段 ≥ 1；凌晨或窗口极短时退化为一条短会话。
- `HealthConnectWriter`：写入目标 = 固定值模式取 `m`，否则 `dailyLimit + dailyJitter(jitter, today, "health")`；每条记录带 `clientRecordId = sporteditor-<epochDay>-<index>`；写入前按已存 record id 与昨日/今日 client id 清理旧记录；写入后 `COUNT_TOTAL` 回读。

## 10. 日志

- tag：`SportEditor`；scope 前缀：`SportEditorModule`、`HookInstaller`、`SensorHooks`、`StepDelivery`、`SensorRegistry`、`VirtualSensor`、`TargetContext`、`TargetHooks`、`WeChatHook`、`AlipayHook`。
- 同时写入 `logcat` 与 libxposed 日志（LSPosed 管理器中可见）。

## 11. v1.3.0 修订：统一改写流、自隐藏、诊断与跨天归零

- **统一改写流** `StepSource`（REWRITE）：`virtualRaw` 由 counter 增量推进（`raw - lastCounterRaw`；首帧以硬件值初始化），detector 仅在距上次 counter 事件 ≥ 2s 时按 `values[0]` 推进，避免同一监听同时注册两种传感器时双计。`transformDaily` 以 `virtualRaw` 计算一次，结果同时写回 counter / detector 的 `values[0]`，状态持久化到 `DailyStateStore` key `-2`。进程重启后将 `virtualRaw` 锚回上日 `lastRaw`，重启期间的真实步数不计入合成增量。
- **跨天归零**：`transformDaily` 跨天分支在 `cfg.dailyReset == true` 时令 `dayStartReported = lastReported = 0`（默认仍沿用昨日 `lastReported`，超过 1e7 归零）。
- **自隐藏** `SelfHiding`：Hook `ApplicationPackageManager` 返回 `List` 的包/应用/Intent 查询方法，过滤 `packageName == io.github.uuapi.sporteditor`；Hook `Throwable.getStackTrace()`，移除类名以 `io.github.uuapi.sporteditor`、`io.github.libxposed`、`de.robv.android.xposed` 开头或包含 `LSPHooker` / `LSPosed` / `XposedBridge` 的帧。
- **诊断** `Diagnostics`：`su -c` 读取 `/data/data/<pkg>/shared_prefs/sporteditor_state.xml`（解析 `name="<pkg>.<type>.(lastReported|day)"`）与 `logcat -d -t 400 -s SportEditor`。
- **配置导入导出**：`ConfigJson.parseDocument` 解析 `{default, apps}`；`SettingsRepository.importConfigJson` 校验 `default` 存在后整体替换（仅保留目录内包）并镜像远程偏好；`exportConfigJson` 即 `configJson()`。
- **快捷磁贴**：`SportEditorTileService` 点击切换 `default.on`，绑定 `XposedServiceHelper` 后即时同步。

## 12. v1.3.1 真机验证修订

- **`StepSource` 基线 / 去重**：首个 counter 事件作为基线直接返回硬件原始值（`REPLACE` 模式仍走 `transformDaily`）；detector 在 counter 权威 2s 窗口内被忽略时直接返回 `state.lastReported`，不触发 `AUTO` 的 `+m`；counter 原始值未变不推进；进程重启后首个 counter 静默采用新的硬件基线，不统计进程停止期间的真实步数。
- **mock Sensor 注册**：`SystemSensorManager.registerListenerImpl` 对 `VirtualSensorProvider` 创建的 mock `Sensor` 返回 `false` 时，`SensorRegistry` 仍调用 `StepDelivery.register(listener, mockSensor, handler)` 并把结果改为 `true`；合成 IMU / 气压（`simulate != off`）按 50Hz 投递到该 listener。
- 真机验证矩阵与限制见 [device-verification.md](device-verification.md)。
