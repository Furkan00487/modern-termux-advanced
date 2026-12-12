package com.termux.app.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.termux.app.settings.screens.TermuxWebViewerScreen
import com.termux.app.settings.theme.ModernTermuxTheme
import com.termux.shared.interact.ShareUtils
import com.termux.shared.webkit.TermuxWebViewHelper

/**
 * Edge-to-edge Material 3 Expressive WebView activity for viewing terminal URLs and verified App Links in-app.
 */
class TermuxWebViewerActivity : ComponentActivity() {

    private data class WebViewerRequest(val title: String, val url: String)

    private var viewerRequest by mutableStateOf<WebViewerRequest?>(null)

    companion object {
        private const val EXTRA_TITLE = "com.termux.app.webviewer.EXTRA_TITLE"
        private const val EXTRA_URL = "com.termux.app.webviewer.EXTRA_URL"

        @JvmStatic
        fun createIntent(context: Context, title: String?, url: String): Intent =
            Intent(context, TermuxWebViewerActivity::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_URL, url)
            }

        @JvmStatic
        fun openInExternalBrowser(context: Context, url: String) {
            val trimmed = url.trim()
            if (!TermuxWebViewHelper.isHttpOrHttpsUrl(trimmed)) {
                ShareUtils.openUrl(context, trimmed)
                return
            }
            val targetUri = Uri.parse(trimmed)
            val selectorIntent = Intent(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                data = Uri.fromParts("http", "", null)
            }
            val browserIntent = Intent(Intent.ACTION_VIEW, targetUri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                selector = selectorIntent
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            runCatching { context.startActivity(browserIntent) }
                .recoverCatching {
                    val mainBrowserIntent = Intent.makeMainSelectorActivity(
                        Intent.ACTION_MAIN,
                        Intent.CATEGORY_APP_BROWSER,
                    ).apply {
                        data = targetUri
                        if (context !is Activity) {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    context.startActivity(mainBrowserIntent)
                }
                .onFailure { ShareUtils.openUrl(context, trimmed) }
        }
    }

    private fun resolveRequest(targetIntent: Intent?): WebViewerRequest? {
        if (targetIntent == null) return null
        val rawUrl = targetIntent.getStringExtra(EXTRA_URL)?.trim()?.takeIf { it.isNotEmpty() }
            ?: targetIntent.dataString?.trim().orEmpty()
        if (!TermuxWebViewHelper.isHttpOrHttpsUrl(rawUrl)) return null
        val title = targetIntent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: TermuxWebViewHelper.extractHostLabel(rawUrl).ifBlank { rawUrl }
        return WebViewerRequest(title = title, url = rawUrl)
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

        val initialRequest = resolveRequest(intent)
        if (initialRequest == null) {
            finish()
            return
        }
        viewerRequest = initialRequest

        setContent {
            val activeRequest = viewerRequest ?: return@setContent
            ModernTermuxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    TermuxWebViewerScreen(
                        initialTitle = activeRequest.title,
                        initialUrl = activeRequest.url,
                        onBack = { finish() },
                        onOpenInBrowser = { targetUrl -> openInExternalBrowser(this, targetUrl) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resolveRequest(intent)?.let { viewerRequest = it }
    }
}
