package com.termux.app.api.file

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Patterns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.termux.R
import com.termux.app.TermuxService
import com.termux.app.ui.FileReceiverDialogState
import com.termux.app.ui.FileReceiverErrorDialog
import com.termux.app.ui.FileReceiverSaveDialog
import com.termux.shared.android.PackageUtils
import com.termux.shared.data.IntentUtils
import com.termux.shared.logger.Logger
import com.termux.shared.net.uri.UriScheme
import com.termux.shared.net.uri.UriUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.TermuxConstants.TERMUX_APP
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties
import com.termux.ui.theme.ModernTermuxTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets

class FileReceiverActivity : ComponentActivity() {

    var dialogState: FileReceiverDialogState by mutableStateOf(FileReceiverDialogState.Hidden)
        private set

    private var intentHandled = false
    private var actionSubmitted = false
    private var pendingInputStream: InputStream? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        setContent {
            ModernTermuxTheme {
                when (val current = dialogState) {
                    is FileReceiverDialogState.SaveFile -> {
                        key(current.initialFileName) {
                            FileReceiverSaveDialog(
                                initialFileName = current.initialFileName,
                                onEdit = current.onEdit,
                                onOpenDirectory = current.onOpenDirectory,
                                onDismiss = ::dismissAndFinish,
                            )
                        }
                    }

                    is FileReceiverDialogState.Error -> {
                        FileReceiverErrorDialog(
                            message = current.message,
                            onDismiss = ::dismissAndFinish,
                        )
                    }

                    FileReceiverDialogState.Hidden -> Unit
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (intentHandled) return
        intentHandled = true

        val receivedIntent = intent ?: run {
            showErrorDialogAndQuit(getString(R.string.error_file_receiver_no_intent))
            return
        }

        if (Logger.getLogLevel() >= Logger.LOG_LEVEL_VERBOSE) {
            Logger.logVerbose(LOG_TAG, "Intent Received:\n${IntentUtils.getIntentString(receivedIntent)}")
        }

        val sharedTitle = IntentUtils.getStringExtraIfSet(receivedIntent, Intent.EXTRA_TITLE, null)

        if (receivedIntent.action == Intent.ACTION_SEND && receivedIntent.type != null) {
            val sharedText = getStringExtraSafe(receivedIntent, Intent.EXTRA_TEXT)
            val sharedUri = getParcelableUriExtraSafe(receivedIntent, Intent.EXTRA_STREAM)

            when {
                sharedUri != null -> handleContentUri(sharedUri, sharedTitle)

                sharedText != null -> {
                    if (isSharedTextAnUrl(sharedText)) {
                        handleUrlAndFinish(sharedText)
                    } else {
                        val subject = (IntentUtils.getStringExtraIfSet(receivedIntent, Intent.EXTRA_SUBJECT, null) ?: sharedTitle)
                            ?.let { "$it.txt" }
                        promptNameAndSave(ByteArrayInputStream(sharedText.toByteArray(StandardCharsets.UTF_8)), subject)
                    }
                }

                else -> showErrorDialogAndQuit(getString(R.string.error_file_receiver_empty_send))
            }
            return
        }

        val dataUri = getDataUriSafe(receivedIntent) ?: run {
            showErrorDialogAndQuit(getString(R.string.error_file_receiver_no_data_uri))
            return
        }

        when (receivedIntent.scheme) {
            UriScheme.SCHEME_CONTENT -> handleContentUri(dataUri, sharedTitle)

            UriScheme.SCHEME_FILE -> {
                Logger.logVerbose(LOG_TAG, "uri: \"$dataUri\", path: \"${dataUri.path}\", fragment: \"${dataUri.fragment}\"")

                // Get full path including fragment (anything after last "#")
                val path = UriUtils.getUriFilePathWithFragment(dataUri)
                if (path.isNullOrEmpty()) {
                    showErrorDialogAndQuit(getString(R.string.error_file_receiver_invalid_uri_path))
                    return
                }

                val file = File(path)
                try {
                    promptNameAndSave(FileInputStream(file), file.name)
                } catch (e: FileNotFoundException) {
                    showErrorDialogAndQuit(getString(R.string.error_file_receiver_cannot_open_file, e.message))
                }
            }

            else -> showErrorDialogAndQuit(getString(R.string.error_file_receiver_unable_to_receive))
        }
    }

    override fun onDestroy() {
        closePendingInputStream()
        super.onDestroy()
    }

    private fun dismissAndFinish() {
        dialogState = FileReceiverDialogState.Hidden
        finish()
    }

    private fun closePendingInputStream() {
        pendingInputStream?.let { stream ->
            try {
                stream.close()
            } catch (_: IOException) {
            }
            pendingInputStream = null
        }
    }

    internal fun showErrorDialogAndQuit(message: String) {
        dialogState = FileReceiverDialogState.Error(message = message)
    }

    internal fun handleContentUri(uri: Uri, subjectFromIntent: String?) {
        try {
            Logger.logVerbose(LOG_TAG, "uri: \"$uri\", path: \"${uri.path}\", fragment: \"${uri.fragment}\"")

            var attachmentFileName: String? = null
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val fileNameColumnId = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (fileNameColumnId >= 0) {
                        attachmentFileName = cursor.getString(fileNameColumnId)
                    }
                }
            }

            val resolvedName = attachmentFileName
                ?: subjectFromIntent
                ?: UriUtils.getUriFileBasename(uri, true)

            val input = contentResolver.openInputStream(uri) ?: run {
                showErrorDialogAndQuit(getString(R.string.error_file_receiver_handle_content_failed, uri.toString()))
                return
            }
            promptNameAndSave(input, resolvedName)
        } catch (e: Exception) {
            showErrorDialogAndQuit(getString(R.string.error_file_receiver_handle_content_failed, e.message))
            Logger.logStackTraceWithMessage(LOG_TAG, "handleContentUri(uri=$uri) failed", e)
        }
    }

    internal fun promptNameAndSave(input: InputStream, attachmentFileName: String?) {
        closePendingInputStream()
        actionSubmitted = false
        pendingInputStream = input
        dialogState = FileReceiverDialogState.SaveFile(
            initialFileName = attachmentFileName.orEmpty(),
            onEdit = { text ->
                if (!actionSubmitted) {
                    actionSubmitted = true
                    val outFile = saveStreamWithName(input, text)
                    if (outFile != null) {
                        val editorProgramFile = File(EDITOR_PROGRAM)
                        if (!editorProgramFile.isFile) {
                            showErrorDialogAndQuit(getString(R.string.error_file_receiver_missing_editor))
                        } else {
                            editorProgramFile.setExecutable(true)
                            val executeIntent = Intent(
                                TERMUX_SERVICE.ACTION_SERVICE_EXECUTE,
                                UriUtils.getFileUri(EDITOR_PROGRAM),
                            ).apply {
                                setClass(this@FileReceiverActivity, TermuxService::class.java)
                                putExtra(TERMUX_SERVICE.EXTRA_ARGUMENTS, arrayOf(outFile.absolutePath))
                            }
                            startService(executeIntent)
                            finish()
                        }
                    }
                }
            },
            onOpenDirectory = { text ->
                if (!actionSubmitted) {
                    actionSubmitted = true
                    if (saveStreamWithName(input, text) != null) {
                        val executeIntent = Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE).apply {
                            putExtra(TERMUX_SERVICE.EXTRA_WORKDIR, TERMUX_RECEIVEDIR)
                            setClass(this@FileReceiverActivity, TermuxService::class.java)
                        }
                        startService(executeIntent)
                        finish()
                    }
                }
            },
        )
    }

    fun saveStreamWithName(input: InputStream, attachmentFileName: String?): File? {
        val receiveDir = File(TERMUX_RECEIVEDIR)

        if (attachmentFileName.isNullOrEmpty()) {
            showErrorDialogAndQuit(getString(R.string.error_file_receiver_empty_filename))
            return null
        }

        // Sanitize file name to strip path traversal components and prevent path injection
        val sanitizedFileName = File(attachmentFileName).name
        if (sanitizedFileName.isEmpty()) {
            showErrorDialogAndQuit(getString(R.string.error_file_receiver_invalid_filename, attachmentFileName))
            return null
        }

        if (!receiveDir.isDirectory && !receiveDir.mkdirs()) {
            showErrorDialogAndQuit(getString(R.string.error_file_receiver_cannot_create_dir, receiveDir.absolutePath))
            return null
        }

        return try {
            val outFile = File(receiveDir, sanitizedFileName)
            val canonicalReceiveDir = receiveDir.canonicalPath
            val canonicalOutFile = outFile.canonicalPath
            if (!canonicalOutFile.startsWith(canonicalReceiveDir + File.separator)) {
                showErrorDialogAndQuit(getString(R.string.error_file_receiver_invalid_file_path, attachmentFileName))
                return null
            }

            FileOutputStream(outFile).use { output ->
                input.copyTo(output, bufferSize = 4096)
            }
            outFile
        } catch (e: IOException) {
            showErrorDialogAndQuit(getString(R.string.error_file_receiver_save_failed, e.toString()))
            Logger.logStackTraceWithMessage(LOG_TAG, "Error saving file", e)
            null
        }
    }

    internal fun handleUrlAndFinish(url: String) {
        val urlOpenerProgramFile = File(URL_OPENER_PROGRAM)
        if (!urlOpenerProgramFile.isFile) {
            showErrorDialogAndQuit(getString(R.string.error_file_receiver_missing_url_opener))
            return
        }

        urlOpenerProgramFile.setExecutable(true)
        val executeIntent = Intent(
            TERMUX_SERVICE.ACTION_SERVICE_EXECUTE,
            UriUtils.getFileUri(URL_OPENER_PROGRAM),
        ).apply {
            setClass(this@FileReceiverActivity, TermuxService::class.java)
            putExtra(TERMUX_SERVICE.EXTRA_ARGUMENTS, arrayOf(url))
        }
        startService(executeIntent)
        finish()
    }

    companion object {
        internal const val TERMUX_RECEIVEDIR = "${TermuxConstants.TERMUX_FILES_DIR_PATH}/home/downloads"
        internal const val EDITOR_PROGRAM = "${TermuxConstants.TERMUX_HOME_DIR_PATH}/bin/termux-file-editor"
        internal const val URL_OPENER_PROGRAM = "${TermuxConstants.TERMUX_HOME_DIR_PATH}/bin/termux-url-opener"

        private const val LOG_TAG = "FileReceiverActivity"
        private val MAGNET_URL_REGEX = Regex("magnet:\\?xt=urn:btih:.*?")
        private val componentStateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @JvmStatic
        fun isSharedTextAnUrl(sharedText: String?): Boolean {
            if (sharedText.isNullOrEmpty()) return false
            return Patterns.WEB_URL.matcher(sharedText).matches() || MAGNET_URL_REGEX.matches(sharedText)
        }

        @JvmStatic
        fun getStringExtraSafe(intent: Intent?, key: String): String? = intent?.let {
            try {
                it.getStringExtra(key)
            } catch (e: RuntimeException) {
                Logger.logWarn(LOG_TAG, "Ignoring unreadable string extra \"$key\": ${e.message}")
                null
            }
        }

        @JvmStatic
        fun getParcelableUriExtraSafe(intent: Intent?, key: String): Uri? = intent?.let {
            try {
                IntentCompat.getParcelableExtra(it, key, Uri::class.java)
            } catch (e: RuntimeException) {
                Logger.logWarn(LOG_TAG, "Ignoring unreadable parcelable extra \"$key\": ${e.message}")
                null
            }
        }

        @JvmStatic
        fun getDataUriSafe(intent: Intent?): Uri? = intent?.let {
            try {
                it.data
            } catch (e: RuntimeException) {
                Logger.logWarn(LOG_TAG, "Ignoring unreadable intent data URI: ${e.message}")
                null
            }
        }

        /**
         * Update [TERMUX_APP.FILE_SHARE_RECEIVER_ACTIVITY_CLASS_NAME] and
         * [TERMUX_APP.FILE_VIEW_RECEIVER_ACTIVITY_CLASS_NAME] component states from properties.
         */
        @JvmStatic
        fun updateFileReceiverActivityComponentsState(context: Context) {
            val appContext = context.applicationContext ?: context
            componentStateScope.launch {
                val properties = TermuxAppSharedProperties.getProperties()

                val shareEnabled = !properties.isFileShareReceiverDisabled
                Logger.logVerbose(LOG_TAG, "Setting ${TERMUX_APP.FILE_SHARE_RECEIVER_ACTIVITY_CLASS_NAME} component state to $shareEnabled")
                PackageUtils.setComponentState(
                    appContext,
                    TermuxConstants.TERMUX_PACKAGE_NAME,
                    TERMUX_APP.FILE_SHARE_RECEIVER_ACTIVITY_CLASS_NAME,
                    shareEnabled,
                    null,
                    false,
                    false,
                )?.let { Logger.logError(LOG_TAG, it) }

                val viewEnabled = !properties.isFileViewReceiverDisabled
                Logger.logVerbose(LOG_TAG, "Setting ${TERMUX_APP.FILE_VIEW_RECEIVER_ACTIVITY_CLASS_NAME} component state to $viewEnabled")
                PackageUtils.setComponentState(
                    appContext,
                    TermuxConstants.TERMUX_PACKAGE_NAME,
                    TERMUX_APP.FILE_VIEW_RECEIVER_ACTIVITY_CLASS_NAME,
                    viewEnabled,
                    null,
                    false,
                    false,
                )?.let { Logger.logError(LOG_TAG, it) }
            }
        }
    }
}
