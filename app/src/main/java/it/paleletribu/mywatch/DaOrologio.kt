package it.paleletribu.mywatch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Riceve i comandi dall'app MyWatch installata sull'orologio.
class DaOrologio : WearableListenerService() {
    override fun onMessageReceived(e: MessageEvent) {
        if (e.path != "/trova") return
        val quando = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ITALIAN).format(Date())
        TrovaTelefono.registra(this, "$quando — comando dall'app dell'orologio")
        val intento = Intent(this, TrovaTelefonoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try { startActivity(intento) } catch (_: Exception) { }
        val gestore = getSystemService(NotificationManager::class.java)
        gestore.createNotificationChannel(
            NotificationChannel("trova_telefono", "Trova telefono", NotificationManager.IMPORTANCE_HIGH))
        val schermo = PendingIntent.getActivity(this, 1001, intento,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        gestore.notify(1001, NotificationCompat.Builder(this, "trova_telefono")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Telefono cercato dall'orologio")
            .setContentText("Tocca per fermare il video")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(schermo, true)
            .setAutoCancel(true).build())
    }
}
