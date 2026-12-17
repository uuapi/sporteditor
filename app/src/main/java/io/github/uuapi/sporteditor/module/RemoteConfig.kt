package io.github.uuapi.sporteditor.module

import android.content.SharedPreferences
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.ConfigCodec
import io.github.uuapi.sporteditor.core.ConfigKeys
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.SimulateMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepMode
import org.json.JSONObject
import java.io.File

/**
 * Hook-side configuration source (T8).
 *
 * Priority:
 *  1. libxposed remote preferences written by the manager app (group `sporteditor`);
 *  2. `/data/local/tmp/sporteditor_config.json` (root setups / automation), cached with a 2s TTL;
 *  3. built-in defaults.
 *
 * Every lookup is fail-open: a missing key, a reconnecting daemon or malformed JSON falls back to
 * the next source instead of throwing inside a hooked framework method.
 */
object RemoteConfig {

    @Volatile
    private var prefs: SharedPreferences? = null

    fun bind(module: XposedModule) {
        prefs = runCatching { module.getRemotePreferences(ConfigKeys.GROUP) }.getOrNull()
        TmpConfigSource.invalidate()
    }

    fun default(): StepConfig {
        val p = prefs
        if (p != null) {
            val fromRemote = runCatching {
                if (p.getInt(ConfigKeys.m(ConfigKeys.DEFAULT_PREFIX), 0) != 0) {
                    ConfigCodec.read(p, ConfigKeys.DEFAULT_PREFIX)
                } else null
            }.getOrNull()
            if (fromRemote != null) return fromRemote
        }
        return TmpConfigSource.defaultConfig() ?: StepConfig.DEFAULT
    }

    /** Per-app override when present, otherwise the global default. */
    fun forPackage(packageName: String): StepConfig {
        val prefix = ConfigKeys.prefixFor(packageName)
        val p = prefs
        if (p != null) {
            val fromRemote = runCatching {
                if (p.getInt(ConfigKeys.m(prefix), 0) != 0) ConfigCodec.read(p, prefix) else null
            }.getOrNull()
            if (fromRemote != null) return fromRemote
        }
        TmpConfigSource.appConfig(packageName)?.let { return it }
        return default()
    }
}

/**
 * Optional JSON file channel: `/data/local/tmp/sporteditor_config.json`.
 *
 * ```json
 * {
 *   "default": { "m": 100, "max": 80000, "mode": "auto", "delivery": "rewrite", "dailyLimit": 80000 },
 *   "apps": { "com.tencent.mm": { "m": 50, "max": 20000 } }
 * }
 * ```
 * The file is re-read at most every 2 seconds; a missing or invalid file yields null.
 */
internal object TmpConfigSource {
    private const val TTL_MS = 2_000L
    private const val FILE_PATH = ConfigKeys.TMP_CONFIG_PATH

    @Volatile private var loadedAt = 0L
    @Volatile private var cachedDefault: StepConfig? = null
    @Volatile private var cachedApps: Map<String, StepConfig> = emptyMap()

    fun invalidate() {
        loadedAt = 0L
    }

    fun defaultConfig(): StepConfig? {
        refresh()
        return cachedDefault
    }

    fun appConfig(packageName: String): StepConfig? {
        refresh()
        return cachedApps[packageName]
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        if (loadedAt != 0L && now - loadedAt < TTL_MS) return
        loadedAt = now
        val file = runCatching { File(FILE_PATH) }.getOrNull()
        if (file == null || !file.isFile || !file.canRead()) {
            cachedDefault = null
            cachedApps = emptyMap()
            return
        }
        runCatching {
            val root = JSONObject(file.readText())
            cachedDefault = root.optJSONObject("default")?.let { parse(it) }
            val apps = mutableMapOf<String, StepConfig>()
            root.optJSONObject("apps")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    val cfg = obj.optJSONObject(pkg)
                    if (cfg != null) apps[pkg] = parse(cfg)
                }
            }
            cachedApps = apps
        }.onFailure {
            cachedDefault = null
            cachedApps = emptyMap()
        }
    }

    private fun parse(o: JSONObject): StepConfig {
        val d = StepConfig.DEFAULT
        val auto = o.optBoolean("auto", true)
        val max = o.optInt("max", d.max)
        return StepConfig(
            m = o.optInt("m", d.m),
            max = max,
            auto = auto,
            enabled = o.optBoolean("enabled", o.optBoolean("on", true)),
            endHour = o.optInt("end", d.endHour),
            mode = StepMode.from(o.optString("mode", "")) ?: if (auto) StepMode.AUTO else StepMode.MULTIPLY,
            delivery = DeliveryMode.from(o.optString("delivery", "")) ?: DeliveryMode.REWRITE,
            dailyLimit = o.optInt("dailyLimit", max),
            jitter = o.optInt("jitter", d.jitter),
            cadence = o.optInt("cadence", 0),
            simulate = SimulateMode.from(o.optString("simulate", "")) ?: SimulateMode.OFF,
        ).normalized()
    }
}
