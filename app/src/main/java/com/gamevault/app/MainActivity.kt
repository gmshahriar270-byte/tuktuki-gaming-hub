package com.gamevault.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    // Refreshes lists when coming back from another app
    private var tick by mutableIntStateOf(0)
    private var screen by mutableStateOf(Screen.HOME)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val store = GameStore(applicationContext)
        setContent {
            VaultTheme {
                Root(store = store, tick = tick, screen = screen, onScreen = { screen = it })
            }
        }
    }

    // Pressing the Home button (or the app icon) always returns to the home screen
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        screen = Screen.HOME
    }

    override fun onResume() {
        super.onResume()
        tick++
    }
}
