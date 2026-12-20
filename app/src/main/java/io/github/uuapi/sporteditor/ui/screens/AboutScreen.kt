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
import androidx.compose.ui.res.painterResource
import com.uuapi.apkuikit.ConfirmDialog
import com.uuapi.apkuikit.templates.AboutLink
import com.uuapi.apkuikit.templates.AboutTemplate
import io.github.uuapi.sporteditor.BuildConfig
import io.github.uuapi.sporteditor.R
import io.github.uuapi.sporteditor.ui.LocalToastHost
import io.github.uuapi.sporteditor.ui.openExternalUrl

/**
 * About page built on apkuikit's [AboutTemplate] (avatar, name, version, description, grouped
 * links and a licenses row). Reached from Appearance → 关于; the root scaffold provides the
 * back arrow and title.
 */
@Composable
fun AboutScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val toast = LocalToastHost.current
    var showLicenses by remember { mutableStateOf(false) }

    val links = remember(context, toast) {
        listOf(
            AboutLink(
                title = "项目主页",
                summary = "github.com/uuapi/sporteditor",
                icon = R.drawable.ic_open_in_new,
                onClick = {
                    if (!openExternalUrl(context, "https://github.com/uuapi/sporteditor")) {
                        toast.error("没有可用的浏览器")
                    }
                },
            ),
            AboutLink(
                title = "源码来源",
                summary = "YiuChoi/SportEditor · 原作者 蔡小木（2016）",
                icon = R.drawable.ic_nav_apps,
                onClick = {
                    if (!openExternalUrl(context, "https://github.com/YiuChoi/SportEditor")) {
                        toast.error("没有可用的浏览器")
                    }
                },
            ),
            AboutLink(
                title = "组件库 apkuikit",
                summary = "COUI-Kit 17.0.1 · Miuix 0.9.4 · Mochi 0.5.0",
                icon = R.drawable.ic_code,
                onClick = {
                    if (!openExternalUrl(context, "https://github.com/uuapi/apkuikit")) {
                        toast.error("没有可用的浏览器")
                    }
                },
            ),
        )
    }

    AboutTemplate(
        appName = "运动修改器",
        version = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · GPL-3.0",
        modifier = Modifier.fillMaxSize(),
        description = "基于 LSPosed libxposed API 102 的计步改装模块。设置界面由 apkuikit 0.11.0 的四套组件皮肤驱动：COUI、MIUIX、Mochi 与 Material 3。",
        icon = { iconModifier ->
            Image(
                painter = painterResource(R.drawable.ic_launcher),
                contentDescription = null,
                modifier = iconModifier,
            )
        },
        links = links,
        onLicenses = { showLicenses = true },
        licensesLabel = "开源许可",
        contentPadding = contentPadding,
    )

    if (showLicenses) {
        ConfirmDialog(
            visible = true,
            title = "开源许可",
            message = "运动修改器以 GPL-3.0 发布。\n\n" +
                "界面组件：\n" +
                "• ApkUiKit 0.11.0 — GPL-3.0\n" +
                "• COUI-Kit 17.0.1 — MPL-2.0\n" +
                "• Miuix 0.9.4 — Apache-2.0\n" +
                "• Mochi Compose 0.5.0 — Apache-2.0\n" +
                "• MaterialKolor 5.0.1 / Liquid 1.1.1 — Apache-2.0\n" +
                "• libxposed API 102 — Apache-2.0\n\n" +
                "完整归属见仓库 NOTICE 文件。",
            confirmLabel = "知道了",
            dismissLabel = "关闭",
            onConfirm = { showLicenses = false },
            onDismiss = { showLicenses = false },
        )
    }
}
