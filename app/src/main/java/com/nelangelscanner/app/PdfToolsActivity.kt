package com.nelangelscanner.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.nelangelscanner.app.ui.NelangelTheme
import com.nelangelscanner.app.ui.Palette
import com.nelangelscanner.app.ui.ScreenHeader
import java.io.File
import java.io.FileOutputStream

/**
 * Herramientas PDF (fusionada desde la antigua app "Mesa PDF"):
 * une, ordena, gira, elimina, extrae, divide, comprime y convierte PDF/Word/PowerPoint
 * mediante una WebView local, sin permiso de Internet.
 */
class PdfToolsActivity : ComponentActivity() {

    private var webView: WebView? = null
    private var pendingPicker: ValueCallback<Array<Uri>>? = null
    private lateinit var tempFile: File

    private val pickLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val callback = pendingPicker
        pendingPicker = null
        if (callback == null) return@registerForActivityResult
        val data = result.data
        val ok = result.resultCode == RESULT_OK && data != null
        val uris: Array<Uri>? = if (!ok) {
            null
        } else {
            val clip = data!!.clipData
            if (clip != null) {
                Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
            } else {
                data.data?.let { arrayOf(it) }
            }
        }
        callback.onReceiveValue(uris)
    }

    private val saveLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        var written = false
        val data = result.data
        if (result.resultCode == RESULT_OK && data?.data != null) {
            try {
                contentResolver.openOutputStream(data.data!!)?.use { out ->
                    tempFile.inputStream().use { it.copyTo(out) }
                }
                written = true
            } catch (e: Exception) {
                written = false
            }
        }
        tempFile.delete()
        webView?.evaluateJavascript("window.onSaved($written)", null)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        tempFile = File(cacheDir, "salida.tmp")

        setContent {
            NelangelTheme {
                BackHandler { finish() }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Palette.Ink)
                        .systemBarsPadding()
                ) {
                    ScreenHeader(title = "Herramientas PDF", onBack = { finish() })
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = { context ->
                            WebView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.javaScriptEnabled = true
                                settings.allowFileAccess = true
                                settings.domStorageEnabled = true
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowFileChooser(
                                        view: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: WebChromeClient.FileChooserParams?
                                    ): Boolean {
                                        pendingPicker?.onReceiveValue(null)
                                        pendingPicker = filePathCallback
                                        val accept = fileChooserParams?.acceptTypes?.joinToString(",") ?: ""
                                        val type = when {
                                            accept.contains("docx") -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                            accept.contains("pptx") -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                                            else -> "application/pdf"
                                        }
                                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                                            .addCategory(Intent.CATEGORY_OPENABLE)
                                            .setType(type)
                                            .putExtra(
                                                Intent.EXTRA_ALLOW_MULTIPLE,
                                                fileChooserParams?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
                                            )
                                        try {
                                            pickLauncher.launch(intent)
                                        } catch (e: Exception) {
                                            pendingPicker?.onReceiveValue(null)
                                            pendingPicker = null
                                            return false
                                        }
                                        return true
                                    }
                                }
                                addJavascriptInterface(Bridge(), "AndroidBridge")
                                loadUrl("file:///android_asset/index.html")
                                this@PdfToolsActivity.webView = this
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        webView?.removeJavascriptInterface("AndroidBridge")
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    private inner class Bridge {
        @JavascriptInterface
        fun begin() {
            tempFile.delete()
        }

        @JavascriptInterface
        fun append(chunk: String) {
            try {
                FileOutputStream(tempFile, true).use { out ->
                    out.write(Base64.decode(chunk, Base64.DEFAULT))
                }
            } catch (e: Exception) {
                throw RuntimeException(e)
            }
        }

        @JavascriptInterface
        fun finish(name: String?, mime: String?) {
            runOnUiThread {
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(if (mime.isNullOrEmpty()) "application/octet-stream" else mime)
                    .putExtra(Intent.EXTRA_TITLE, name)
                try {
                    saveLauncher.launch(intent)
                } catch (e: Exception) {
                    tempFile.delete()
                    webView?.evaluateJavascript("window.onSaved(false)", null)
                }
            }
        }
    }
}
