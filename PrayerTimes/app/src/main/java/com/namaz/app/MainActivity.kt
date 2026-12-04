package com.namaz.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.namaz.app.ui.NamazNavHost
import com.namaz.app.ui.theme.NamazTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NamazTheme {
                NamazNavHost()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Пользователь мог выдать разрешение на точные будильники в настройках.
        (application as NamazApp).rescheduleAsync()
    }
}
