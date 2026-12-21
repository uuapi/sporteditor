package io.github.uuapi.sporteditor.ui

import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.uuapi.sporteditor.R

/**
 * Quick Settings tile: toggles the **default** enable switch (`default.on`).
 *
 * Per-app overrides are left untouched, matching the "默认启用" switch on the overview screen.
 * The service lives in the manager app process and binds the libxposed service so the toggle is
 * mirrored to remote preferences immediately once connected.
 */
class SportEditorTileService : TileService() {

    private var repo: SettingsRepository? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onStartListening() {
        super.onStartListening()
        ensureRepo()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val r = ensureRepo()
        val cfg = r.defaultConfig()
        r.saveDefault(cfg.copy(enabled = !cfg.enabled))
        updateTile()
    }

    private fun ensureRepo(): SettingsRepository {
        repo?.let { return it }
        val created = SettingsRepository(applicationContext)
        repo = created
        runCatching {
            XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(service: XposedService) {
                    created.attachService(service)
                    mainHandler.post { updateTile() }
                }

                override fun onServiceDied(service: XposedService) {
                    created.attachService(null)
                    mainHandler.post { updateTile() }
                }
            })
        }
        return created
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val enabled = repo?.defaultConfig()?.enabled == true
        tile.label = getString(R.string.app_name)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = getString(if (enabled) R.string.tile_subtitle_on else R.string.tile_subtitle_off)
        tile.updateTile()
    }
}
