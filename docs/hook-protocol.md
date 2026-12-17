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
