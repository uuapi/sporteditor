package io.github.uuapi.sporteditor.target

/** Which hook chain a target package needs. */
enum class HookStrategy(val label: String, val description: String) {
    SENSOR(
        "传感器 Hook",
        "拦截 dispatchSensorEvent：改写计步值 / IMU 样本，或按活动节律与每日预算合成事件直投监听器",
    ),
    SENSOR_LISTENER(
        "传感器 Hook + 监听替换",
        "在传感器 Hook 之外由 SensorRegistry 记录监听器注册并精确注销，接管步数回调",
    ),
    WECHAT(
        "微信计步文件",
        "传感器 Hook + 改写 /data/data/com.tencent.mm/MicroMsg/ 下的 stepcounter 配置文件",
    ),
    ALIPAY(
        "支付宝计步 SDK",
        "Hook SyncRequestBuilder.dailyCount 与 PedometerAgent.readDailyStep，直接抬升上报步数",
    ),
}

/** Optional app-specific hook chain installed in addition to the generic sensor hooks (T4). */
enum class TargetSpecial(val label: String) {
    NONE("无"),
    YUEDONG("悦动圈业务漏斗"),
    WECHAT_GETTER("微信步数 getter"),
    HUAWEI_MODEL("华为模型层 getter"),
    OPPO_ENGINE("OPPO 数据引擎"),
}

/**
 * One supported target application.
 *
 * @property packageName Android package name used to key configuration and scope
 * @property label       human readable name shown in the manager UI
 * @property strategy    hook chain installed in the target process
 * @property special     optional app-specific hook chain (business funnel / model getter / ...)
 */
data class TargetApp(
    val packageName: String,
    val label: String,
    val strategy: HookStrategy,
    val special: TargetSpecial = TargetSpecial.NONE,
) {
    /** Stable key used for UI lists and tests. */
    val id: String get() = packageName
}
