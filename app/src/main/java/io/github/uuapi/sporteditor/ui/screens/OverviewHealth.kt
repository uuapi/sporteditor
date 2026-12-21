package io.github.uuapi.sporteditor.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.health.HealthConnectWriter
import io.github.uuapi.sporteditor.ui.LocalToastHost
import io.github.uuapi.sporteditor.ui.SettingsRepository
import kotlinx.coroutines.launch

/**
 * Returns an action that writes today's steps to Health Connect, requesting the write
 * permission on first use. Kept next to the overview screen so the screen itself stays focused
 * on layout.
 */
@Composable
fun rememberHealthSync(repo: SettingsRepository): () -> Unit {
    val context = LocalContext.current
    val resources = LocalResources.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val toast = LocalToastHost.current
    val writePermission = remember { HealthPermission.getWritePermission(StepsRecord::class) }

    val doWrite: () -> Unit = {
        scope.launch {
            val steps = HealthConnectWriter.targetSteps(repo.defaultConfig())
            val outcome = HealthConnectWriter.instance.applySteps(appContext, steps)
            if (outcome.ok) {
                val readBack = outcome.readBack?.let { resources.getString(R.string.toast_health_read_back, it) }.orEmpty()
                toast.success(
                    resources.getString(
                        R.string.toast_health_written,
                        outcome.written,
                        outcome.sessions,
                        readBack,
                    ),
                )
            } else {
                toast.error(resources.getString(R.string.toast_health_failed))
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (granted.contains(writePermission)) {
            doWrite()
        } else {
            toast.warning(resources.getString(R.string.toast_health_permission_denied))
        }
    }

    val currentWrite by rememberUpdatedState(doWrite)
    return remember(resources, repo, permissionLauncher) {
        {
            scope.launch {
                if (HealthConnectWriter.instance.clientOrNull(appContext) == null) {
                    toast.warning(resources.getString(R.string.toast_health_not_available))
                } else if (HealthConnectWriter.instance.hasWritePermission(appContext)) {
                    currentWrite()
                } else {
                    permissionLauncher.launch(setOf(writePermission))
                }
            }
        }
    }
}
