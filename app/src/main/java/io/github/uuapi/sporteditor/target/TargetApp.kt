package io.github.uuapi.sporteditor.target

/** Which hook chain a target package needs. */
enum class HookStrategy(val label: String, val description: String) {
    SENSOR(
        "传感器 Hook",
        "拦截 dispatchSensorEvent：改写加速度计与计步传感器事件，并按 100ms 节拍注入合成事件",
    ),
    SENSOR_LISTENER(
        "传感器 Hook + 监听替换",
        "在传感器 Hook 之外替换 registerListener 的监听器，接管步数回调",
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

/**
 * One supported target application.
 *
 * @property packageName Android package name used to key configuration and scope
 * @property label       human readable name shown in the manager UI
 * @property strategy    hook chain installed in the target process
 */
data class TargetApp(
    val packageName: String,
    val label: String,
    val strategy: HookStrategy,
) {
    /** Stable key used for UI lists and tests. */
    val id: String get() = packageName
}
