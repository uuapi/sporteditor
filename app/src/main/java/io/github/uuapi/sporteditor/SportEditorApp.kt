package io.github.uuapi.sporteditor

import android.app.Application
import com.uuapi.uikit.UiKit

class SportEditorApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // COUI-Kit must be initialised once per process before any Compose UI is created.
        UiKit.initialize()
    }
}
