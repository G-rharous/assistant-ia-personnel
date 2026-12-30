package fr.assistant.personnel

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

interface IaProvider {
    fun obtenirAction(phrase: String): String
}

class OllamaProvider(
    adresse: String = DEFAULT_ADDRESS,
    modele: String = DEFAULT_MODEL
) : OpenAiCompatibleProvider(adresse, modele, null) {
    companion object {
        const val DEFAULT_ADDRESS = "http://localhost:11434/v1"
        const val DEFAULT_MODEL = "llama3.2"
    }
}

class ProviderEnLigneGratuit(
    adresse: String,
    cleApi: String,
    modele: String
) : OpenAiCompatibleProvider(adresse, modele, cleApi)

abstract class OpenAiCompatibleProvider internal constructor(
    private val adresse: String,
    private val modele: String,
    private val cleApi: String?
) : IaProvider {
    override fun obtenirAction(phrase: String): String {
        require(phrase.isNotBlank()) { "La commande vocale est vide." }
        require(modele.isNotBlank()) { "Le nom du modèle est requis." }

        val connection = endpoint().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.doOutput = true
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            cleApi?.takeIf(String::isNotBlank)?.let {
                connection.setRequestProperty("Authorization", "Bearer $it")
            }

            val payload = JSONObject()
                .put("model", modele)
                .put(
                    "messages",
                    JSONArray()
                        .put(JSONObject().put("role", "system").put("content", ACTION_INSTRUCTIONS))
                        .put(JSONObject().put("role", "user").put("content", phrase))
                )
                .toString()
            connection.outputStream.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
            }

            val statusCode = connection.responseCode
            val responseStream = if (statusCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
                    ?: throw IOException("Le fournisseur IA a renvoyé HTTP $statusCode.")
            }
            val responseBody = responseStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (statusCode !in 200..299) {
                throw IOException("Le fournisseur IA a renvoyé HTTP $statusCode.")
            }

            return JSONObject(responseBody)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        } finally {
            connection.disconnect()
        }
    }

    private fun endpoint(): java.net.URL {
        val base = adresse.trim().trimEnd('/')
        val uri = URI(base)
        require(uri.scheme == "http" || uri.scheme == "https") {
            "L'adresse du fournisseur doit utiliser HTTP ou HTTPS."
        }
        require(cleApi == null || uri.scheme == "https") {
            "Le fournisseur en ligne doit utiliser HTTPS."
        }
        require(!uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null) {
            "L'adresse du fournisseur n'est pas valide."
        }
        val path = uri.path.orEmpty().trimEnd('/')
        val endpointPath = if (path.endsWith("/chat/completions")) path else "$path/chat/completions"
        return URI(uri.scheme, null, uri.host, uri.port, endpointPath, null, null).toURL()
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 30_000
        const val ACTION_INSTRUCTIONS = """
Tu traduis la demande utilisateur en une commande exécutable. Réponds uniquement par un objet JSON strict, sans Markdown ni texte autour. Toutes les valeurs doivent être des chaînes.
Schémas autorisés :
{"action":"ouvrir","cible":"whatsapp"} ou {"action":"ouvrir","cible":"chrome"} ou {"action":"ouvrir","cible":"youtube"} ou {"action":"ouvrir","cible":"parametres"}
{"action":"rechercher","requete":"texte de recherche"}
{"action":"alarme","heure":"HH:mm"}
{"action":"minuteur","secondes":"nombre entier positif"}
Ne produis aucune autre action, aucune clé supplémentaire et aucune donnée autre que ces schémas. Pour toute demande non prise en charge, ne produis pas une action autorisée.
"""
    }
}
