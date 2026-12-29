package fr.assistant.personnel

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object ExecuteurCommande {
    fun executer(activity: Activity, action: ActionVocale): String {
        val intent = when (action) {
            is ActionVocale.Ouvrir -> {
                if (action.cible == Cible.PARAMETRES) {
                    Intent(android.provider.Settings.ACTION_SETTINGS)
                } else {
                    val packageName = requireNotNull(action.cible.packageName)
                    activity.packageManager.getLaunchIntentForPackage(packageName)
                        ?: throw ActivityNotFoundException("L'application demandée n'est pas installée.")
                }
            }
            is ActionVocale.Rechercher -> {
                val query = URLEncoder.encode(action.requete, StandardCharsets.UTF_8.name())
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$query"))
            }
            is ActionVocale.Alarme -> {
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, action.heure)
                    .putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            }
            is ActionVocale.Minuteur -> {
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, action.secondes)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            }
        }

        activity.startActivity(intent)
        return when (action) {
            is ActionVocale.Ouvrir -> "Ouverture de ${action.cible.name.lowercase()}…"
            is ActionVocale.Rechercher -> "Recherche de « ${action.requete} »…"
            is ActionVocale.Alarme -> "Ouverture du réglage d'alarme…"
            is ActionVocale.Minuteur -> "Ouverture du minuteur…"
        }
    }
}
