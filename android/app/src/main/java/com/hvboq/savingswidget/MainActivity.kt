package com.hvboq.savingswidget

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import com.hvboq.savingswidget.ui.DarkColors
import com.hvboq.savingswidget.ui.DeepLinkRequest
import com.hvboq.savingswidget.ui.SavingsApp
import com.hvboq.savingswidget.ui.SavingsTheme
import com.hvboq.savingswidget.ui.createDeepLinkRequest

/** `ACTION_VIEW` 딥링크만 허용하고, 최근 앱(Recents)에서 재실행된 오래된 딥링크 Intent는 다시 소비하지 않는다. */
internal fun shouldHandleDeepLinkIntent(flags: Int, action: String? = Intent.ACTION_VIEW): Boolean =
    action == Intent.ACTION_VIEW && (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0

class MainActivity : ComponentActivity() {
    private var pendingDeepLink by mutableStateOf<DeepLinkRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        applySystemBars(isDark)

        // 최초 실행 시에만 런치 Intent의 딥링크를 읽고, 구성 변경 시에는 미소비 딥링크만 복원한다.
        pendingDeepLink = if (savedInstanceState == null) {
            val launchIntent = intent
            if (launchIntent != null && shouldHandleDeepLinkIntent(launchIntent.flags, launchIntent.action)) {
                createDeepLinkRequest(launchIntent.dataString)
            } else {
                null
            }
        } else {
            val savedId = savedInstanceState.getString(KEY_DEEP_LINK_ID)
            val savedUri = savedInstanceState.getString(KEY_DEEP_LINK_URI)
            if (savedId != null && savedUri != null) {
                createDeepLinkRequest(savedUri, id = savedId)
            } else {
                null
            }
        }

        setContent {
            val darkTheme = isSystemInDarkTheme()
            DisposableEffect(darkTheme) {
                applySystemBars(darkTheme)
                onDispose {}
            }
            SavingsTheme(darkTheme = darkTheme) {
                SavingsApp(
                    pendingDeepLink = pendingDeepLink,
                    onConsumeDeepLink = { consumedId ->
                        if (pendingDeepLink?.id == consumedId) {
                            pendingDeepLink = null
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (shouldHandleDeepLinkIntent(intent.flags, intent.action)) {
            createDeepLinkRequest(intent.dataString)?.let { request ->
                pendingDeepLink = request
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingDeepLink?.let { request ->
            outState.putString(KEY_DEEP_LINK_ID, request.id)
            outState.putString(KEY_DEEP_LINK_URI, request.rawUri)
        }
    }

    private fun applySystemBars(darkTheme: Boolean) {
        val barStyle = if (darkTheme) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, DarkColors.background.toArgb())
        }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
    }

    private companion object {
        const val KEY_DEEP_LINK_ID = "pending_deep_link_id"
        const val KEY_DEEP_LINK_URI = "pending_deep_link_uri"
    }
}
