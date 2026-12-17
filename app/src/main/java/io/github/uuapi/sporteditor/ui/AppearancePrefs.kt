package io.github.uuapi.sporteditor.ui

import android.content.Context
import com.uuapi.uikit.theme.AppearanceSettings
import com.uuapi.uikit.theme.ColorMode
import com.uuapi.uikit.theme.ColorSpecOption
import com.uuapi.uikit.theme.ContrastOption
import com.uuapi.uikit.theme.KeyColors
import com.uuapi.uikit.theme.PaletteStyleOption
import com.uuapi.uikit.theme.UiStyle

/** Persists [AppearanceSettings] using the same flat key layout as the uikit sample. */
object AppearancePrefs {
    private const val PREFS = "sporteditor_appearance"
    private const val KEY_STYLE = "uiStyle"
    private const val KEY_COLOR_MODE = "colorMode"
    private const val KEY_COLOR = "keyColor"
    private const val KEY_PALETTE = "paletteStyle"
    private const val KEY_SPEC = "colorSpec"
    private const val KEY_CONTRAST = "contrast"
    private const val KEY_FROSTED = "frosted"
    private const val KEY_GUIDE_SEEN = "guideSeen"

    /** Only COUI and MIUIX are offered; legacy values fall back to COUI. */
    val supportedSkins: List<UiStyle> = listOf(UiStyle.COUI, UiStyle.MIUIX)

    fun load(context: Context): AppearanceSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val style = UiStyle.from(p.getString(KEY_STYLE, null)).let { if (it in supportedSkins) it else UiStyle.COUI }
        return AppearanceSettings(
            uiStyle = style,
            colorMode = ColorMode.from(p.getString(KEY_COLOR_MODE, null)),
            keyColor = p.getInt(KEY_COLOR, KeyColors.DEFAULT_SEED),
            paletteStyle = PaletteStyleOption.from(p.getString(KEY_PALETTE, null)),
            colorSpec = ColorSpecOption.from(p.getString(KEY_SPEC, null)),
            contrast = ContrastOption.from(p.getString(KEY_CONTRAST, null)),
        )
    }

    fun save(context: Context, appearance: AppearanceSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_STYLE, appearance.uiStyle.key)
            .putString(KEY_COLOR_MODE, appearance.colorMode.key)
            .putInt(KEY_COLOR, appearance.keyColor)
            .putString(KEY_PALETTE, appearance.paletteStyle.key)
            .putString(KEY_SPEC, appearance.colorSpec.key)
            .putString(KEY_CONTRAST, appearance.contrast.key)
            .apply()
    }

    fun loadFrosted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_FROSTED, false)

    fun saveFrosted(context: Context, frosted: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_FROSTED, frosted).apply()
    }

    fun loadGuideSeen(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_GUIDE_SEEN, false)

    fun markGuideSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_GUIDE_SEEN, true).apply()
    }
}
