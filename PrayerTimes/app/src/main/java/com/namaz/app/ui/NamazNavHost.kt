package com.namaz.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.namaz.app.ui.home.HomeScreen
import com.namaz.app.ui.importing.ImportScreen
import com.namaz.app.ui.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val IMPORT = "import"
    const val SETTINGS = "settings"
}

@Composable
fun NamazNavHost() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onImport = { nav.navigate(Routes.IMPORT) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.IMPORT) {
            ImportScreen(onDone = { nav.popBackStack() }, onBack = { nav.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { nav.popBackStack() }, onImport = { nav.navigate(Routes.IMPORT) })
        }
    }
}
