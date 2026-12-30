package com.eventlowop.zerotier_magisk_app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.eventlowop.zerotier_magisk_app.ui.ControllerScreen
import com.eventlowop.zerotier_magisk_app.ui.ControllerViewModel

class MainActivity : ComponentActivity() {
    private val model by viewModels<ControllerViewModel> {
        ControllerViewModel.Factory(application, (application as ControllerApplication).api, (application as ControllerApplication).lan)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ControllerScreen(model) }
    }
}
