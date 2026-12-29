package fr.assistant.personnel

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.Normalizer
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var recognizer: SpeechRecognizer
    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private lateinit var listenButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "La reconnaissance vocale n'est pas disponible sur cet appareil."
            listenButton.isEnabled = false
            return
        }

        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                status.text = "Je vous écoute…"
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                status.text = "Analyse de la commande…"
            }

            override fun onError(error: Int) {
                status.text = "Je n'ai pas compris. Réessayez."
            }

            override fun onResults(results: Bundle?) {
                val phrase = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (phrase.isNullOrBlank()) {
                    status.text = "Aucune commande reconnue."
                } else {
                    transcript.text = "Commande : « $phrase »"
                    openCommand(phrase)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        listenButton.setOnClickListener {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                listen()
            } else {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            }
        }
    }

    private fun buildScreen() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        val title = TextView(this).apply {
            text = "Assistant vocal"
            textSize = 30f
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Appuyez et donnez une commande en français."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(18))
        }
        transcript = TextView(this).apply {
            text = "Exemples : « ouvre WhatsApp », « lance Chrome », « ouvre YouTube », « paramètres »"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(22))
        }
        listenButton = Button(this).apply {
            text = "🎙  Parler"
            textSize = 18f
        }

        content.addView(title, matchWidth())
        content.addView(status, matchWidth())
        content.addView(transcript, matchWidth())
        content.addView(listenButton, matchWidth())
        setContentView(content)
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            recognizer.startListening(intent)
        } catch (_: IllegalStateException) {
            status.text = "La reconnaissance vocale est déjà en cours."
        }
    }

    private fun openCommand(phrase: String) {
        val command = Normalizer.normalize(phrase.lowercase(Locale.FRENCH), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
        val target = when {
            "whatsapp" in command || "what's app" in command -> Target.App("com.whatsapp", "WhatsApp")
            "chrome" in command || "navigateur" in command -> Target.App("com.android.chrome", "Chrome")
            "youtube" in command || "you tube" in command -> Target.App("com.google.android.youtube", "YouTube")
            "parametre" in command || "reglage" in command || "settings" in command ->
                Target.Settings
            else -> null
        }

        if (target == null) {
            status.text = "Commande inconnue. Essayez WhatsApp, Chrome, YouTube ou paramètres."
            return
        }

        val targetLabel = when (target) {
            is Target.App -> target.label
            Target.Settings -> "Paramètres"
        }
        val launchIntent = when (target) {
            is Target.App -> packageManager.getLaunchIntentForPackage(target.packageName)
            Target.Settings -> Intent(android.provider.Settings.ACTION_SETTINGS)
        }
        if (launchIntent == null) {
            status.text = "$targetLabel n'est pas disponible sur cet appareil."
            return
        }
        try {
            startActivity(launchIntent)
            status.text = "Ouverture de $targetLabel…"
        } catch (_: SecurityException) {
            status.text = "Impossible d'ouvrir cette application."
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                listen()
            } else {
                status.text = "Autorisez le microphone pour utiliser les commandes vocales."
            }
        }
    }

    override fun onDestroy() {
        if (::recognizer.isInitialized) recognizer.destroy()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private sealed interface Target {
        data class App(val packageName: String, val label: String) : Target
        data object Settings : Target
    }

    companion object {
        private const val REQUEST_AUDIO = 42
    }
}
