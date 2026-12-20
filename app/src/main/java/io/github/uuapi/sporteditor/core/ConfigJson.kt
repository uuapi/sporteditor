package io.github.uuapi.sporteditor.core

import org.json.JSONObject

/**
 * JSON representation of [StepConfig] used by the `Settings.Secure` configuration channel.
 *
 * The document shape is `{ "default": {...}, "apps": { "<package>": {...} } }`, written from
 * the manager app (root `settings put secure sporteditor_config <json>`) and read by hooked
 * processes through `ContentResolver`, which needs no permission and works across SELinux
 * domains.
 */
object ConfigJson {

    fun parse(o: JSONObject): StepConfig {
        val d = StepConfig.DEFAULT
        val auto = o.optBoolean("auto", true)
        val max = o.optInt("max", d.max)
        return StepConfig(
            m = o.optInt("m", d.m),
            max = max,
            auto = auto,
            enabled = o.optBoolean("enabled", o.optBoolean("on", false)),
            endHour = o.optInt("end", d.endHour),
            mode = StepMode.from(o.optString("mode", "")) ?: if (auto) StepMode.AUTO else StepMode.MULTIPLY,
            delivery = DeliveryMode.from(o.optString("delivery", "")) ?: DeliveryMode.REWRITE,
            dailyLimit = o.optInt("dailyLimit", max),
            jitter = o.optInt("jitter", d.jitter),
            cadence = o.optInt("cadence", 0),
            simulate = SimulateMode.from(o.optString("simulate", "")) ?: SimulateMode.OFF,
        ).normalized()
    }

    fun encode(config: StepConfig): JSONObject {
        val c = config.normalized()
        return JSONObject()
            .put("m", c.m)
            .put("max", c.max)
            .put("auto", c.mode == StepMode.AUTO)
            .put("on", c.enabled)
            .put("end", c.endHour)
            .put("mode", c.mode.key)
            .put("delivery", c.delivery.key)
            .put("dailyLimit", c.dailyLimit)
            .put("jitter", c.jitter)
            .put("cadence", c.cadence)
            .put("simulate", c.simulate.key)
    }

    fun encodeDocument(default: StepConfig, apps: Map<String, StepConfig>): String {
        val appObjects = JSONObject()
        for ((pkg, cfg) in apps) appObjects.put(pkg, encode(cfg))
        return JSONObject()
            .put("default", encode(default))
            .put("apps", appObjects)
            .toString()
    }
}
