package com.apexterminal.pro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Chaquopy Python runtime before Compose UI mounts
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(applicationContext))
        }

        enableEdgeToEdge()
        setContent {
            ApexTerminalTheme {
                val vm: MainViewModel = viewModel()
                ApexTerminalApp(viewModel = vm)
            }
        }
    }
}
