package io.github.uuapi.sporteditor.core

import androidx.annotation.StringRes
import io.github.uuapi.sporteditor.R

/** How raw step deltas are turned into the reported value. */
enum class StepMode(val key: String, @StringRes val labelRes: Int, @StringRes val descriptionRes: Int) {
    MULTIPLY("multiply", R.string.step_mode_multiply_label, R.string.step_mode_multiply_desc),
    ADD("add", R.string.step_mode_add_label, R.string.step_mode_add_desc),
    AUTO("auto", R.string.step_mode_auto_label, R.string.step_mode_auto_desc),
    REPLACE("replace", R.string.step_mode_replace_label, R.string.step_mode_replace_desc),
    ;

    companion object {
        fun from(key: String?): StepMode? = entries.firstOrNull { it.key == key }
    }
}

/** How sensor events reach the target application. */
enum class DeliveryMode(val key: String, @StringRes val labelRes: Int, @StringRes val descriptionRes: Int) {
    REWRITE("rewrite", R.string.delivery_rewrite_label, R.string.delivery_rewrite_desc),
    REPLACE("replace", R.string.delivery_replace_label, R.string.delivery_replace_desc),
    ;

    companion object {
        fun from(key: String?): DeliveryMode? = entries.firstOrNull { it.key == key }
    }
}

/** Optional sensor virtualization layer. */
enum class SimulateMode(val key: String, @StringRes val labelRes: Int, @StringRes val descriptionRes: Int) {
    OFF("off", R.string.simulate_off_label, R.string.simulate_off_desc),
    IMU("imu", R.string.simulate_imu_label, R.string.simulate_imu_desc),
    FULL("full", R.string.simulate_full_label, R.string.simulate_full_desc),
    ;

    companion object {
        fun from(key: String?): SimulateMode? = entries.firstOrNull { it.key == key }
    }
}
