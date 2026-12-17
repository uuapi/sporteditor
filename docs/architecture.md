# 架构

## 1. 模块划分

```text
io.github.uuapi.sporteditor
├── SportEditorApp                    Application：UiKit.initialize()，只做 COUI-Kit 的全局初始化
├── core/                             纯 Kotlin，无 Android 依赖（除 ConfigCodec 使用 SharedPreferences）
│   ├── StepConfig                    配置数据类 + 归一化（m / max / auto / enabled / endHour）
│   ├── StepEngine                    步数改写与加速度计扰动算法
│   ├── ConfigKeys                    remote preferences 键名协议
│   └── ConfigCodec                   StepConfig ↔ SharedPreferences
├── target/
│   ├── HookStrategy                  策略枚举：SENSOR / SENSOR_LISTENER / WECHAT / ALIPAY
│   ├── TargetApp                     目标应用描述
│   └── TargetCatalog                 29 个目标应用（顺序 = xposed_scope）
├── module/                           运行在目标进程中的 Hook 侧代码
│   ├── SportEditorModule             XposedModule 入口（onModuleLoaded / onPackageLoaded）
│   ├── RemoteConfig                  读取 remote preferences，fail-open 到默认值
│   └── ModuleLog                     双通道日志：logcat + libxposed log
├── hook/
│   ├── HookInstaller                 按 HookStrategy 分派
│   ├── SensorHooks                   dispatchSensorEvent / registerListener / 合成注入线程
│   ├── WeChatHook                    微信 MicroMsg stepcounter 文件补丁线程
│   └── AlipayHook                    支付宝计步 SDK 两个方法
└── ui/                               设置 App（Compose + uikit）
    ├── MainActivity                  Activity、XposedServiceHelper 绑定、三页签导航
    ├── SettingsRepository            本地 SharedPreferences 为权威数据源，镜像到 remote prefs
    ├── AppearancePrefs               外观设置持久化（仅允许 COUI / MIUIX）
    ├── components/Controls.kt        StepperRow、StatTile
    └── screens/                      OverviewScreen · AppsScreen · AppearanceScreen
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
3. **独立计数器**：`StepState` 为步数阶梯（`stepCounter`）、加速度计扰动（`accelTick`）、合成注入（`syntheticTick`）分别计数，避免原模块共用一个字段的串扰。
4. **守护线程**：合成注入线程与微信文件补丁线程都是 daemon 线程，命名 `SportEditor-Injector` / `SportEditor-WeChat`，随进程退出。
5. **进程内幂等**：`SportEditorModule.installed` 是 `ConcurrentHashMap.newKeySet<String>()`，同一包名在同一进程只安装一次。

## 5. UI 设计要点

- 单个 Activity + `AnimatedContent` 三页签，状态用 `rememberSaveable` 保存，皮肤切换由 `UiKitTheme` 内部的 `movableContentOf` 保留。
- `revision: Int` 是简单的失效标记：设置写入后 `revision++`，依赖它的 `remember(revision)` 重新读取 `SettingsRepository`。
- 应用详情页使用 `BackHandler` 接管系统返回键；`draft` 状态以 `(packageName, revision)` 为 key，保存后自动从仓库重读。
- 外观持久化只接受 `UiStyle.COUI` / `UiStyle.MIUIX`，旧数据或非法值回退到 COUI。
