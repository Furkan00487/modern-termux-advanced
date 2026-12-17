package com.termux.app.activities

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import com.termux.shared.activity.ActivityUtils
import java.util.Locale

/**
 * Exported Android App Links entry point restricted strictly to https://furkan00487.github.io/.
 * Keeps [TermuxWebViewerActivity] non-exported so external apps cannot load arbitrary URLs in-app.
 */
class TermuxAppLinkActivity : ComponentActivity() {

    companion object {
        private const val ALLOWED_HOST = "furkan00487.github.io"

        internal fun isAllowedAppLinkUri(uri: Uri?): Boolean {
            if (uri == null) return false
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
            if (scheme != "https") return false
            if (!uri.userInfo.isNullOrEmpty()) return false
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            return host == ALLOWED_HOST
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ContextCompat.getContextForLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        disableTransition()
        super.onCreate(savedInstanceState)

        val incoming = intent
        val dataUri = incoming?.takeIf { Intent.ACTION_VIEW == it.action }?.data
        if (isAllowedAppLinkUri(dataUri)) {
            val targetUrl = dataUri.toString()
            val viewerIntent = TermuxWebViewerActivity.createIntent(
                context = this,
                title = ALLOWED_HOST,
                url = targetUrl,
            )
            startViewerWithoutTransition(viewerIntent)
        }

        finish()
        disableTransition()
    }

    private fun startViewerWithoutTransition(viewerIntent: Intent) {
        try {
            val options = ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
            startActivity(viewerIntent, options)
        } catch (_: Exception) {
            ActivityUtils.startActivity(this, viewerIntent)
        }
    }

    private fun disableTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
