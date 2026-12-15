package it.paleletribu.mywatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Trova-telefono: il pulsante sull'orologio è una funzione di sistema e non
// ha un aggancio pubblico. Qui si ascolta la notifica che il telefono mostra
// quando l'orologio lo cerca: se sul telefono non compare nessuna notifica,
// questo aggancio non scatta (da verificare sul campo; l'ultimo evento
// rilevato si vede in Strumenti proprio per questa verifica).
object TrovaTelefono {
    val paroleChiave = listOf(
        "trova telefono", "trova il telefono", "trova dispositivo",
        "cerca telefono", "cerca il telefono",
        "find my phone", "find phone", "find device", "find my device",
        "phone finder"
    )

    private fun scelte(c: Context) = c.getSharedPreferences("trova_telefono", Context.MODE_PRIVATE)

    fun ultimoEvento(c: Context): String =
        scelte(c).getString("ultimo_evento", null) ?: "Nessun evento rilevato finora."

    fun registra(c: Context, testo: String) =
        scelte(c).edit().putString("ultimo_evento", testo).apply()

    // Il permesso "accesso alle notifiche" si concede solo dalle impostazioni
    fun accessoConcesso(c: Context): Boolean {
        val attivi = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")
            ?: return false
        val mio = ComponentName(c, AscoltoNotifiche::class.java).flattenToString()
        return attivi.split(':').any { it.equals(mio, ignoreCase = true) }
    }

    fun apriImpostazioni(c: Context) {
        try {
            c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            c.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

class AscoltoNotifiche : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        val titolo = n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val testo = n.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val insieme = "$titolo $testo".lowercase(Locale.ITALIAN)
        if (TrovaTelefono.paroleChiave.none { insieme.contains(it) }) return

        val quando = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ITALIAN).format(Date())
        TrovaTelefono.registra(this, "$quando — da ${sbn.packageName}: $titolo / $testo")
        lancia()
    }

    private fun lancia() {
        val intento = Intent(this, TrovaTelefonoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // 1) Avvio diretto (Android può bloccarlo da sfondo)
        try { startActivity(intento) } catch (_: Exception) { }
        // 2) Piano B: notifica a schermo intero, come per le sveglie
        val gestore = getSystemService(NotificationManager::class.java)
        gestore.createNotificationChannel(
            NotificationChannel("trova_telefono", "Trova telefono", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Avvisa quando l'orologio cerca il telefono" })
        val schermo = PendingIntent.getActivity(this, 1001, intento,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        gestore.notify(1001, NotificationCompat.Builder(this, "trova_telefono")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Telefono cercato dall'orologio")
            .setContentText("Tocca per fermare il video")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(schermo, true)
            .setAutoCancel(true)
            .build())
    }
}
