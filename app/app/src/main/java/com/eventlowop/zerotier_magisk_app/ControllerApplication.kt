package com.eventlowop.zerotier_magisk_app

import android.app.Application
import com.eventlowop.zerotier_magisk_app.data.ZtApi
import com.eventlowop.zerotier_magisk_app.data.LanStore
import java.io.File

class ControllerApplication : Application() {
    private val appData by lazy { File(applicationInfo.dataDir, "app_flutter") }
    val lan by lazy { LanStore(appData) }
    val api by lazy {
        // Flutter's application documents directory is the app's private
        // app_flutter directory, not its shared external storage directory.
        // This folder name is a module protocol constant (see magisk/lib.sh).
        ZtApi(appData)
    }
}
