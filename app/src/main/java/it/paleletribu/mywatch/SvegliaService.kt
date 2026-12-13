package it.paleletribu.mywatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class SvegliaService : Service() {
    companion object {
        const val SPEGNI = "spegni"
        const val RIMANDA = "rimanda"
    }

    private val timer = Handler(Looper.getMainLooper())
    private var id = 0

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            SPEGNI -> { chiudi(); return START_NOT_STICKY }
            RIMANDA -> { Sveglie.rimanda(this, id, 9); chiudi(); return START_NOT_STICKY }
        }
        id = i?.getIntExtra("id", 0) ?: 0
        val nome = Sveglie.trova(this, id)?.optString("nome").orEmpty().ifBlank { "Sveglia" }

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("sveglie", "Sveglie", NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) })
        val schermo = PendingIntent.getActivity(this, 1,
            Intent(this, SvegliaActivity::class.java).putExtra("nome", nome),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun tasto(azione: String, codice: Int) = PendingIntent.getService(this, codice,
            Intent(this, SvegliaService::class.java).setAction(azione),
            PendingIntent.FLAG_IMMUTABLE)
        val avviso: Notification = NotificationCompat.Builder(this, "sveglie")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(nome)
            .setContentText("Sveglia di MyWatch")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(schermo)
            .setFullScreenIntent(schermo, true)
            .addAction(0, "Spegni", tasto(SPEGNI, 2))
            .addAction(0, "Rimanda 9 min", tasto(RIMANDA, 3))
            .build()
        ServiceCompat.startForeground(this, 1, avviso,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)

        Suono.parti(this, Suono.sveglia())
        getSystemService(Vibrator::class.java)
            .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 700), 0))
        timer.removeCallbacksAndMessages(null)
        timer.postDelayed({ chiudi() }, 5 * 60_000L)
        return START_NOT_STICKY
    }

    private fun chiudi() {
        sendBroadcast(Intent(SvegliaActivity.CHIUDI).setPackage(packageName))
        stopSelf()
    }

    override fun onDestroy() {
        timer.removeCallbacksAndMessages(null)
        Suono.ferma()
        getSystemService(Vibrator::class.java).cancel()
        super.onDestroy()
    }
}
