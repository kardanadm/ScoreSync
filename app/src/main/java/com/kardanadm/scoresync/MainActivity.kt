package com.kardanadm.scoresync

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var scoreFile: File
    private lateinit var audioFile: File

    private val pickXmlLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            copyUriToFile(it, scoreFile)
            val name = getDisplayName(it) ?: "score.xml"
            val safeName = name.replace("'", "\\'")
            webView.post { webView.evaluateJavascript("window.onScorePicked('$safeName');", null) }
        }
    }

    private val pickAudioLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            copyUriToFile(it, audioFile)
            val name = getDisplayName(it) ?: "audio.mp3"
            val safeName = name.replace("'", "\\'")
            webView.post { webView.evaluateJavascript("window.onAudioPicked('$safeName');", null) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        scoreFile = File(filesDir, "last_score.xml")
        audioFile = File(filesDir, "last_audio")

        webView = WebView(this)
        setContentView(webView)

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
        }

        webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun pickXml() {
                runOnUiThread { pickXmlLauncher.launch(arrayOf("*/*")) }
            }

            @JavascriptInterface
            fun pickAudio() {
                runOnUiThread { pickAudioLauncher.launch(arrayOf("audio/*")) }
            }

            @JavascriptInterface
            fun hasSavedScore(): Boolean = scoreFile.exists() && scoreFile.length() > 0

            @JavascriptInterface
            fun hasSavedAudio(): Boolean = audioFile.exists() && audioFile.length() > 0
        }, "AndroidBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val path = request.url.path ?: ""
                if (path == "/user/score.xml" && scoreFile.exists()) {
                    return WebResourceResponse("application/xml", "utf-8", FileInputStream(scoreFile)).apply {
                        responseHeaders = mapOf("Access-Control-Allow-Origin" to "*")
                    }
                }
                if (path == "/user/audio" && audioFile.exists()) {
                    return WebResourceResponse("audio/mpeg", null, FileInputStream(audioFile)).apply {
                        responseHeaders = mapOf("Access-Control-Allow-Origin" to "*")
                    }
                }
                return assetLoader.shouldInterceptRequest(request.url)
            }
        }

        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    private fun copyUriToFile(uri: Uri, target: File) {
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
            }
        }
    }

    private fun getDisplayName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) return cursor.getString(idx)
        }
        return null
    }
}
