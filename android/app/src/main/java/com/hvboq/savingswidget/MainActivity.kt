package com.hvboq.savingswidget

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import com.hvboq.savingswidget.ui.DarkColors
import com.hvboq.savingswidget.ui.LightColors
import com.hvboq.savingswidget.ui.SavingsApp
import com.hvboq.savingswidget.ui.SavingsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val barStyle = if (dark) SystemBarStyle.dark(DarkColors.background.toArgb())
        else SystemBarStyle.light(LightColors.background.toArgb(), DarkColors.background.toArgb())
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        setContent {
            SavingsTheme { SavingsApp() }
        }
    }
}
