package fr.assistant.personnel

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import java.net.URI
import java.net.URISyntaxException
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val pipelineExecutor = Executors.newSingleThreadExecutor()
    private var recognizer: SpeechRecognizer? = null
    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private lateinit var listenButton: Button
    private lateinit var providerChoices: RadioGroup
    private lateinit var addressInput: EditText
    private lateinit var modelInput: EditText
    private lateinit var keyInput: EditText
    private lateinit var settingsPanel: LinearLayout
    private lateinit var allowSystemSpeech: CheckBox

    private val preferences by lazy {
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()

        if (!configureSpeechRecognizer()) {
            status.text = "La reconnaissance locale est indisponible. Autorisez le service vocal Android dans Paramètres IA si vous souhaitez l'utiliser."
            listenButton.isEnabled = false
        }
    }

    private fun configureSpeechRecognizer(): Boolean {
        val onDeviceAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        val allowSystem = preferences.getBoolean(KEY_ALLOW_SYSTEM_SPEECH, false)
        if (!onDeviceAvailable && (!allowSystem || !SpeechRecognizer.isRecognitionAvailable(this))) {
            return false
        }

        val selectedRecognizer = if (onDeviceAvailable) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        } else {
            SpeechRecognizer.createSpeechRecognizer(this)
        }
        recognizer = selectedRecognizer
        selectedRecognizer.setRecognitionListener(object : RecognitionListener {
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
                    processPhrase(phrase)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        return true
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
            setOnClickListener {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    listen()
                } else {
                    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
                }
            }
        }
        val settingsButton = Button(this).apply {
            text = "Paramètres IA"
            setOnClickListener {
                settingsPanel.visibility =
                    if (settingsPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }

        content.addView(title, matchWidth())
        content.addView(status, matchWidth())
        content.addView(transcript, matchWidth())
        content.addView(listenButton, matchWidth())
        content.addView(settingsButton, matchWidth())
        content.addView(buildSettingsPanel(), matchWidth())
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        })
    }

    private fun buildSettingsPanel(): LinearLayout {
        val isOnline = preferences.getString(KEY_PROVIDER, PROVIDER_OLLAMA) == PROVIDER_ONLINE
        settingsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(18), 0, 0)
        }
        settingsPanel.addView(TextView(this).apply {
            text = "Fournisseur IA"
            textSize = 18f
        }, matchWidth())
        providerChoices = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            addView(RadioButton(context).apply {
                id = OLLAMA_CHOICE_ID
                text = "Ollama (local par défaut)"
            })
            addView(RadioButton(context).apply {
                id = ONLINE_CHOICE_ID
                text = "API compatible configurée par moi"
            })
            check(if (isOnline) ONLINE_CHOICE_ID else OLLAMA_CHOICE_ID)
        }
        settingsPanel.addView(providerChoices, matchWidth())

        settingsPanel.addView(TextView(this).apply {
            text = "Adresse de base"
        }, matchWidth())
        addressInput = EditText(this).apply {
            singleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            hint = "https://votre-api.example/v1"
            setText(
                preferences.getString(
                    KEY_ADDRESS,
                    if (isOnline) "" else OllamaProvider.DEFAULT_ADDRESS
                )
            )
        }
        settingsPanel.addView(addressInput, matchWidth())

        settingsPanel.addView(TextView(this).apply {
            text = "Modèle"
        }, matchWidth())
        modelInput = EditText(this).apply {
            singleLine = true
            hint = "llama3.2"
            setText(
                preferences.getString(
                    KEY_MODEL,
                    if (isOnline) "" else OllamaProvider.DEFAULT_MODEL
                )
            )
        }
        settingsPanel.addView(modelInput, matchWidth())

        settingsPanel.addView(TextView(this).apply {
            text = "Clé API (facultative)"
        }, matchWidth())
        keyInput = EditText(this).apply {
            singleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(preferences.getString(KEY_API_KEY, ""))
        }
        settingsPanel.addView(keyInput, matchWidth())
        settingsPanel.addView(TextView(this).apply {
            text = "Une requête est envoyée uniquement au fournisseur sélectionné ci-dessus."
            textSize = 12f
        }, matchWidth())
        allowSystemSpeech = CheckBox(this).apply {
            text = "Autoriser le service vocal Android si la reconnaissance locale est indisponible (peut utiliser le réseau)"
            isChecked = preferences.getBoolean(KEY_ALLOW_SYSTEM_SPEECH, false)
        }
        settingsPanel.addView(allowSystemSpeech, matchWidth())
        settingsPanel.addView(Button(this).apply {
            text = "Enregistrer"
            setOnClickListener { saveProviderSettings() }
        }, matchWidth())
        return settingsPanel
    }

    private fun saveProviderSettings() {
        val provider = if (providerChoices.checkedRadioButtonId == ONLINE_CHOICE_ID) {
            PROVIDER_ONLINE
        } else {
            PROVIDER_OLLAMA
        }
        val address = addressInput.text.toString().trim().ifEmpty {
            if (provider == PROVIDER_OLLAMA) OllamaProvider.DEFAULT_ADDRESS else ""
        }
        val model = modelInput.text.toString().trim().ifEmpty {
            if (provider == PROVIDER_OLLAMA) OllamaProvider.DEFAULT_MODEL else ""
        }
        if (!isValidProviderAddress(address)) {
            status.text = "Saisissez une adresse HTTP(S) valide pour le fournisseur choisi."
            return
        }
        if (provider == PROVIDER_ONLINE && URI(address).scheme != "https") {
            status.text = "L'API en ligne doit utiliser HTTPS; HTTP reste réservé à Ollama local."
            return
        }
        if (model.isBlank()) {
            status.text = "Saisissez le nom du modèle."
            return
        }

        preferences.edit()
            .putString(KEY_PROVIDER, provider)
            .putString(KEY_ADDRESS, address)
            .putString(KEY_MODEL, model)
            .putString(KEY_API_KEY, if (provider == PROVIDER_ONLINE) keyInput.text.toString() else "")
            .putBoolean(KEY_ALLOW_SYSTEM_SPEECH, allowSystemSpeech.isChecked)
            .apply()
        settingsPanel.visibility = View.GONE
        recognizer?.destroy()
        recognizer = null
        listenButton.isEnabled = configureSpeechRecognizer()
        status.text = if (listenButton.isEnabled) {
            "Paramètres enregistrés."
        } else {
            "Paramètres enregistrés; autorisez le service vocal Android ou installez un modèle local."
        }
    }

    private fun isValidProviderAddress(address: String): Boolean = try {
        val uri = URI(address)
        (uri.scheme == "http" || uri.scheme == "https") &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            uri.query == null &&
            uri.fragment == null
    } catch (_: URISyntaxException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    private fun selectedProvider(): IaProvider {
        val provider = preferences.getString(KEY_PROVIDER, PROVIDER_OLLAMA)
        val isOnline = provider == PROVIDER_ONLINE
        val address = preferences.getString(
            KEY_ADDRESS,
            if (isOnline) "" else OllamaProvider.DEFAULT_ADDRESS
        ).orEmpty()
        val model = preferences.getString(
            KEY_MODEL,
            if (isOnline) "" else OllamaProvider.DEFAULT_MODEL
        ).orEmpty()
        return if (provider == PROVIDER_ONLINE) {
            require(address.isNotBlank()) { "Configurez l'adresse de l'API en ligne dans Paramètres IA." }
            require(model.isNotBlank()) { "Configurez le modèle dans Paramètres IA." }
            ProviderEnLigneGratuit(
                adresse = address,
                cleApi = preferences.getString(KEY_API_KEY, "").orEmpty(),
                modele = model
            )
        } else {
            OllamaProvider(adresse = address, modele = model)
        }
    }

    private fun processPhrase(phrase: String) {
        val provider = try {
            selectedProvider()
        } catch (error: IllegalArgumentException) {
            status.text = error.message
            return
        }
        status.text = "Validation de la commande par le fournisseur IA…"
        pipelineExecutor.execute {
            val response = try {
                provider.obtenirAction(phrase)
            } catch (error: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        status.text = error.message ?: "Impossible de joindre le fournisseur IA."
                    }
                }
                return@execute
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                try {
                    val action = CommandeVocale.validerJson(response)
                    status.text = ExecuteurCommande.executer(this, action)
                } catch (_: IllegalArgumentException) {
                    status.text = "Réponse IA refusée : JSON invalide ou action non autorisée."
                } catch (_: SecurityException) {
                    status.text = "L'appareil a refusé cette action."
                } catch (_: android.content.ActivityNotFoundException) {
                    status.text = "Aucune application compatible n'est disponible."
                }
            }
        }
    }

    private fun listen() {
        val selectedRecognizer = recognizer
        if (selectedRecognizer == null) {
            status.text = "La reconnaissance vocale n'est pas activée."
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            selectedRecognizer.startListening(intent)
        } catch (_: IllegalStateException) {
            status.text = "La reconnaissance vocale est déjà en cours."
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
        recognizer?.destroy()
        recognizer = null
        pipelineExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    companion object {
        private const val REQUEST_AUDIO = 42
        private const val PREFERENCES_NAME = "assistant_vocal_settings"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_ADDRESS = "address"
        private const val KEY_MODEL = "model"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_ALLOW_SYSTEM_SPEECH = "allow_system_speech"
        private const val PROVIDER_OLLAMA = "ollama"
        private const val PROVIDER_ONLINE = "online"
        private const val OLLAMA_CHOICE_ID = 101
        private const val ONLINE_CHOICE_ID = 102
    }
}
