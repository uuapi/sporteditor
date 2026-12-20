package io.github.uuapi.sporteditor.module

import android.content.SharedPreferences
import android.provider.Settings
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.ConfigCodec
import io.github.uuapi.sporteditor.core.ConfigJson
import io.github.uuapi.sporteditor.core.ConfigKeys
import io.github.uuapi.sporteditor.core.StepConfig
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Hook-side configuration source (T8, revised in v1.2.0).
 *
 * Priority:
 *  1. libxposed remote preferences written by the manager app (group `sporteditor`);
 *  2. `Settings.Secure` key `sporteditor_config` (JSON document, written by the manager app via
 *     root `settings put secure ...`), cached with a 1 second TTL. Unlike the previous
 *     `/data/local/tmp` file this is readable by `untrusted_app` processes under SELinux;
 *  3. built-in defaults.
 *
 * Two cache layers keep the sensor hot path cheap:
 *  - resolved [StepConfig] objects are cached per package/default for 500 ms;
 *  - the Secure document is parsed at most once per second (failed reads are not cached so a
 *    cold start with no Context yet recovers on the next event).
 *
 * Every lookup is fail-open: a missing key, a reconnecting daemon or malformed JSON falls back to
 * the next source instead of throwing inside a hooked framework method.
 */
object RemoteConfig {

    private const val SNAPSHOT_TTL_MS = 500L

    private data class Cached(val config: StepConfig, val atNanos: Long)

    @Volatile
    private var prefs: SharedPreferences? = null

    private val cache = ConcurrentHashMap<String, Cached>()
    private val secure = SecureConfigSource()

    fun bind(module: XposedModule) {
        prefs = runCatching { module.getRemotePreferences(ConfigKeys.GROUP) }.getOrNull()
        cache.clear()
        secure.invalidate()
    }

    fun default(): StepConfig = cached(KEY_DEFAULT) { resolveDefault() }

    /** Per-app override when present, otherwise the global default. */
    fun forPackage(packageName: String): StepConfig = cached(packageName) { resolvePackage(packageName) }

    private fun cached(key: String, loader: () -> StepConfig): StepConfig {
        val now = System.nanoTime()
        cache[key]?.let { entry ->
            if (now - entry.atNanos in 0 until SNAPSHOT_TTL_MS * 1_000_000L) return entry.config
        }
        val config = loader()
        cache[key] = Cached(config, now)
        return config
    }

    private fun resolveDefault(): StepConfig {
        remote(ConfigKeys.DEFAULT_PREFIX)?.let { return it }
        secure.defaultConfig()?.let { return it }
        return StepConfig.DEFAULT
    }

    private fun resolvePackage(packageName: String): StepConfig {
        remote(ConfigKeys.prefixFor(packageName))?.let { return it }
        secure.appConfig(packageName)?.let { return it }
        return resolveDefault()
    }

    private fun remote(prefix: String): StepConfig? {
        val p = prefs ?: return null
        return runCatching {
            if (p.getInt(ConfigKeys.m(prefix), 0) != 0) ConfigCodec.read(p, prefix) else null
        }.getOrNull()
    }

    private const val KEY_DEFAULT = "\u0000default"
}

/**
 * `Settings.Secure` backed JSON source. `Settings.Secure.getString` needs no permission from the
 * reader and crosses SELinux app-data boundaries, which makes it suitable for sharing the
 * manager app's configuration with hooked target processes.
 */
internal class SecureConfigSource {

    private data class Snapshot(val default: StepConfig?, val apps: Map<String, StepConfig>)

    @Volatile private var loadedAtNanos = 0L
    @Volatile private var snapshot: Snapshot? = null

    fun invalidate() {
        loadedAtNanos = 0L
        snapshot = null
    }

    fun defaultConfig(): StepConfig? {
        refresh()
        return snapshot?.default
    }

    fun appConfig(packageName: String): StepConfig? {
        refresh()
        return snapshot?.apps?.get(packageName)
    }

    private fun refresh() {
        val now = System.nanoTime()
        if (loadedAtNanos != 0L && now - loadedAtNanos in 0 until TTL_NANOS) return
        // No Context yet (cold process): do not cache the failure, retry on the next event.
        val context = TargetContext.current() ?: return
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, ConfigKeys.SECURE_CONFIG_KEY)
        }.getOrNull()
        loadedAtNanos = now
        snapshot = if (raw.isNullOrBlank()) null else runCatching { parse(raw) }.getOrNull()
    }

    private fun parse(text: String): Snapshot {
        val root = JSONObject(text)
        val apps = HashMap<String, StepConfig>()
        root.optJSONObject("apps")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                obj.optJSONObject(pkg)?.let { apps[pkg] = ConfigJson.parse(it) }
            }
        }
        return Snapshot(default = root.optJSONObject("default")?.let { ConfigJson.parse(it) }, apps = apps)
    }

    private companion object {
        const val TTL_NANOS = 1_000_000_000L
    }
}
