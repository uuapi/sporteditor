package io.github.uuapi.sporteditor.target

import androidx.annotation.StringRes
import io.github.uuapi.sporteditor.R

/** Which hook chain a target package needs. */
enum class HookStrategy(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    SENSOR(R.string.strategy_sensor_label, R.string.strategy_sensor_desc),
    SENSOR_LISTENER(R.string.strategy_listener_label, R.string.strategy_listener_desc),
    WECHAT(R.string.strategy_wechat_label, R.string.strategy_wechat_desc),
    ALIPAY(R.string.strategy_alipay_label, R.string.strategy_alipay_desc),
}

/** Optional app-specific hook chain installed in addition to the generic sensor hooks (T4). */
enum class TargetSpecial {
    NONE,
    YUEDONG,
    WECHAT_GETTER,
    HUAWEI_MODEL,
    OPPO_ENGINE,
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
