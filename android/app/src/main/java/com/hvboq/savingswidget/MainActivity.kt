package com.hvboq.savingswidget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.hvboq.savingswidget.ui.SavingsApp
import com.hvboq.savingswidget.ui.SavingsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SavingsTheme {
                SavingsApp()
            }
        }
    }
}
