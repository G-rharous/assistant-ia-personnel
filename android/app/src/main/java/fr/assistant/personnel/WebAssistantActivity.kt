package fr.assistant.personnel

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException

class WebAssistantActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var errorView: LinearLayout
    private var recognizer: SpeechRecognizer? = null
    private var permissionPending = false
    private var isListening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            addJavascriptInterface(VoiceBridge(), BRIDGE_NAME)
            webViewClient = LocalSiteClient()
        }
        errorView = buildErrorView()
        val container = FrameLayout(this).apply {
            addView(webView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
            addView(errorView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
        setContentView(container)
        loadLocalSite()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_AUDIO || !permissionPending) return

        permissionPending = false
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startNativeRecognition()
        } else {
            sendSpeechError("Autorisez le microphone pour dicter un message.")
        }
    }

    @Deprecated("Deprecated in Android, but retained for compatibility with the Activity back callback.")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        recognizer = null
        if (::webView.isInitialized) {
            webView.removeJavascriptInterface(BRIDGE_NAME)
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun startListening() {
        if (isListening || permissionPending) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionPending = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            return
        }
        startNativeRecognition()
    }

    private fun startNativeRecognition() {
        val onDeviceAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        val allowSystemSpeech = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .getBoolean(KEY_ALLOW_SYSTEM_SPEECH, false)
        if (!onDeviceAvailable &&
            (!allowSystemSpeech || !SpeechRecognizer.isRecognitionAvailable(this))
        ) {
            sendSpeechError(
                "La reconnaissance locale est indisponible. Activez le service vocal système dans l'interface Assistant vocal si vous acceptez son utilisation."
            )
            return
        }

        recognizer?.destroy()
        recognizer = if (onDeviceAvailable) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        } else {
            SpeechRecognizer.createSpeechRecognizer(this)
        }.also { speechRecognizer ->
            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    sendSpeechStatus("Je vous écoute…")
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    sendSpeechStatus("Analyse de la dictée…")
                }

                override fun onError(error: Int) {
                    isListening = false
                    sendSpeechError("La dictée n'a pas abouti. Réessayez.")
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    val phrase = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (phrase.isNullOrBlank()) {
                        sendSpeechError("Aucune phrase n'a été reconnue.")
                    } else {
                        val encodedPhrase = JSONObject.quote(phrase)
                        webView.evaluateJavascript(
                            "window.assistantNativeSpeechResult($encodedPhrase);",
                            null
                        )
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        val intent = android.content.Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            isListening = true
            recognizer?.startListening(intent)
        } catch (_: IllegalStateException) {
            isListening = false
            sendSpeechError("Le service vocal n'a pas pu démarrer.")
        }
    }

    private fun loadLocalSite() {
        errorView.visibility = View.GONE
        val html = try {
            assets.open("index.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: IOException) {
            showLoadError()
            return
        }
        webView.loadDataWithBaseURL(
            SITE_BASE_URL,
            html,
            "text/html",
            "UTF-8",
            null
        )
    }

    private fun buildErrorView() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(28), dp(28), dp(28), dp(28))
        setBackgroundColor(Color.rgb(16, 21, 34))
        addView(TextView(this@WebAssistantActivity).apply {
            text = "Impossible d'ouvrir l'interface"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        addView(TextView(this@WebAssistantActivity).apply {
            text = "Vérifiez que les fichiers Web sont présents dans l'APK, puis réessayez."
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(18))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        addView(Button(this@WebAssistantActivity).apply {
            text = "Réessayer"
            setOnClickListener { loadLocalSite() }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun showLoadError() {
        errorView.visibility = View.VISIBLE
    }

    private fun stopListening() {
        if (!isListening) return
        recognizer?.stopListening()
    }

    private fun sendSpeechStatus(message: String) {
        val encodedMessage = JSONObject.quote(message)
        webView.evaluateJavascript(
            "window.assistantNativeSpeechStatus($encodedMessage);",
            null
        )
    }

    private fun sendSpeechError(message: String) {
        isListening = false
        val encodedMessage = JSONObject.quote(message)
        webView.evaluateJavascript(
            "window.assistantNativeSpeechError($encodedMessage);",
            null
        )
    }

    private inner class VoiceBridge {
        @JavascriptInterface
        fun startListening() {
            runOnUiThread { this@WebAssistantActivity.startListening() }
        }

        @JavascriptInterface
        fun stopListening() {
            runOnUiThread { this@WebAssistantActivity.stopListening() }
        }
    }

    private inner class LocalSiteClient : WebViewClient() {
        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest
        ): WebResourceResponse? {
            val uri = request.url
            if (uri.host != SITE_HOST || uri.scheme != "http") {
                return super.shouldInterceptRequest(view, request)
            }

            val assetPath = uri.path.orEmpty().removePrefix("/").ifEmpty { "index.html" }
            if (assetPath !in SITE_ASSETS || assetPath == "index.html") {
                return notFound()
            }
            return try {
                val mimeType = when {
                    assetPath.endsWith(".html") -> "text/html"
                    assetPath.endsWith(".css") -> "text/css"
                    assetPath.endsWith(".js") -> "application/javascript"
                    else -> "application/octet-stream"
                }
                WebResourceResponse(
                    mimeType,
                    "UTF-8",
                    assets.open(assetPath)
                )
            } catch (_: java.io.IOException) {
                notFound()
            }
        }

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest
        ): Boolean {
            val uri: Uri = request.url
            return uri.host != SITE_HOST || uri.scheme != "http"
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest,
            error: android.webkit.WebResourceError
        ) {
            super.onReceivedError(view, request, error)
            if (request.isForMainFrame) runOnUiThread { showLoadError() }
        }

        private fun notFound() = WebResourceResponse(
            "text/plain",
            "UTF-8",
            404,
            "Not Found",
            emptyMap(),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    private companion object {
        const val SITE_HOST = "assistant.local"
        const val SITE_BASE_URL = "http://assistant.local/"
        const val BRIDGE_NAME = "AndroidVoiceBridge"
        const val REQUEST_AUDIO = 43
        const val PREFERENCES_NAME = "assistant_vocal_settings"
        const val KEY_ALLOW_SYSTEM_SPEECH = "allow_system_speech"
        val SITE_ASSETS = setOf("index.html", "styles.css", "app.js")
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
