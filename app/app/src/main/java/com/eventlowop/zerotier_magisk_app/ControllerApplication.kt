package com.eventlowop.zerotier_magisk_app

import android.app.Application
import com.eventlowop.zerotier_magisk_app.data.ZtApi
import java.io.File

class ControllerApplication : Application() {
    val api by lazy {
        // Flutter's application documents directory is the app's private
        // app_flutter directory, not its shared external storage directory.
        // This folder name is a module protocol constant (see magisk/lib.sh).
        ZtApi(File(applicationInfo.dataDir, "app_flutter"))
    }
}
