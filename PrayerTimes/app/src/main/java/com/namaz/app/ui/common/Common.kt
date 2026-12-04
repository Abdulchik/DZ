package com.namaz.app.ui.common

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.namaz.app.AppContainer
import com.namaz.app.NamazApp

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as NamazApp).container

val Application.container: AppContainer get() = (this as NamazApp).container
