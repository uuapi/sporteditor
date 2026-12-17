# Hook 协议与算法

## 1. Remote preferences 协议

group：`sporteditor`（`ConfigKeys.GROUP`）

| 键模式 | 类型 | 缺省 | 写入方 | 读取方 |
| --- | --- | --- | --- | --- |
| `default.m` | Int | `100` | SettingsRepository | RemoteConfig |
| `default.max` | Int | `80000` | SettingsRepository | RemoteConfig |
| `default.auto` | Boolean | `true` | SettingsRepository | RemoteConfig |
| `default.on` | Boolean | `true` | SettingsRepository | RemoteConfig |
| `default.end` | Int | `23` | SettingsRepository | RemoteConfig |
| `app.<packageName>.m` | Int | — | SettingsRepository（存在性判定用 `m > 0`） | RemoteConfig |
| `app.<packageName>.max` | Int | — | SettingsRepository | RemoteConfig |
| `app.<packageName>.auto` | Boolean | — | SettingsRepository | RemoteConfig |
| `app.<packageName>.on` | Boolean | — | SettingsRepository | RemoteConfig |
| `app.<packageName>.end` | Int | — | SettingsRepository | RemoteConfig |
| `pref_sync_time` | Long | — | SettingsRepository | 外部调试 |

归一化范围：`m ∈ [1, 10000]`，`max ∈ [1000, 1000000]`，`end ∈ [0, 24]`。

## 2. 步数改写算法（`StepEngine.nextStep`）

输入：当前事件值 `value`、配置 `cfg`、阶梯计数 `counter`、当前小时 `hour`。

```text
if !cfg.enabled or cfg.m < 1 or hour >= cfg.endHour:
    return (value, counter)                     # 不改写

if cfg.auto:
    candidate = value + cfg.m * max(counter, 0)
    if candidate <= cfg.max:
        return (candidate, counter + 1)
    else:
        return (value, 0)                       # 触顶：保持原值并重置阶梯
else:
    scaled = value * cfg.m
    if scaled <= cfg.max:
        return (scaled, counter)
    else:
        return (value, 0)
```

与原模块 `z1.*$c.beforeHookedMethod` 的行为一致；差异仅在于不再与加速度计计数共用字段。

## 3. 加速度计扰动（`StepEngine.applyAccel`）

`tick` 从 1 开始递增，按 `tick` 取模循环三种变换：

| 条件 | 变换 |
| --- | --- |
| `tick % 3 == 0` | `x ×= 100`，`y -= 10` |
| `tick % 2 == 0` | `x ×= 1000`，`y -= 5`，`z -= 20` |
| 其他 | `x ×= 10`，`y -= 15`，`z += 20` |

数组长度小于 3 时不做任何修改。

## 4. 传感器 Hook

### 4.1 `dispatchSensorEvent`

- 目标类：`android.hardware.SystemSensorManager$SensorEventQueue`（由目标包 `defaultClassLoader` 加载）。
- 方法：`dispatchSensorEvent(int handle, float[] values, int accuracy, long timestamp)`。
- 字段：`mSensorsEvents`（`SparseArray<SensorEvent>`），反射 `setAccessible(true)` 缓存。
- 回调流程：
  1. `handle = chain.getArg(0)`，`values = chain.getArg(1)`；
  2. 从 `mSensorsEvents.get(handle)` 取 `SensorEvent`，读取 `sensor.type`；
  3. 读取 `RemoteConfig.forPackage(pkg)` 与当前小时，调用 `StepEngine.isActive`；
  4. `TYPE_ACCELEROMETER` → 记录 `queue = chain.thisObject`，`accelTick++`，`applyAccel(values, tick)`；
  5. `TYPE_STEP_COUNTER` / `TYPE_STEP_DETECTOR` → `nextStep(values[0], ...)`，回写 `values[0]` 与 `stepCounter`；
  6. 无论是否改写，最终 `chain.proceed()` 调用原方法。

### 4.2 `registerListener`（`SENSOR_LISTENER` 策略）

- 方法：`android.hardware.SensorManager.registerListener(SensorEventListener, Sensor, int)`。
- 当 `Sensor.type` 为 `TYPE_STEP_COUNTER(19)` 或 `TYPE_STEP_DETECTOR(18)` 时，用 `StepListenerWrapper` 包装原监听器并通过 `chain.proceed(arrayOf(wrapper, sensor, arg2))` 传入。
- 包装器在 `onSensorChanged` 中改写 `event.values[0]` 后转发给原监听器；`onAccuracyChanged` 直接转发。

### 4.3 合成事件注入

- 仅在 `SENSOR`、`SENSOR_LISTENER`、`WECHAT` 策略下启动。
- 依赖：`state.queue` 必须已被首次加速度计事件写入（与原模块一致）。
- 循环：每 100ms 检查 `isActive` 且 `cfg.auto == true`；`syntheticTick++`，超过 `cfg.max` 归零；反射调用
  `dispatchSensorEvent(5, floatArrayOf(tick, 0f, 0f), 3, System.currentTimeMillis())`。

## 5. 微信文件 Hook（`WeChatHook`）

- 目录：`<applicationInfo.dataDir>/MicroMsg/`。
- 文件：`MM_stepcounter.cfg`、`PUSH_stepcounter.cfg`、`stepcounter.cfg`。
- 启动后延迟 3s 进入循环，每 5s 执行一次；仅当 `StepEngine.isActive` 时处理。
- 对每个文件：
  1. `ObjectInputStream.readObject()`，结果必须是 `Number`；
  2. `after = auto ? before + m : before * m`；`after == before` 或 `after > max` 时跳过；
  3. 按原数字类型（Int / Long / Short / Byte / Float / Double）回写 `ObjectOutputStream.writeObject`。

## 6. 支付宝 Hook（`AlipayHook`）

- `com.alibaba.health.pedometer.intergation.rpc.SyncRequestBuilder.dailyCount(int)`：
  `arg0` 是上报的当日步数；若 `hour >= 6 && isActive && arg0 < max`，用 `chain.proceed(arrayOf(max))` 替换参数。
- `com.alibaba.health.pedometer.core.datasource.PedometerAgent.readDailyStep()`：
  调用原方法得到结果；若 `result is Int && hour >= 6 && isActive && result < max`，返回 `max`。
- 类或方法不存在时只记录警告，不抛异常。

## 7. 日志

- tag：`SportEditor`；scope 前缀：`SportEditorModule`、`HookInstaller`、`SensorHooks`、`WeChatHook`、`AlipayHook`。
- 同时写入 `logcat` 与 libxposed 日志（LSPosed 管理器中可见）。

---

## 8. 每日预算变换（v1.1.0 / T3）

`StepEngine.transformDaily(raw, config, previous, epochDay, elapsedRealtime, hour, incremental, seed)`：

1. 未启用 / 超出时间窗 / 非法值：原样返回并把状态重置为以当前 `raw` 为基线（便于重新启用）。
2. 首次使用：`dayStartReported = lastReported = baselineRaw = lastRaw = raw`。
3. 跨天（`epochDay` 变化）：`dayStartReported = lastReported`（若超过 `MAX_ABSOLUTE_COUNTER = 1e7` 则归零），`baselineRaw = raw`，`rawDeltaOffset = 0`。
4. 预算：`dailyLimit + dailyJitter(jitter, epochDay, seed)`，`dailyJitter` 为日期+种子的稳定哈希。
5. 重启（`elapsedRealtime` 变小）或原始值回退：`rawDeltaOffset += (lastRaw - baselineRaw)`，`baselineRaw = lastRaw = raw`，保留已累计增量与上报值。
6. 原始增量：`STEP_DETECTOR`（`incremental=true`）取 `raw`；`STEP_COUNTER` 取 `rawDeltaOffset + (raw - baselineRaw)`。
7. 上报值：
   - `MULTIPLY`：`dayStart + 增量 × m`（detector：`lastReported + raw × m`）
   - `ADD`：`dayStart + 增量 + m`（detector：`lastReported + raw + m`）
   - `AUTO`：`lastReported + m`
   - `REPLACE`：`m`
   - 最终 `min(candidate, dayStart + budget)` 且 `>= lastReported`（只增不减）。
8. 状态持久化：`DailyStateStore` 写入目标应用 `SharedPreferences("sporteditor_state")`，key 前缀 `<pkg>.<type>.`，schema = 3。

## 9. 交付模式

| 模式 | 行为 |
| --- | --- |
| `rewrite` | `dispatchSensorEvent` 中按 handle → type 判定计步传感器，用 `transformDaily` 改写 `values[0]` 后 `chain.proceed()` |
| `replace` | `dispatchSensorEvent` 中直接返回 `null`（阻断真实步数事件），`StepDelivery` 定时器按 `cadence`（默认 60 步/分钟）调用 `SensorEvent(int)` 合成事件并投递到每个 listener 的 Handler |

`StepDelivery` 注册表：`IdentityHashMap<SensorEventListener, MutableList<Subscription(listener, sensor, handler)>>`；
同一 listener 同时注册 `STEP_COUNTER` 与 `STEP_DETECTOR` 时只投递一次（counter 优先）；`unregisterListener(listener, sensor)` 按实例移除，仅在同类型只剩一条时按类型兜底。

虚拟传感器（`simulate = full`）：`getDefaultSensor(int)` / `getSensorList(int)` 在无硬件传感器时返回反射创建的 mock `Sensor`；`simulate = imu / full` 时接管模式额外合成加速度计、陀螺仪、旋转矢量。

## 10. 应用专属 Hook（T4）

| 应用 | 目标 | 说明 |
| --- | --- | --- |
| 悦动圈 | `com.yuedong.sport.controller.stepdetect.ServiceAutoStep.onStepDetectAdd(int, long, long)` | `args[0] = min(step × m, max)`，不修改 `st/et` |
| 微信 | `com.tencent.mm.plugin.sport.model.c0` 的 0 参 int/long getter；`...model.g`、`...model.m` 的 `onSensorChanged` | getter 值需在 100..300000 才处理；getter 命中后不再改 detector 事件 |
| 华为健康 | `com.huawei.hwcloudmodel.model.unite.SportBasicInfo` 中名字含 `step` 的 0 参数字 getter | 返回 `config.max`；停用时清理 `files/mmkv`、`mmkv` 下的 `10000/10100/20012/20015/xiaomi_step` 及 `.crc` |
| OPPO 健康 | `com.heytap.databaseengine.api.SportHealthDataAPI.insertSportHealthData` | 对参数对象调用 `setSteps(int/long)` 抬升到 `config.max`（版本相关，尽力而为） |

## 11. 配置来源优先级（T8）

1. libxposed remote preferences（`sporteditor` group，由设置 App 写入，`pref_sync_time` 为同步时间戳）；
2. `/data/local/tmp/sporteditor_config.json`（`TmpConfigSource`，2 秒 TTL；结构 `{ "default": {...}, "apps": { "<pkg>": {...} } }`，字段同名于远程偏好去掉前缀后的部分）；
3. 内置默认值（`StepConfig.DEFAULT`）。
