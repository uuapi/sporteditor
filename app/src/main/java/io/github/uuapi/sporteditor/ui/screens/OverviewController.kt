package io.github.uuapi.sporteditor.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.uuapi.apkuikit.ApkUiState
import com.uuapi.apkuikit.SheetAction
import com.uuapi.apkuikit.ToastHostState
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.core.ConfigKeys
import io.github.uuapi.sporteditor.module.Diagnostics
import io.github.uuapi.sporteditor.module.SecureConfigPublisher
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.LocalToastHost
import io.github.uuapi.sporteditor.ui.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State holder for the overview screen's tool actions: pull-to-refresh, the tools sheet,
 * Settings.Secure backup, JSON export/import, log export and diagnostics. Keeping this out of
 * the screen composable lets the screen stay a pure layout function.
 */
@Stable
class OverviewController internal constructor(
    private val context: Context,
    private val appContext: Context,
    private val repo: SettingsRepository,
    private val toast: ToastHostState,
    private val scope: CoroutineScope,
    private val onRevision: () -> Unit,
) {
    var showTools by mutableStateOf(false)
    var pendingImport by mutableStateOf<String?>(null)
    var diagState by mutableStateOf<ApkUiState<String>?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set

    val tools: List<SheetAction> = listOf(
        SheetAction(
            icon = R.drawable.ic_code,
            label = context.getString(R.string.tool_export_config),
            description = context.getString(R.string.tool_export_config_desc),
            primary = true,
            onClick = {
                showTools = false
                copyToClipboard(context, "sporteditor-config", repo.configJson())
                toast.success(context.getString(R.string.toast_config_copied))
            },
        ),
        SheetAction(
            icon = R.drawable.ic_nav_apps,
            label = context.getString(R.string.tool_import_config),
            description = context.getString(R.string.tool_import_config_desc),
            onClick = {
                showTools = false
                val text = readClipboard(context)
                if (text.isNullOrBlank()) {
                    toast.warning(context.getString(R.string.toast_clipboard_empty))
                } else {
                    pendingImport = text
                }
            },
        ),
        SheetAction(
            icon = R.drawable.ic_qs_tile,
            label = context.getString(R.string.tool_health_sync),
            description = context.getString(R.string.tool_health_sync_desc),
            onClick = {
                showTools = false
                launchHealth?.invoke()
            },
        ),
        SheetAction(
            icon = R.drawable.ic_notifications,
            label = context.getString(R.string.tool_copy_logs),
            description = context.getString(R.string.tool_copy_logs_desc),
            onClick = {
                showTools = false
                copyLogs()
            },
        ),
        SheetAction(
            icon = R.drawable.ic_dashboard,
            label = context.getString(R.string.tool_publish_secure),
            description = context.getString(R.string.tool_publish_secure_desc),
            onClick = {
                showTools = false
                publishSecure()
            },
        ),
        SheetAction(
            icon = R.drawable.ic_refresh,
            label = context.getString(R.string.tool_read_states),
            description = context.getString(R.string.tool_read_states_desc),
            onClick = {
                showTools = false
                loadDiagnostics()
            },
        ),
    )

    /** Filled by [rememberOverviewController] once the Health Connect launcher exists. */
    internal var launchHealth: (() -> Unit)? = null

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            withContext(Dispatchers.IO) { repo.pushAll() }
            delay(350)
            refreshing = false
            onRevision()
            if (repo.serviceBound) {
                toast.success(context.getString(R.string.toast_refreshed_remote))
            } else {
                toast.info(context.getString(R.string.toast_refreshed_local))
            }
        }
    }

    fun confirmImport() {
        val candidate = pendingImport ?: return
        pendingImport = null
        if (repo.importConfigJson(candidate)) {
            onRevision()
            toast.success(context.getString(R.string.toast_import_ok))
        } else {
            toast.error(context.getString(R.string.toast_import_failed))
        }
    }

    fun dismissImport() {
        pendingImport = null
    }

    fun loadDiagnostics() {
        diagState = ApkUiState.Loading
        scope.launch {
            val packages = TargetCatalog.all
                .filter { repo.configFor(it.packageName).enabled }
                .map { it.packageName }
            val result = withContext(Dispatchers.IO) {
                if (packages.isEmpty()) {
                    context.getString(R.string.diag_empty_no_enabled)
                } else {
                    val states = Diagnostics.readTargetStates(packages)
                    if (states.isEmpty()) {
                        context.getString(R.string.diag_empty_no_file)
                    } else {
                        val lines = states.take(8).map { st ->
                            val values = st.lastReported.entries.joinToString(", ") { (type, v) ->
                                val tag = when (type) {
                                    -2 -> context.getString(R.string.diag_tag_unified)
                                    -1 -> context.getString(R.string.diag_tag_synth)
                                    else -> type.toString()
                                }
                                "$tag=" + "%.1f".format(v)
                            }.ifEmpty { context.getString(R.string.diag_no_values) }
                            context.getString(R.string.diag_line, st.packageName, values)
                        }
                        lines.joinToString("\n") +
                            if (states.size > 8) context.getString(R.string.diag_more, states.size) else ""
                    }
                }
            }
            diagState = ApkUiState.Content(result)
        }
    }

    fun dismissDiagnostics() {
        diagState = null
    }

    private fun publishSecure() {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val json = repo.configJson()
                val published = SecureConfigPublisher.publish(json)
                if (!published.ok) {
                    published
                } else {
                    val stored = runCatching {
                        Settings.Secure.getString(appContext.contentResolver, ConfigKeys.SECURE_CONFIG_KEY)
                    }.getOrNull()
                    SecureConfigPublisher.Result(stored == json, published.output)
                }
            }
            if (result.ok) {
                toast.success(context.getString(R.string.toast_publish_ok))
            } else {
                val detail = result.output.ifBlank { context.getString(R.string.publish_failure_hint) }
                toast.error(context.getString(R.string.toast_publish_failed, detail))
            }
        }
    }

    private fun copyLogs() {
        scope.launch {
            val logs = withContext(Dispatchers.IO) { Diagnostics.readLogs() }
            if (logs.isBlank()) {
                toast.warning(context.getString(R.string.toast_logs_empty))
            } else {
                copyToClipboard(context, "sporteditor-log", logs)
                toast.success(context.getString(R.string.toast_logs_copied, logs.lines().size))
            }
        }
    }
}

@Composable
fun rememberOverviewController(
    repo: SettingsRepository,
    onRevision: () -> Unit,
): OverviewController {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val toast = LocalToastHost.current
    val healthSync = rememberHealthSync(repo)
    val controller = remember(repo, toast, scope) {
        OverviewController(context, appContext, repo, toast, scope, onRevision)
    }
    controller.launchHealth = healthSync
    return controller
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun readClipboard(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}
