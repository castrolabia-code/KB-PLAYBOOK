package com.castrolabs.kbplaybook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.castrolabs.kbplaybook.core.design.KbTheme
import com.castrolabs.kbplaybook.diagnostics.DiagnosticsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KbTheme {
                DiagnosticsScreen()
            }
        }
    }
}
