package io.github.uuapi.sporteditor.hook

import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.module.ModuleLog
import io.github.uuapi.sporteditor.target.TargetApp
import java.util.Calendar

/**
 * Alipay ships its own pedometer SDK; editing SensorEvent is not enough because daily totals
 * are synced through `SyncRequestBuilder.dailyCount` and read back via
 * `PedometerAgent.readDailyStep`.
 *
 * Both hooks clamp the value up to `config.max` from 06:00 onwards (same window as the
 * original module), leaving anything already at or above the bound untouched.
 */
object AlipayHook {
    private const val SCOPE = "AlipayHook"
    private const val SYNC_BUILDER = "com.alibaba.health.pedometer.intergation.rpc.SyncRequestBuilder"
    private const val PEDOMETER_AGENT = "com.alibaba.health.pedometer.core.datasource.PedometerAgent"
    private const val ACTIVE_FROM_HOUR = 6

    fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        target: TargetApp,
        configProvider: () -> StepConfig,
    ) {
        val packageName = target.packageName

        val dailyCount = runCatching {
            classLoader.loadClass(SYNC_BUILDER).getDeclaredMethod("dailyCount", Int::class.javaPrimitiveType)
        }.getOrNull()
        if (dailyCount != null) {
            module.hook(dailyCount)
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val value = chain.getArg(0) as? Int
                    val config = configProvider()
                    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    if (value != null && shouldRaise(value, config, hour)) {
                        chain.proceed(arrayOf<Any?>(config.max))
                    } else {
                        chain.proceed()
                    }
                }
            ModuleLog.i(SCOPE, "$packageName: dailyCount hooked")
        } else {
            ModuleLog.w(SCOPE, "$packageName: $SYNC_BUILDER.dailyCount(int) not found")
        }

        val readDailyStep = runCatching {
            classLoader.loadClass(PEDOMETER_AGENT).getDeclaredMethod("readDailyStep")
        }.getOrNull()
        if (readDailyStep != null) {
            module.hook(readDailyStep)
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val result = chain.proceed()
                    val config = configProvider()
                    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    if (result is Int && shouldRaise(result, config, hour)) config.max else result
                }
            ModuleLog.i(SCOPE, "$packageName: readDailyStep hooked")
        } else {
            ModuleLog.w(SCOPE, "$packageName: $PEDOMETER_AGENT.readDailyStep() not found")
        }
    }

    private fun shouldRaise(value: Int, config: StepConfig, hour: Int): Boolean =
        hour >= ACTIVE_FROM_HOUR && StepEngine.isActive(config, hour) && value < config.max
}
