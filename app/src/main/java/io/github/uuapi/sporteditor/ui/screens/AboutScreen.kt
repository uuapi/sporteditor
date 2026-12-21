package io.github.uuapi.sporteditor.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.uuapi.apkuikit.ConfirmDialog
import com.uuapi.apkuikit.templates.AboutLink
import com.uuapi.apkuikit.templates.AboutTemplate
import io.github.uuapi.sporteditor.BuildConfig
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.ui.LocalToastHost
import io.github.uuapi.sporteditor.ui.openExternalUrl

/**
 * About page built on apkuikit's AboutTemplate (avatar, name, version, description, links and
 * a licenses row). Reached from Appearance → 关于; the root scaffold provides the back arrow
 * and title.
 */
@Composable
fun AboutScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val toast = LocalToastHost.current
    var showLicenses by remember { mutableStateOf(false) }
    val projectUrl = "https://github.com/uuapi/sporteditor"
    val sourceUrl = "https://github.com/YiuChoi/SportEditor"

    val links = listOf(
        AboutLink(
            title = stringResource(R.string.about_project_title),
            summary = stringResource(R.string.about_project_summary),
            icon = R.drawable.ic_open_in_new,
            onClick = {
                if (!openExternalUrl(context, projectUrl)) {
                    toast.error(resources.getString(R.string.toast_no_browser))
                }
            },
        ),
        AboutLink(
            title = stringResource(R.string.about_source_title),
            summary = stringResource(R.string.about_source_summary),
            icon = R.drawable.ic_nav_apps,
            onClick = {
                if (!openExternalUrl(context, sourceUrl)) {
                    toast.error(resources.getString(R.string.toast_no_browser))
                }
            },
        ),
    )

    AboutTemplate(
        appName = stringResource(R.string.app_name),
        version = stringResource(
            R.string.about_version,
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_CODE,
        ),
        modifier = Modifier.fillMaxSize(),
        description = stringResource(R.string.about_description),
        icon = { iconModifier ->
            Image(
                painter = painterResource(R.drawable.ic_launcher),
                contentDescription = null,
                modifier = iconModifier,
            )
        },
        links = links,
        onLicenses = { showLicenses = true },
        licensesLabel = stringResource(R.string.about_licenses_label),
        contentPadding = contentPadding,
    )

    if (showLicenses) {
        ConfirmDialog(
            visible = true,
            title = stringResource(R.string.about_licenses_title),
            message = stringResource(R.string.about_licenses_message),
            confirmLabel = stringResource(R.string.dialog_got_it),
            dismissLabel = stringResource(R.string.dialog_close),
            onConfirm = { showLicenses = false },
            onDismiss = { showLicenses = false },
        )
    }
}
