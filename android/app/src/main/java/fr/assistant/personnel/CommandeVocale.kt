package fr.assistant.personnel

sealed interface ActionVocale {
    data class Ouvrir(val cible: Cible) : ActionVocale
    data class Rechercher(val requete: String) : ActionVocale
    data class Alarme(val heure: Int, val minute: Int) : ActionVocale
    data class Minuteur(val secondes: Int) : ActionVocale
}

enum class Cible(val packageName: String?) {
    WHATSAPP("com.whatsapp"),
    CHROME("com.android.chrome"),
    YOUTUBE("com.google.android.youtube"),
    PARAMETRES(null)
}

object CommandeVocale {
    private val alarmTime = Regex("""(?:[01]\d|2[0-3]):[0-5]\d""")
    private val positiveInteger = Regex("""[1-9]\d*""")

    fun validerJson(json: String): ActionVocale {
        require(json.length <= MAX_ACTION_JSON_LENGTH) { "La réponse JSON est trop longue." }
        val fields = StrictStringObjectParser(json).parse()
        return when (fields["action"]) {
            "ouvrir" -> {
                requireExactKeys(fields, setOf("action", "cible"))
                val target = when (fields.getValue("cible")) {
                    "whatsapp" -> Cible.WHATSAPP
                    "chrome" -> Cible.CHROME
                    "youtube" -> Cible.YOUTUBE
                    "parametres" -> Cible.PARAMETRES
                    else -> invalid("Cible d'ouverture non autorisée.")
                }
                ActionVocale.Ouvrir(target)
            }
            "rechercher" -> {
                requireExactKeys(fields, setOf("action", "requete"))
                val query = fields.getValue("requete")
                require(query.isNotBlank() && query.length <= MAX_QUERY_LENGTH && query.none { Character.isISOControl(it) }) {
                    "La requête de recherche est vide, trop longue ou invalide."
                }
                ActionVocale.Rechercher(query)
            }
            "alarme" -> {
                requireExactKeys(fields, setOf("action", "heure"))
                val time = fields.getValue("heure")
                require(alarmTime.matches(time)) { "L'heure doit respecter le format HH:mm." }
                ActionVocale.Alarme(time.substring(0, 2).toInt(), time.substring(3, 5).toInt())
            }
            "minuteur" -> {
                requireExactKeys(fields, setOf("action", "secondes"))
                val seconds = fields.getValue("secondes")
                require(positiveInteger.matches(seconds)) { "La durée doit être un nombre entier positif." }
                val value = seconds.toLongOrNull()
                require(value != null && value <= MAX_TIMER_SECONDS) {
                    "La durée du minuteur doit être comprise entre 1 et 86400 secondes."
                }
                ActionVocale.Minuteur(value.toInt())
            }
            else -> invalid("Action inconnue ou non autorisée.")
        }
    }

    private fun requireExactKeys(fields: Map<String, String>, expected: Set<String>) {
        require(fields.keys == expected) { "Le JSON contient des champs manquants ou non autorisés." }
    }

    private fun invalid(message: String): Nothing = throw IllegalArgumentException(message)

    private class StrictStringObjectParser(private val source: String) {
        private var position = 0

        fun parse(): Map<String, String> {
            skipWhitespace()
            expect('{')
            skipWhitespace()
            val fields = linkedMapOf<String, String>()
            if (consume('}')) {
                finish()
                return fields
            }

            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                val value = readString()
                require(fields.put(key, value) == null) { "Les clés JSON en double sont interdites." }
                skipWhitespace()
                if (consume('}')) break
                expect(',')
            }
            finish()
            return fields
        }

        private fun readString(): String {
            expect('"')
            val result = StringBuilder()
            while (position < source.length) {
                val character = source[position++]
                when {
                    character == '"' -> return result.toString()
                    character == '\\' -> readEscape(result)
                    character.code < 0x20 -> invalid("Caractère de contrôle interdit dans une chaîne JSON.")
                    else -> result.append(character)
                }
            }
            invalid("Chaîne JSON incomplète.")
        }

        private fun readEscape(result: StringBuilder) {
            require(position < source.length) { "Séquence d'échappement JSON incomplète." }
            when (val escaped = source[position++]) {
                '"', '\\', '/' -> result.append(escaped)
                'b' -> result.append('\b')
                'f' -> result.append('\u000c')
                'n' -> result.append('\n')
                'r' -> result.append('\r')
                't' -> result.append('\t')
                'u' -> {
                    require(position + 4 <= source.length) { "Échappement Unicode JSON incomplet." }
                    val code = source.substring(position, position + 4).toIntOrNull(16)
                        ?: invalid("Échappement Unicode JSON invalide.")
                    result.append(code.toChar())
                    position += 4
                }
                else -> invalid("Séquence d'échappement JSON inconnue.")
            }
        }

        private fun finish() {
            skipWhitespace()
            require(position == source.length) { "Du contenu suit l'objet JSON." }
        }

        private fun expect(character: Char) {
            require(position < source.length && source[position] == character) {
                "JSON malformé à la position $position."
            }
            position++
        }

        private fun consume(character: Char): Boolean {
            if (position < source.length && source[position] == character) {
                position++
                return true
            }
            return false
        }

        private fun skipWhitespace() {
            while (position < source.length && source[position] in JSON_WHITESPACE) position++
        }

        private fun invalid(message: String): Nothing = throw IllegalArgumentException(message)

        companion object {
            private const val JSON_WHITESPACE = " \t\r\n"
        }
    }

    private const val MAX_QUERY_LENGTH = 500
    private const val MAX_ACTION_JSON_LENGTH = 4_096
    private const val MAX_TIMER_SECONDS = 86_400L
}
