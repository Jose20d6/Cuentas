package com.miscuentas.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.miscuentas.app.notify.DueCheckWorker
import com.miscuentas.app.ui.AppRoot
import com.miscuentas.app.ui.theme.MisCuentasTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DueCheckWorker.schedule(this)
        setContent {
            MisCuentasTheme { AppRoot() }
        }
    }
}
