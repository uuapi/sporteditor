package io.github.uuapi.sporteditor.core

/** How raw step deltas are turned into the reported value. */
enum class StepMode(val key: String, val label: String, val description: String) {
    MULTIPLY("multiply", "倍率放大", "当日原始步数增量乘以 m 后上报"),
    ADD("add", "固定增加", "在当日原始步数增量上再加 m 步"),
    AUTO("auto", "自动阶梯", "每个计步事件增加 m 步，受每日预算限制"),
    REPLACE("replace", "固定值", "对外上报固定步数 m，受每日预算限制"),
    ;

    companion object {
        fun from(key: String?): StepMode? = entries.firstOrNull { it.key == key }
    }
}

/** How sensor events reach the target application. */
enum class DeliveryMode(val key: String, val label: String, val description: String) {
    REWRITE("rewrite", "改写事件值", "保留真实传感器事件，只改写其中的步数值"),
    REPLACE("replace", "接管事件源", "阻断真实步数事件，按步频向监听器投递合成事件"),
    ;

    companion object {
        fun from(key: String?): DeliveryMode? = entries.firstOrNull { it.key == key }
    }
}

/** Optional sensor virtualization layer. */
enum class SimulateMode(val key: String, val label: String, val description: String) {
    OFF("off", "关闭", "只使用系统真实传感器"),
    IMU("imu", "IMU 合成", "接管模式下额外合成加速度计 / 陀螺仪 / 旋转矢量事件"),
    FULL("full", "虚拟传感器 + IMU", "设备缺少传感器时返回 mock Sensor，并合成全部 IMU 数据"),
    ;

    companion object {
        fun from(key: String?): SimulateMode? = entries.firstOrNull { it.key == key }
    }
}
