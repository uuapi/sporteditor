# 可移植文档：步数 Hook 新技术移植指南

> 版本：2026-12-18 · 适用：`sporteditor`（libxposed API 102）及同类 LSPosed 模块
> 目的：把 2026 年同类项目里出现的新 Hook 方法整理成**可直接落地**的设计与代码骨架。每一项都给出：
> 目标点、实现步骤、在 `sporteditor` 中的落点文件、兼容/风险、验证方式。
> 调研来源见 [provenance.md](provenance.md) 与 `rea_work/近期同作用项目调研_步数Hook新方式.md`。

---

## 实现状态（v1.2.0）

本文档的 8 项技术已全部落地到 `sporteditor`，对应实现位置（v1.2.0 修订见下方「v1.2.0 实施修订」）：

| 编号 | 状态 | 主要实现文件 |
| --- | --- | --- |
| T1 | ✅ 已实现 | `hook/SensorRegistry.kt`、`core/HandleTypeMap.kt` |
| T2 | ✅ 已实现 | `hook/SensorDelivery.kt`、`hook/SensorHooks.kt` |
| T3 | ✅ 已实现 | `core/StepEngine.kt`（`transformDaily` / `DailyStepState`）、`hook/DailyStateStore.kt` |
| T4 | ✅ 已实现 | `hook/target/{YueDongHook,WeChatStepHook,HuaweiHealthHook,OppoHealthHook,TargetHooks}.kt` |
| T5 | ✅ 已实现 | `hook/VirtualSensorProvider.kt`、`core/ImuSynth.kt`、`hook/SensorDelivery.kt` |
| T6 | ✅ 已实现 | `health/HealthConnectWriter.kt`、`ui/screens/OverviewScreen.kt` |
| T7 | ✅ 已实现 | `module/SportEditorModule.kt`、`module/TargetContext.kt` |
| T8 | ✅ 已实现（v1.2.0 改用 `Settings.Secure`） | `module/RemoteConfig.kt`（`SecureConfigSource`）、`module/SecureConfigPublisher.kt` |

### v1.2.0 实施修订

- **T2 / T5**：`hook/SensorDelivery.kt` 更名为 `hook/StepDelivery.kt`；合成步数不再固定 60 步/分，而是由 `core/ActivityRhythm.kt` 驱动并经 `StepEngine.transformDaily` 计入每日预算与步数模式；IMU 合成改为独立线程 50Hz（20ms），新增气压；REPLACE 仅在 `enabled && hour < endHour` 时阻断，关闭即恢复真实事件。
- **T3**：合成接管流使用 `DailyStateStore` 的 `-1` 键；首次接管继承本应用 REWRITE 的 `lastReported`，切换模式与进程重启不回跳。
- **T5**：`VirtualSensorProvider` 的 mock Sensor 改为通用硬件命名（不含模块标识），并补齐 `getDefaultSensor(int, boolean)` 与 `TYPE_PRESSURE`。
- **T6**：`HealthConnectWriter` 改为 `core/HealthSessionPlanner.kt` 分时段写入（6–70 分钟、1–16 段、节奏 ≤200 步/分、不跨未来），确定性 `clientRecordId` 清理，写后 `COUNT_TOTAL` 回读；默认目标取 `dailyLimit + dailyJitter`。
- **T8**：放弃对本机 `/data/local/tmp` 的读取（untrusted_app 在 SELinux 下不可读），改为 `Settings.Secure` 的 `sporteditor_config`（1s TTL，失败不缓存）+ `RemoteConfig` 500ms 快照缓存；设置页提供 root 一键发布并回读校验。下文 §9 中涉及 tmp 文件与 `applyAccel` 的描述为历史方案，以 `docs/hook-protocol.md` v1.2.0 为准。
- **兼容性与默认值**：`StepConfig.enabled` 默认改为 `false`；`cadence` 语义改为「接管步频上限，0 = 自动 46–104 步/分」。
- **测试**：39 → 40 项 JVM 单测（新增 `ActivityRhythmTest`、`ImuPressureTest`、`HealthSessionPlannerTest`、`DefaultsTest`、`dailyResetRestartsReportedCounterOnNewDay`）。
- **v1.3.0 追加**：`StepSource` 统一 REWRITE 的 counter/detector 状态（`UNIFIED_STATE_KEY = -2`）；`dailyReset` 可选跨天归零；`SelfHiding` 自隐藏；`Diagnostics` + 概览页诊断/配置导入导出；`SportEditorTileService` 快捷磁贴。

---

## 0. 移植总览

| 编号 | 技术 | 解决问题 | 优先级 | 预计改动 |
| --- | --- | --- | --- | --- |
| T1 | **handle → type 主映射**（`registerListener*` + `getHandle()` / `mHandleToSensor`） | `mSensorsEvents` 首个事件前 `sensor` 为空、映射不稳定 | P0 | `hook/SensorHooks.kt` 新增 `SensorRegistry` |
| T2 | **监听器接管 + 合成事件直投**（`SensorEvent(int)` + `Handler` + 抑制真实事件） | 仅在原事件上乘加，无法应对绝对目标值 / 静态出步 / 软件计步 App | P0 | 新增 `hook/SensorDelivery.kt` |
| T3 | **每日预算 + 抖动 + 跨天连续计数器** | `max` 触顶快、零点回跳、重启丢进度 | P1 | 重写 `core/StepEngine.kt`、`core/StepConfig.kt` |
| T4 | **应用专属业务层 / 模型层 Hook**（悦动圈 / 微信 / 华为 / OPPO / 支付宝） | 传感器 Hook 对软件计步、自研 SDK、云端合并策略无效 | P1 | 新增 `hook/target/*.kt` |
| T5 | **虚拟传感器 + IMU 合成**（`getDefaultSensor` / `getSensorList` / accel / gyro / rotation） | 无硬件计步器设备、依赖 IMU 的算法 | P2 | `hook/SensorHooks.kt` + `core/ImuSynth.kt` |
| T6 | **Health Connect 系统级出口**（`StepsRecord` 先删后插、分片） | 只改传感器，系统健康面板和其它 App 看不到 | P2 | 新增 `health/HealthConnectWriter.kt`（App 侧） |
| T7 | **libxposed 102 工程细节**（`onPackageReady`、`PROP_CAP_REMOTE`、`PROTECTIVE`、热重载状态） | 能力检测缺失、异常未隔离、热重载丢状态 | P1（低成本） | `module/SportEditorModule.kt` |
| T8 | **配置共享替代通道**（`/data/local/tmp` 文件 + TTL 缓存） | 远程偏好重启丢失、跨进程受限 | P3 | 可选，`module/RemoteConfig.kt` 增加来源 |

推荐实施顺序：**T7 → T1 → T2 → T3 → T4 → T5 → T6**。

---

## 1. 通用约束（先读）

1. **libxposed 102 Hook 写法**（与仓库现有代码一致）：

   ```kotlin
   module.hook(method)
       .setPriority(XposedInterface.PRIORITY_DEFAULT)
       .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
       .intercept { chain ->
           // before: 读 chain.getArg(i) / chain.args，改 float[] 内容或传新参数
           val result = chain.proceed()          // 或 chain.proceed(arrayOf<Any?>(...))
           // after: 基于 result 返回新值
           result
       }
   ```

2. **每个 Hook 必须 fail-open**：反射解析、回调逻辑都包在 `runCatching`，失败仅 `ModuleLog.w/e`。
3. **不要 Hook `ClassLoader.loadClass`**：会干扰 LSPosed 自身类加载（Ylam 的教训）。
4. **不要写死隐藏方法签名**：优先按“方法名 + 参数类型特征”枚举 `declaredMethods`，例如
   `declaredMethods.filter { it.name.startsWith("registerListener") }`、`paramTypes.indexOfFirst { it == Sensor::class.java }`。
5. **异常模式**：框架方法用 `ExceptionMode.PROTECTIVE`，避免模块异常导致目标应用崩溃。
6. **`chain.proceed()` 与阻断**：`intercept` 中不调用 `proceed` 而直接返回（void 方法返回 `null`）即可阻断原方法。

---

## 2. T1 · handle → sensor 主映射

### 为什么

现有 `SensorHooks` 只用 `mSensorsEvents` 反射取 `SensorEvent.sensor`。在首个事件到达前、
或部分 ROM 上，`SensorEvent.sensor` 可能为空；另外有些队列实现没有稳定的 `mSensorsEvents` 布局。

### 目标点

| 点 | 类 | 方法 / 字段 |
| --- | --- | --- |
| 监听器注册 | `android.hardware.SystemSensorManager` | 所有 `registerListener*` 方法（`registerListener`、`registerListenerImpl` 等） |
| Sensor 句柄 | `android.hardware.Sensor` | `getHandle(): int`（hidden，反射调用） |
| 映射表（兜底） | `SystemSensorManager` | 字段 `mHandleToSensor: Map<Integer, Sensor>`（可经 `queue.mManager` 取得） |
| 队列字段（最后兜底） | `SensorEventQueue` | `mSensorsEvents: SparseArray<SensorEvent>` |

### 代码骨架

```kotlin
internal class SensorRegistry {
    private val typeByHandle = ConcurrentHashMap<Int, Int>()

    fun registerListener(manager: Any?, cl: ClassLoader, method: java.lang.reflect.Method,
                         args: List<Any?>, handler: Handler?, listener: SensorEventListener?) {
        val sensor = args.firstOrNull { it is Sensor } as? Sensor ?: return
        sensorHandle(sensor)?.let { typeByHandle[it] = sensor.type }
        if (listener != null && sensor.type == Sensor.TYPE_STEP_COUNTER || sensor.type == Sensor.TYPE_STEP_DETECTOR) {
            StepDelivery.onRegister(listener, sensor, handler)
        }
    }

    fun typeOf(handle: Int, queue: Any?, eventsField: Field?): Int {
        typeByHandle[handle]?.let { return it }                          // 1) 注册时建立的映射
        val manager = runCatching { queue.javaClass.getDeclaredField("mManager").apply { isAccessible = true }.get(queue) }.getOrNull()
        val map = runCatching { manager?.javaClass?.getDeclaredField("mHandleToSensor")?.apply { isAccessible = true }?.get(manager) as? Map<*, *> }.getOrNull()
        val sensor = map?.get(handle) as? Sensor                          // 2) mHandleToSensor
        if (sensor != null) { typeByHandle[handle] = sensor.type; return sensor.type }
        val events = runCatching { eventsField?.get(queue) as? SparseArray<*> }.getOrNull()
        val type = (events?.get(handle) as? SensorEvent)?.sensor?.type   // 3) mSensorsEvents
        if (type != null && type > 0) typeByHandle[handle] = type
        return type ?: -1
    }

    private fun sensorHandle(sensor: Sensor): Int? = runCatching {
        Sensor::class.java.getMethod("getHandle").invoke(sensor) as Int
    }.getOrNull()
}
```

安装 `registerListener*` Hook 时**按参数类型定位**，不要写死签名：

```kotlin
val managerClass = runCatching { Class.forName("android.hardware.SystemSensorManager", false, cl) }.getOrNull() ?: return
managerClass.declaredMethods
    .filter { it.name.startsWith("registerListener") }
    .forEach { m ->
        if (m.parameterTypes.none { it == Sensor::class.java }) return@forEach
        module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
            val args = chain.args
            val sensor = args.firstOrNull { it is Sensor } as? Sensor
            val listener = args.firstOrNull { it is SensorEventListener } as? SensorEventListener
            val handler = args.firstOrNull { it is Handler } as? Handler
            val result = chain.proceed()
            if (result == true) registry.registerListener(chain.thisObject, cl, m, args, handler, listener)
            result
        }
    }
```

### sporteditor 落点

- 新增 `hook/SensorRegistry.kt`；
- `hook/SensorHooks.kt`：`installDispatch` 中增加 `installRegisterMapping(...)` 调用；
  `onDispatch` 里把 `(events.get(handle) as? SensorEvent)?.sensor` 替换为 `registry.typeOf(handle, chain.thisObject, eventsField)`；
- `HookStrategy.SENSOR_LISTENER` 现有的 `installRegisterListener` 只做“替换 listener”，建议改为统一走 `SensorRegistry` + `StepDelivery`（见 T2），避免两套逻辑。

### 验证

- 单测：`SensorRegistryTest` 用假 `Sensor` 无法在 JVM 构造（Android stub）→ 单测仅测纯映射表（可注入 `handleOf: (Sensor) -> Int`），真机验证用 `ModuleLog` 打印首事件 `handle/type`。
- 日志：`adb logcat -s SportEditor | grep "handle"` 确认首个事件前映射已建立。

---

## 3. T2 · 监听器接管 + 合成事件直投（DeliveryMode.REPLACE）

### 为什么

- 有些 App 用**软件计步**（加速度计自算）或会很快反注册硬件计步器，改 `dispatchSensorEvent` 无效；
- “绝对目标步数 / 固定步频 / 静止也能出步”需要在事件源之外自行产生事件；
- 监听器注册表还能实现精确的 `unregisterListener(listener, sensor)` 语义，避免把同一 listener 的其它传感器误删。

### 核心设计

```text
SensorRegistry（T1）
   │ registerListener(listener, sensor, handler)
   ▼
StepDelivery（每进程单例）
   ├── IdentityHashMap<SensorEventListener, MutableList<Sensor>>   // 按实例记录
   ├── 定时器（Handler 主线程）：按频率产生 step 事件 → deliver()
   ├── deliver(listener, sensor):
   │      event = SensorEvent(1) 反射构造（setAccessible）
   │      event.sensor = sensor; event.timestamp = System.nanoTime()
   │      event.accuracy = 3
   │      event.values[0] = (type == STEP_COUNTER) ? 累计值 : 1f
   │      (handler ?: mainHandler).post { listener.onSensorChanged(event) }
   │      // 每个 listener 单独 try/catch
   └── 真实事件处理：
          dispatchSensorEvent 拦截器：若 deliveryMode == REPLACE 且 type 为 STEP_COUNTER/STEP_DETECTOR → 直接 return null（不 proceed）
          否则 → 走原 REWRITE 逻辑后 proceed()
```

`SensorEvent` 构造器是 hidden API：

```kotlin
private val eventCtor: Constructor<SensorEvent>? = runCatching {
    SensorEvent::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType).apply { isAccessible = true }
}.getOrNull()
val event = eventCtor!!.newInstance(1)     // 1 = values 数组长度
```

注册/注销语义（参考 MokrRun 踩过的 4 个坑）：

- 同一 listener 同时注册 `STEP_COUNTER` 与 `STEP_DETECTOR`：按 Sensor **实例**记录，投递时优先用 counter 形态（累计值），每个 listener 每步只收一次；
- 必须 Hook `unregisterListener`：带 `Sensor` 时只移除该实例；同类型多个实例且实例不匹配时不误删；不带 `Sensor` 时清空该 listener 的全部计步注册；
- `registerListener` 返回值是 `boolean`，阻断/替换时不要返回 `null`；
- listener 回调异常逐个隔离，不能影响后续 listener。

### 配置

新增每应用 `delivery` 字段（`REWRITE` 默认 / `REPLACE`）：

| 键 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `app.<pkg>.delivery` | String | `rewrite` | `rewrite` 改值；`replace` 接管事件源 |
| `app.<pkg>.cadence` | Int | `0` | `replace` 模式步频（步/分钟，0=跟随真实步数） |

### sporteditor 落点

- 新增 `hook/SensorDelivery.kt`（`StepDelivery` 单例：注册表 + 定时器 + `deliver`）；
- `hook/SensorHooks.kt`：`installDispatch` 拦截器中按 `deliveryMode` 分流；`installRegisterListener` 改为调用 `StepDelivery.register/unregister`；
- `core/StepConfig.kt` 增加 `delivery: DeliveryMode = REWRITE`、`cadence: Int = 0`；`core/ConfigKeys.kt`、`core/ConfigCodec.kt` 同步新键（向后兼容：缺键取默认）；
- `ui/screens/AppsScreen.kt` 详情页新增“接管方式”下拉（`FolkDropdownRow`）。

### 风险

- `SensorEvent(int)` 属于 hidden API，Android 版本升级可能变更（已有 12–16 验证，仍要 fail-open：构造失败则退回 REWRITE）；
- 接管后 App 收到的 `accuracy`/`timestamp` 由我们伪造，个别风控会校验 `timestamp` 单调性 → 用 `SystemClock.elapsedRealtimeNanos()`/`System.nanoTime()` 单调源；
- 不要同时保留真实事件（否则双倍计步）→ `REPLACE` 时必须在 `dispatchSensorEvent` 阻断真实步数事件。

---

## 4. T3 · 每日预算 + 抖动 + 跨天连续计数器

### 为什么

现有 `StepEngine.nextStep`：自动模式 `value + m * n` 很快触顶、触顶后归零；没有“每日”概念，跨零点上报值会回跳；
每次进程重启 `stepCounter` 归零，目标 App 看到的增量会断裂。

### 模型（参考 gythialy `StepTransformer`）

状态（每目标、每传感器类型一份，持久化到目标应用私有 `SharedPreferences`）：

```kotlin
data class DailyStepState(
    val epochDay: Long,          // 本地日期（LocalDate.toEpochDay）
    val baselineRaw: Float,      // 当日首个原始读数
    val lastRaw: Float,          // 上一次原始读数（检测回退/重置）
    val dayStartReported: Float, // 当日开始时对外上报值（承接昨日绝对值）
    val lastReported: Float,     // 上一次对外上报值
    val dailyBudget: Int,        // 当日上限 = max + jitter(0..100)
    val autoCount: Int,          // AUTO 模式当日已用次数
    val elapsedRealtime: Long,   // 上次 SystemClock.elapsedRealtime()，检测重启
)
```

算法（`STEP_COUNTER` 为非增量，`STEP_DETECTOR` 为增量 `incremental=true`）：

```text
rawDelta = if (incremental) raw          // detector 每个事件 1 步
           else (raw - baselineRaw)      // counter 相对当日基线的增量
if 跨天: dayStartReported = lastReported; baselineRaw = raw; autoCount = 0; 重新生成 dailyBudget
if elapsedRealtime < lastElapsedRealtime (重启): baselineRaw = raw（保留当日进度）
if raw < lastRaw (传感器重置): baselineRaw = raw
可用预算 remaining = dailyBudget - (lastReported - dayStartReported)
MULTIPLY: out = lastReported + min(rawDelta * value, remaining)
ADD:      out = lastReported + min(rawDelta + value, remaining)
REPLACE:  out = 固定值（受 remaining 限制）
AUTO:     out = lastReported + min(value, remaining); autoCount++
若 lastReported 超过绝对上限（如 1e7）→ 次日 dayStartReported = 0 重置，避免 float 精度耗尽
```

关键点：

- 对外值**只增不减**（跨天、重启都不回跳）；App 自己按“今日增量 = 当前值 − 今日首个值”计算；
- 降低 `max` 当天立即生效：`remaining` 变小，上报值停止增长但不回退；
- 抖动：`jitter(epochDay)` 对同一日期稳定（0..100 随机），避免每天整整齐齐的 80000。

### 配置

| 键 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `app.<pkg>.mode` | String | 由 `auto` 推导 | `multiply` / `add` / `auto` / `replace`（新模型，优先于 `auto`） |
| `app.<pkg>.dailyLimit` | Int | `max` | 每日预算基数；`max` 作为向后兼容别名 |
| `app.<pkg>.jitter` | Int | `100` | 每日随机额度上限（0 = 关闭） |

旧键 `auto/on/end/m/max` 保持可读，`mode` 缺省时：`auto=true → auto`、`auto=false → multiply`。

### sporteditor 落点

- `core/StepEngine.kt`：新增 `DailyStepState`、`transform(raw, cfg, state, day, elapsedRealtime)`（纯函数，可单测）；
- 新增 `hook/DailyStateStore.kt`：`SharedPreferencesDailyStateStore`（在目标进程内用 `Application` 的 `getSharedPreferences`，或经 `RemoteConfig` 同款 `Context` 捕获）；
- `hook/WeChatHook.kt` 的 `patchOne` 改用同一预算模型（`after = before + used`，不超过 `dayStart + budget`）；
- `hook/AlipayHook.kt` 的 `max` 阈值改为 `dayStart + dailyBudget`（或继续用 `max`，在文档中注明）；
- 单测新增：跨天连续性、重启检测、降上限即时生效、detector 增量、抖动稳定。

### 验证

- 单测覆盖：`StepTransformerTest`（JVM 纯函数）；
- 真机：修改系统时间跨零点、强停 App 重启，观察日志中 `reported` 曲线是否单调。

---

## 5. T4 · 应用专属 Hook 清单

> 统一入口：`hook/TargetHook.kt` 接口 `fun install(module: XposedModule, cl: ClassLoader, target: TargetApp, context: Context?)`，
> 由 `HookInstaller` 在通用传感器链之后按 `TargetApp.special` 或包名分派。所有调用都必须 `runCatching` 并检查类/方法是否存在。

### 5.1 悦动圈 `com.yuedong.sport`（业务漏斗）

| 项 | 值 |
| --- | --- |
| 类 | `com.yuedong.sport.controller.stepdetect.ServiceAutoStep` |
| 方法 | `onStepDetectAdd(int step, long st, long et): void` |
| 做法 | `before`：`args[0] = step * factor`；**不要改 `st`/`et`** |
| 原因 | App 用软件计步且马上反注册硬件计步器；`DeamonFootDBHelper.stepInc` 校验 `st >= lastEndTimeMillis` 与步频，改时间戳会被拒收 |
| 兜底 | 类/方法不存在时退回通用传感器 Hook |

```kotlin
val cls = runCatching { cl.loadClass("com.yuedong.sport.controller.stepdetect.ServiceAutoStep") }.getOrNull() ?: return
cls.declaredMethods.filter { it.name == "onStepDetectAdd" && it.parameterTypes.size == 3 }.forEach { m ->
    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
        val step = chain.getArg(0) as? Int
        if (step != null && step > 0) {
            val factor = RemoteConfig.forPackage("com.yuedong.sport").m
            chain.proceed(arrayOf<Any?>(step * factor, chain.getArg(1), chain.getArg(2)))
        } else chain.proceed()
    }
}
```

### 5.2 微信 `com.tencent.mm`（自身步数 getter + 检测器）

| 层 | 目标 | 说明 |
| --- | --- | --- |
| 优先 | 微信自身“今日步数”取数方法：名字含 `Sport`/`Step` 的类中 **无参且返回 `long`/`int`** 的 getter（参考 lexin 的遍历思路，按返回值与名字过滤） | 改它最稳，微信自己处理了多源合并 |
| 次选 | `MMSportStepDetector` / `PushSportStepDetector` 的 `onSensorChanged(SensorEvent)` | 直接改 `event.values[0]` |
| 兜底 | 现有 `SensorHooks` + `WeChatHook` 文件补丁 | 保持现状 |

> 遍历 getter 有误伤风险：只对“声明类简单名包含 `Sport`/`Step` 且方法无参、返回 `long/int`、方法名包含 `step/foot/run/walk` 之一”的方法 hook，并在日志打印命中的方法名。

### 5.3 华为运动健康 `com.huawei.health`（模型层 getter，只改显示）

| 项 | 值 |
| --- | --- |
| 类 | `com.huawei.hwcloudmodel.model.unite.SportBasicInfo` |
| 方法 | 遍历继承链，Hook **名字含 `step` 且 0 参数、返回数字** 的取值方法（实际为 `fetchSteps()`，**不是** `getSteps()`） |
| 禁止 | 不要 Hook `configSteps(int)` 等 setter / 不要改网络报文（请求在独立 `NK_OkReqTsk` 进程，解析为自研） |
| 原因 | 华为「本地 ↔ 云端取大合并」：写入 9999 会被写回本地 MMKV（`files/mmkv/{10000,10100,20012,20015,xiaomi_step}`），关掉模块也回不去；只改 getter 时关闭即恢复 |
| 还原 | 关闭开关时清理上述 MMKV 文件及其 `.crc` 兄弟文件（需在目标进程/同等 uid 下执行） |

### 5.4 OPPO 健康 `com.heytap.health`（数据引擎写入）

| 项 | 值 |
| --- | --- |
| 类 | `com.heytap.databaseengine.api.SportHealthDataAPI`（or `ISportHealthDataAPI`） |
| 方法 | `insertSportHealthData(...)`，参数 `com.heytap.databaseengine.option.DataInsertOption` |
| 配套 | `DataReadOption` / `DataDeleteOption` 的 `setSsoid(String)`；读取回执确认写入成功 |
| 账号 | 需要适配 `com.heytap.health.account.sdk.AccountSdk`、`com.heytap.health.base.account.TokenHelper`（版本相关，需按版本抓包/反编译确认） |
| 适用 | 想在 OPPO 健康里出现真实结构化步数记录，而不是改传感器 |

> 该链路类名随 OPPO 健康版本变化，建议做成独立可选模块并带“未适配此版本”提示，不要阻塞通用 Hook。

### 5.5 支付宝（保留 + 可选）

现有 `AlipayHook` 的 `SyncRequestBuilder.dailyCount(int)` / `PedometerAgent.readDailyStep()` 已经足够；若后续版本改名，
可退化为 gythialy 式 `SensorHooks`（支付宝同样读取 `TYPE_STEP_COUNTER`）。

---

## 6. T5 · 虚拟传感器 + IMU 合成（可选）

- `getDefaultSensor(int)` / `getSensorList(int)`：设备没有对应传感器且开关开启时，返回反射创建的 mock `Sensor`
  （需设置 `type`、`name`、`vendor`、`version`、`handle`、`maxRange` 等字段；可用 `Sensor` 构造器或 `Unsafe`/字段反射）。
- 启动 `StepDelivery` 时同步产生 `ACCELEROMETER`、`GYROSCOPE`、`ROTATION_VECTOR` 合成事件：
  - 加速度：`ax = sin(2πf·t)·A`，`ay = cos(2πf·t)·A`，`az = 9.81 ± 扰动`（A 与 f 随步频变化）；
  - 陀螺仪/旋转向量：小幅周期扰动即可骗过多数计步算法；
  - 只在 `Speed > 0` 或“静态出步”开启时产生事件。
- 落点：`hook/SensorHooks.kt` 新增 `installVirtualSensors`；`core/ImuSynth.kt` 纯函数。
- 风险：mock `Sensor` 字段在不同 Android 版本字段名不同（`mHandle`/`mType`/`mName`）；必须 fail-open，宁可不生效也不崩。

---

## 7. T6 · Health Connect 写入（可选，App 侧）

适用：想让系统健康面板 / 其它读取 Health Connect 的应用也看到步数（如 `StepShift`）。

```kotlin
// 仅在 Android 14+（API 34）或装有 Health Connect 的设备上可用
val client = HealthConnectClient.getOrCreate(context)
// 1) 删除自己之前写入的记录（持久化 record id 列表）
// 2) 插入今日 00:00 → now 的 StepsRecord；单条 count 上限 1_000_000，超出则分片
val record = StepsRecord(
    startTime = todayStart, startZoneOffset = zone,
    endTime = now, endZoneOffset = zone,
    count = chunk, metadata = Metadata.manualEntry(),
)
client.insertRecords(listOf(record))
```

落点：`app/src/main/java/io/github/uuapi/sporteditor/health/HealthConnectWriter.kt` + `AndroidManifest.xml` 声明
`android.permission.health.WRITE_STEPS` 与 `ReadHealthDataHistory` 权限说明；UI 增加授权引导。

---

## 8. T7 · libxposed 102 工程细节（低成本，立刻可做）

| 项 | 现状 | 建议 | 参考 |
| --- | --- | --- | --- |
| 入口回调 | 用 `onPackageLoaded` | 改用 `onPackageReady`（多出 `getClassLoader()` / `getAppComponentFactory()`），`PackageReadyParam` 继承 `PackageLoadedParam` | gythialy、FakeLocGum |
| 远程偏好能力 | 直接 `getRemotePreferences` | 先判断 `frameworkProperties and XposedInterface.PROP_CAP_REMOTE != 0L`，否则记录“框架不支持远程偏好”并跳过 Hook | gythialy |
| 异常模式 | 默认 | 所有 `module.hook(...)` 链上加 `.setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)` | gythialy、FakeLocGum |
| 热重载 | 无 | 覆盖 `onHotReloading(param)`：`param.extras.putSerializable("state", snapshot)` + `param.savedInstanceState = snapshot`；`onHotReloaded(param)` 读回 | amahteru、API 102 `HotReloadingParam`/`HotReloadedParam` |
| 多 Dex / 热更新 | 只按 `defaultClassLoader` 加载类 | 目标类找不到时再尝试 `ClassLoader.getSystemClassLoader()` / `param.classLoader`（`PackageReadyParam`） | FakeLocGum `DynamicLoaderHooks` |
| 安装日志 | 有 | 增加 `HookInstallationReport`（每个阶段成功/失败），便于诊断“部分生效” | gythialy |

---

## 9. T8 · 配置通道扩展（可选）

远程偏好在部分框架中是内存态（重启丢失）。备选/补充：

1. **`/data/local/tmp/sporteditor_config.json`**（root 设备）+ App 写文件；Hook 侧 `readText()` + **2 秒 TTL 缓存**（避免每个传感器事件读盘）；
2. **目标应用私有 `SharedPreferences`**：Hook 侧把每日状态/最近配置写到目标进程私有目录（gythialy 做法），仅 App 内可读；
3. 保持现有 `SharedPreferences + RemotePreferences` 为主通道，以上作为 fallback，按“远程 > tmp 文件 > 本地缓存 > 默认值”优先级读取。

---

## 10. 配置协议（合并后的完整键表）

`group = "sporteditor"`：

| 键 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `default.m` / `app.<pkg>.m` | Int | 100 | 基数 / 倍率 / 固定值 |
| `default.max` / `app.<pkg>.max` | Int | 80000 | 上限（= `dailyLimit` 旧名） |
| `default.auto` / `app.<pkg>.auto` | Bool | true | 旧模式字段（`mode` 缺省时映射） |
| `default.on` / `app.<pkg>.on` | Bool | true | 开关 |
| `default.end` / `app.<pkg>.end` | Int | 23 | 截止小时（0–24） |
| `default.mode` / `app.<pkg>.mode` | String | 继承 auto | `multiply` / `add` / `auto` / `replace` |
| `app.<pkg>.delivery` | String | `rewrite` | `rewrite` / `replace` |
| `app.<pkg>.dailyLimit` | Int | 同 `max` | 每日预算 |
| `app.<pkg>.jitter` | Int | 100 | 每日随机额度上限 |
| `app.<pkg>.cadence` | Int | 0 | `replace` 模式步频（步/分钟） |
| `app.<pkg>.simulate` | String | `off` | `off` / `imu` / `full`（虚拟传感器） |
| `pref_sync_time` | Long | — | 最近写入时间戳 |

读取顺序：`app.<pkg>.*` 有任意键 → 认为存在覆盖；`mode` 缺省时按 `auto` 推导；未知值一律回退默认。

---

## 11. 测试矩阵

### JVM 单测（必须）

| 测试 | 覆盖 |
| --- | --- |
| `StepEngineDailyTest` | 跨天连续（零点不回跳）、重启检测、降上限即时生效、detector 增量、jitter 稳定 |
| `SensorRegistryTest` | `handle → type` 注册/兜底、同 listener 多 Sensor 精确注销（用可注入的 fake handle） |
| `DeliveryModeTest` | 每 listener 每步只投递一次、异常隔离、未注册不投递 |
| `TargetCatalogTest`（已有） | 三处作用域一致 |

### 模拟器 / 假目标（建议）

参考 gythialy 的 `scripts/emulator/`：建一个 `fake-target` APK（包名 `com.tencent.mm`），注册 `TYPE_STEP_COUNTER` 监听器并打印收到的
`timestamp/values[0]`，在 Android 模拟器（带虚拟传感器）上配合 LSPosed 验证：

1. 真实事件改写（REWRITE）是否生效；
2. REPLACE 模式是否阻断真实事件且持续投递合成事件；
3. 跨天（改系统日期）/ 重启（`adb reboot`）/ 强停后上报值是否连续；
4. 卸载假目标 / 无计步器模拟器上，T5 虚拟传感器是否生效且不崩。

### 真机检查清单

- [ ] LSPosed 日志 `SportEditor` 中出现 `HookInstallationReport: COMPLETE`
- [ ] 目标 App 内步数：`REWRITE` 与 `REPLACE` 两种模式分别生效
- [ ] 关闭开关后恢复真实步数（华为/OPPO 类需清理 MMKV 后验证）
- [ ] 跨天 / 重启 / 强停后不出现回跳与重复计数
- [ ] 目标 App 不崩溃（`ExceptionMode.PROTECTIVE` + fail-open）

---

## 12. 移植检查清单（Concrete Checklist）

- [ ] `core/StepConfig.kt`：新增 `mode`、`delivery`、`dailyLimit`、`jitter`、`cadence`、`simulate`，保留旧字段与默认值
- [ ] `core/ConfigKeys.kt` / `core/ConfigCodec.kt`：新增键读写，未知值回退
- [ ] `core/StepEngine.kt`：`DailyStepState` + `transform()` 纯函数（替换 `nextStep` 或并存）
- [ ] `hook/SensorRegistry.kt`：`registerListener*` 映射 + `getHandle()` / `mHandleToSensor` / `mSensorsEvents` 三级兜底
- [ ] `hook/SensorDelivery.kt`：监听器注册表、`SensorEvent(1)` 合成、Handler 投递、`REPLACE` 阻断真实事件
- [ ] `hook/DailyStateStore.kt`：目标进程内 SharedPreferences 持久化每日状态（带 schema 版本）
- [ ] `hook/target/YueDongHook.kt`：`ServiceAutoStep.onStepDetectAdd`
- [ ] `hook/target/WeChatStepHook.kt`：微信自身步数 getter + `MMSportStepDetector`
- [ ] `hook/target/HuaweiHealthHook.kt`：`SportBasicInfo.fetchSteps()` + MMKV 清理
- [ ] `hook/target/OppoHealthHook.kt`（可选）：`SportHealthDataAPI.insertSportHealthData`
- [ ] `hook/SensorHooks.kt`：接入 registry / delivery / virtual sensors，保留 REWRITE 兼容
- [ ] `module/SportEditorModule.kt`：`onPackageReady`、`PROP_CAP_REMOTE`、`PROTECTIVE`、热重载
- [ ] `ui/`：App 详情页新增“接管方式 / 每日预算 / 步频 / 虚拟传感器”控件（apkuikit 四皮肤沿用 `FolkDropdownRow` / `StepperRow` → `StyleStepper`）
- [ ] 单测 + 模拟器假目标 + 真机清单全部勾选
- [ ] `README.md` / `docs/hook-protocol.md` / `CHANGELOG.md` 同步更新

---

## 13. 参考资料

| 来源 | 链接 | 对应技术 |
| --- | --- | --- |
| gythialy/SportEditor | https://github.com/gythialy/SportEditor | T1 / T3 / T7 |
| QaQ-ciallo/MokrRun | https://github.com/QaQ-ciallo/MokrRun | T2（listener 接管与合成投递） |
| GuanHui999/FakeLocGum | https://github.com/GuanHui999/FakeLocGum | T2 / T7 / native 混合 |
| amahteru/location-spoofer | https://github.com/amahteru/location-spoofer | T2 / T5 / 热重载 |
| THEM-bot/YDStep | https://github.com/THEM-bot/YDStep | T4-悦动圈 |
| lex0m/lexin | https://github.com/lex0m/lexin | T4-微信 |
| Ylam1991/huawei-health-step-sync | https://github.com/Ylam1991/huawei-health-step-sync | T4-华为 |
| lynnhou/HuaweiBandOPlusBridge | https://github.com/lynnhou/HuaweiBandOPlusBridge | T4-OPPO |
| ChuXiaJuShi/StepShift | https://github.com/ChuXiaJuShi/StepShift | T6 / T8 |
| libxposed API | https://github.com/libxposed/api | 102 API 签名 |
