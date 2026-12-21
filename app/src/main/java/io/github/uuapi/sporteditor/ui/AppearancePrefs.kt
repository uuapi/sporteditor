package io.github.uuapi.sporteditor.ui

import android.content.Context
import androidx.core.content.edit
import com.uuapi.apkuikit.theme.ApkUiStyle
import com.uuapi.apkuikit.theme.AppearanceSettings
import com.uuapi.apkuikit.theme.ColorMode
import com.uuapi.apkuikit.theme.ColorSpecOption
import com.uuapi.apkuikit.theme.ContrastOption
import com.uuapi.apkuikit.theme.KeyColors
import com.uuapi.apkuikit.theme.PaletteStyleOption

/**
 * Persists [AppearanceSettings] in a flat key layout compatible with apkuikit's sample app.
 *
 * All four apkuikit skins (COUI / MIUIX / MOCHI / MATERIAL) are offered. Values written by
 * older builds under `uiStyle` (including legacy `nothing`, which apkuikit maps to MOCHI) are
 * read transparently and migrated to the new `apkUiStyle` key on the next save.
 */
object AppearancePrefs {
    private const val PREFS = "sporteditor_appearance"
    private const val KEY_STYLE = "apkUiStyle"
    private const val LEGACY_KEY_STYLE = "uiStyle"
    private const val KEY_COLOR_MODE = "colorMode"
    private const val KEY_COLOR = "keyColor"
    private const val KEY_PALETTE = "paletteStyle"
    private const val KEY_SPEC = "colorSpec"
    private const val KEY_CONTRAST = "contrast"
    private const val KEY_FROSTED = "frosted"
    private const val KEY_GUIDE_SEEN = "guideSeen"

    /** Every skin shipped by apkuikit; `ApkUiStyle.from` falls back to COUI for unknown values. */
    val supportedSkins: List<ApkUiStyle> = ApkUiStyle.entries

    fun load(context: Context): AppearanceSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storedKey = p.getString(KEY_STYLE, null) ?: p.getString(LEGACY_KEY_STYLE, null)
        return AppearanceSettings(
            apkUiStyle = ApkUiStyle.from(storedKey),
            colorMode = ColorMode.from(p.getString(KEY_COLOR_MODE, null)),
            keyColor = p.getInt(KEY_COLOR, KeyColors.DEFAULT_SEED),
            paletteStyle = PaletteStyleOption.from(p.getString(KEY_PALETTE, null)),
            colorSpec = ColorSpecOption.from(p.getString(KEY_SPEC, null)),
            contrast = ContrastOption.from(p.getString(KEY_CONTRAST, null)),
        )
    }

    fun save(context: Context, appearance: AppearanceSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_STYLE, appearance.apkUiStyle.key)
            remove(LEGACY_KEY_STYLE)
            putString(KEY_COLOR_MODE, appearance.colorMode.key)
            putInt(KEY_COLOR, appearance.keyColor)
            putString(KEY_PALETTE, appearance.paletteStyle.key)
            putString(KEY_SPEC, appearance.colorSpec.key)
            putString(KEY_CONTRAST, appearance.contrast.key)
        }
    }

    fun loadFrosted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_FROSTED, false)

    fun saveFrosted(context: Context, frosted: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_FROSTED, frosted) }
    }

    fun loadGuideSeen(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_GUIDE_SEEN, false)

    fun markGuideSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_GUIDE_SEEN, true) }
    }
}
