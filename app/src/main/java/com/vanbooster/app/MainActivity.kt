package com.vanbooster.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.vanbooster.app.ui.VanBoosterApp
import com.vanbooster.app.ui.theme.VanBoosterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            VanBoosterTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    VanBoosterApp()
                }
            }
        }
    }
}
