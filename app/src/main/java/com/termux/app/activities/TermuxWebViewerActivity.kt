package com.termux.app.activities

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.termux.app.settings.screens.TermuxWebViewerScreen
import com.termux.app.settings.theme.ModernTermuxTheme
import com.termux.shared.interact.ShareUtils

/**
 * Edge-to-edge Material 3 Expressive WebView activity for viewing terminal URLs in-app.
 */
class TermuxWebViewerActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_TITLE = "com.termux.app.webviewer.EXTRA_TITLE"
        private const val EXTRA_URL = "com.termux.app.webviewer.EXTRA_URL"

        @JvmStatic
        fun createIntent(context: Context, title: String?, url: String): Intent =
            Intent(context, TermuxWebViewerActivity::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_URL, url)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)

        val initialUrl = intent?.getStringExtra(EXTRA_URL)?.trim().orEmpty()
        if (initialUrl.isEmpty()) {
            finish()
            return
        }
        val initialTitle = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: initialUrl

        setContent {
            ModernTermuxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    TermuxWebViewerScreen(
                        initialTitle = initialTitle,
                        initialUrl = initialUrl,
                        onBack = { finish() },
                        onOpenInBrowser = { targetUrl -> ShareUtils.openUrl(this, targetUrl) },
                    )
                }
            }
        }
    }
}
