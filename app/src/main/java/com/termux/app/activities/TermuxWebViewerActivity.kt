package com.termux.app.activities

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.termux.R
import com.termux.app.settings.screens.TermuxWebViewerScreen
import com.termux.app.settings.theme.ModernTermuxTheme
import com.termux.shared.interact.ShareUtils
import com.termux.shared.webkit.TermuxWebViewHelper

/**
 * Edge-to-edge Material 3 Expressive WebView activity for viewing terminal URLs and verified App Links in-app.
 */
class TermuxWebViewerActivity : AppCompatActivity() {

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
        fun tryOpenExternalBrowserOnly(context: Context, url: String): Boolean {
            val trimmed = url.trim()
            if (!TermuxWebViewHelper.isHttpOrHttpsUrl(trimmed)) {
                return false
            }
            val targetUri = trimmed.toUri()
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
            if (runCatching { context.startActivity(browserIntent) }.isSuccess) {
                return true
            }

            val mainBrowserIntent = Intent.makeMainSelectorActivity(
                Intent.ACTION_MAIN,
                Intent.CATEGORY_APP_BROWSER,
            ).apply {
                data = targetUri
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            return runCatching { context.startActivity(mainBrowserIntent) }.isSuccess
        }

        @JvmStatic
        fun openInExternalBrowser(context: Context, url: String) {
            val trimmed = url.trim()
            if (!TermuxWebViewHelper.isHttpOrHttpsUrl(trimmed) || !tryOpenExternalBrowserOnly(context, trimmed)) {
                ShareUtils.openUrl(context, trimmed)
            }
        }

        @JvmStatic
        fun openDownloadWithBrowserOrManager(
            context: Context,
            url: String,
            userAgent: String? = null,
            contentDisposition: String? = null,
            mimetype: String? = null,
        ): Boolean {
            val trimmed = url.trim()
            if (!TermuxWebViewHelper.isHttpOrHttpsUrl(trimmed)) {
                ShareUtils.openUrl(context, trimmed)
                return false
            }
            if (tryOpenExternalBrowserOnly(context, trimmed)) {
                return true
            }
            if (enqueueDownloadManager(context, trimmed, userAgent, contentDisposition, mimetype)) {
                return true
            }
            ShareUtils.openUrl(context, trimmed)
            return false
        }

        @JvmStatic
        internal fun enqueueDownloadManager(
            context: Context,
            url: String,
            userAgent: String?,
            contentDisposition: String?,
            mimetype: String?,
        ): Boolean {
            val downloadManager = ContextCompat.getSystemService(context, DownloadManager::class.java) ?: return false
            val guessedName = URLUtil.guessFileName(url, contentDisposition, mimetype)
            val fileName = TermuxWebViewHelper.sanitizeDownloadFileName(guessedName)
            val request = DownloadManager.Request(url.toUri()).apply {
                setTitle(fileName)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                if (!mimetype.isNullOrBlank()) {
                    setMimeType(mimetype)
                }
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                val cookies = runCatching { CookieManager.getInstance()?.getCookie(url) }.getOrNull()
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
                val canWritePublicDownloads = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ) == PackageManager.PERMISSION_GRANTED
                if (canWritePublicDownloads) {
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                } else {
                    setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                }
            }
            return runCatching {
                downloadManager.enqueue(request)
                Toast.makeText(
                    context,
                    context.getString(R.string.settings_web_download_started, fileName),
                    Toast.LENGTH_SHORT,
                ).show()
                true
            }.getOrDefault(false)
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
