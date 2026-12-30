package fr.assistant.personnel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CommandeVocaleTest {
    @Test
    fun acceptsOnlyWhitelistedOpeningTargets() {
        val expected = mapOf(
            "whatsapp" to Cible.WHATSAPP,
            "chrome" to Cible.CHROME,
            "youtube" to Cible.YOUTUBE,
            "parametres" to Cible.PARAMETRES
        )

        expected.forEach { (target, whitelisted) ->
            assertEquals(
                ActionVocale.Ouvrir(whitelisted),
                CommandeVocale.validerJson("""{"action":"ouvrir","cible":"$target"}""")
            )
        }
        assertRejected("""{"action":"ouvrir","cible":"fichiers"}""")
    }

    @Test
    fun acceptsSearchAlarmAndTimerWithValidatedArguments() {
        assertEquals(
            ActionVocale.Rechercher("météo demain"),
            CommandeVocale.validerJson("""{"action":"rechercher","requete":"météo demain"}""")
        )
        assertEquals(
            ActionVocale.Alarme(7, 5),
            CommandeVocale.validerJson("""{"action":"alarme","heure":"07:05"}""")
        )
        assertEquals(
            ActionVocale.Minuteur(90),
            CommandeVocale.validerJson("""{"action":"minuteur","secondes":"90"}""")
        )
    }

    @Test
    fun rejectsMalformedOrNonStrictJson() {
        listOf(
            """{"action":"ouvrir","cible":"chrome" """,
            """{"action":"ouvrir","cible":"chrome"} trailing""",
            """```json
                {"action":"ouvrir","cible":"chrome"}
                ```""",
            """{"action":"ouvrir","action":"ouvrir","cible":"chrome"}""",
            """{"action":"ouvrir","cible":"chrome","extra":"oui"}""",
            """{"action":"ouvrir","cible":"chrome","requete":"x"}""",
            """{"action":"ouvrir","cible":1}""",
            """{"action":"supprimer","cible":"fichier"}""",
            """{"action":"alarme","heure":"24:00"}""",
            """{"action":"minuteur","secondes":"0"}""",
            """{"action":"minuteur","secondes":"86401"}""",
            """{"action":"rechercher","requete":"   "}""",
            """{"action":"minuteur","secondes":${"9".repeat(4097)}}"""
        ).forEach(::assertRejected)
    }

    private fun assertRejected(json: String) {
        assertThrows(IllegalArgumentException::class.java) {
            CommandeVocale.validerJson(json)
        }
    }
}
