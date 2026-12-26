package com.termux.app.activities

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Environment
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.os.BundleCompat
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.termux.R
import com.termux.app.ui.TermuxReportScreen
import com.termux.shared.activities.ReportActivity
import com.termux.shared.android.PermissionUtils
import com.termux.shared.data.DataUtils
import com.termux.shared.errors.Error
import com.termux.shared.file.FileUtils
import com.termux.shared.interact.ShareUtils
import com.termux.shared.logger.Logger
import com.termux.shared.models.ReportInfo
import com.termux.shared.termux.TermuxConstants
import com.termux.ui.theme.ModernTermuxTheme

/**
 * Material 3 Expressive Compose activity displaying issue, crash, and plugin error reports in `:app`.
 */
class TermuxReportActivity : AppCompatActivity() {

    private var reportInfo: ReportInfo? = null
    private var reportInfoFilePath: String? = null
    private var fullMarkdown: String = ""

    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                Logger.logInfo(LOG_TAG, "Storage permission granted for saving report.")
                performSaveReport()
            } else {
                Logger.logInfo(LOG_TAG, "Storage permission denied for saving report.")
                Logger.showToast(this, getString(com.termux.shared.R.string.msg_storage_permission_not_granted), true)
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

        val bundle = savedInstanceState ?: intent?.extras
        if (!loadReportInfo(bundle)) {
            finish()
            return
        }

        renderReport()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ReportActivity.deleteReportInfoFile(this, reportInfoFilePath)
        if (!loadReportInfo(intent.extras)) {
            finish()
            return
        }
        renderReport()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val filePath = reportInfoFilePath
        if (filePath != null) {
            outState.putString(ReportActivity.EXTRA_REPORT_INFO_OBJECT_FILE_PATH, filePath)
        } else {
            reportInfo?.let { outState.putSerializable(ReportActivity.EXTRA_REPORT_INFO_OBJECT, it) }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ReportActivity.deleteReportInfoFile(this, reportInfoFilePath)
    }

    private fun loadReportInfo(bundle: Bundle?): Boolean {
        if (bundle == null) return false
        reportInfo = null
        reportInfoFilePath = null

        if (bundle.containsKey(ReportActivity.EXTRA_REPORT_INFO_OBJECT_FILE_PATH)) {
            val filePath = bundle.getString(ReportActivity.EXTRA_REPORT_INFO_OBJECT_FILE_PATH)
            reportInfoFilePath = filePath
            if (filePath != null) {
                val result = FileUtils.readSerializableObjectFromFile(
                    ReportInfo::class.java.simpleName,
                    filePath,
                    ReportInfo::class.java,
                    false,
                )
                if (result.error != null) {
                    Logger.logErrorExtended(LOG_TAG, result.error.toString())
                    Logger.showToast(this, Error.getMinimalErrorString(result.error), true)
                    return false
                }
                reportInfo = result.serializableObject as? ReportInfo
            }
        } else {
            reportInfo = BundleCompat.getSerializable(bundle, ReportActivity.EXTRA_REPORT_INFO_OBJECT, ReportInfo::class.java)
        }

        val loaded = reportInfo ?: return false
        fullMarkdown = ReportInfo.getReportInfoMarkdownString(loaded)
        return true
    }

    private fun renderReport() {
        val loaded = reportInfo ?: return
        val title = loaded.reportTitle ?: "${TermuxConstants.TERMUX_APP_NAME} App Report"
        val subtitle = loaded.userAction?.takeIf { it.isNotBlank() }
        val (previewMarkdown, isTruncated) = buildPreviewMarkdown(loaded)

        setContent {
            ModernTermuxTheme {
                val backState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
                NavigationBackHandler(
                    state = backState,
                    isBackEnabled = true,
                    onBackCompleted = { finishAndRemoveTask() },
                )
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    TermuxReportScreen(
                        title = title,
                        subtitle = subtitle,
                        previewMarkdown = previewMarkdown,
                        isTruncated = isTruncated,
                        saveFilePath = loaded.reportSaveFilePath,
                        onBack = { finishAndRemoveTask() },
                        onCopyFullReport = {
                            ShareUtils.copyTextToClipboard(
                                this@TermuxReportActivity,
                                fullMarkdown,
                                getString(R.string.msg_report_copied_to_clipboard),
                            )
                        },
                        onCopySection = { sectionBody ->
                            ShareUtils.copyTextToClipboard(
                                this@TermuxReportActivity,
                                sectionBody,
                                getString(R.string.msg_report_copied_to_clipboard),
                            )
                        },
                        onShareFullReport = {
                            ShareUtils.shareText(
                                this@TermuxReportActivity,
                                getString(com.termux.shared.R.string.title_report_text),
                                fullMarkdown,
                            )
                        },
                        onSaveToFile = { requestOrSaveReport() },
                    )
                }
            }
        }
    }

    private fun buildPreviewMarkdown(info: ReportInfo): Pair<String, Boolean> {
        val sb = StringBuilder()
        info.reportStringPrefix?.let { sb.append(it) }

        val limit = ReportActivity.ACTIVITY_TEXT_SIZE_LIMIT_IN_BYTES
        val rawBytes = fullMarkdown.toByteArray().size
        var truncated = false
        if (rawBytes > limit) {
            sb.append(DataUtils.getTruncatedCommandOutput(fullMarkdown, limit, true, false, true))
            truncated = true
        } else {
            sb.append(fullMarkdown)
        }

        info.reportStringSuffix?.let { sb.append(it) }

        val combined = sb.toString()
        val finalText = if (combined.length > limit) {
            truncated = true
            DataUtils.getTruncatedCommandOutput(combined, limit, true, false, false)
        } else {
            combined
        }
        return finalText to truncated
    }

    private fun requestOrSaveReport() {
        val loaded = reportInfo ?: return
        val filePath = loaded.reportSaveFilePath ?: return
        val extRoot = Environment.getExternalStorageDirectory().absolutePath
        val needsStoragePermission =
            (
                FileUtils.isPathInDirPath(filePath, extRoot, true) ||
                    FileUtils.isPathInDirPath(filePath, "/sdcard", true)
                ) &&
                !PermissionUtils.checkPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)

        if (needsStoragePermission) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            performSaveReport()
        }
    }

    private fun performSaveReport() {
        val loaded = reportInfo ?: return
        val filePath = loaded.reportSaveFilePath ?: return
        ShareUtils.saveTextToFile(this, loaded.reportSaveFileLabel, filePath, fullMarkdown, true, -1)
    }

    companion object {
        private const val LOG_TAG = "TermuxReportActivity"

        @JvmStatic
        fun start(context: Context, reportInfo: ReportInfo) {
            ReportActivity.startReportActivity(context, reportInfo)
        }
    }
}
