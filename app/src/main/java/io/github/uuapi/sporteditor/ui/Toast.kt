package io.github.uuapi.sporteditor.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.uuapi.apkuikit.ToastHostState

/**
 * In-app toast host shared by every screen. The root provides the state and renders one
 * [com.uuapi.apkuikit.ToastHost] above the floating tab bar; screens call `success / warning /
 * error / info` instead of the platform Toast so feedback follows the active apkuikit skin.
 */
val LocalToastHost = staticCompositionLocalOf { ToastHostState() }
