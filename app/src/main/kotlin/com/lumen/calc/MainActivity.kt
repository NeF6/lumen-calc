package com.lumen.calc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialTab = intent?.getStringExtra("tab")
        val initialSci = intent?.getBooleanExtra("sci", false) ?: false
        val initialAutostart = intent?.getBooleanExtra("autostart", false) ?: false
        setContent {
            LumenApp(
                initialTab = initialTab,
                initialScientific = initialSci,
                initialAutostartPomodoro = initialAutostart,
            )
        }
    }
}
