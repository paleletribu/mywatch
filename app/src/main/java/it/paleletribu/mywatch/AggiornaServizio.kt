package it.paleletribu.mywatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// Stato condiviso tra il servizio di aggiornamento e la schermata
object Aggiorna {
    @Volatile var avanza: ((Long, Long) -> Unit)? = null
    @Volatile var fine: ((String?) -> Unit)? = null
    @Volatile var inCorso = false
    const val URL_APK = "https://github.com/paleletribu/mywatch/releases/latest/download/MyWatch.apk"
}

// Scarica l'aggiornamento in un servizio in primo piano: continua anche a schermo spento.
class AggiornaServizio : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (Aggiorna.inCorso) return START_NOT_STICKY
        Aggiorna.inCorso = true
        val gestore = getSystemService(NotificationManager::class.java)
        gestore.createNotificationChannel(NotificationChannel("aggiorna", "Aggiornamento", NotificationManager.IMPORTANCE_HIGH))
        avviaPrimoPiano(nota(-1))
        val wl = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mywatch:aggiorna").apply { acquire(10 * 60 * 1000L) }
        Thread {
            var errore: String? = null
            try {
                val f = File(File(cacheDir, "agg").apply { mkdirs() }, "MyWatch.apk")
                val c = URL(Aggiorna.URL_APK).openConnection() as HttpURLConnection
                c.connectTimeout = 20000; c.readTimeout = 30000
                try {
                    check(c.responseCode == 200) { "risposta ${c.responseCode}" }
                    val tot = c.contentLengthLong
                    c.inputStream.use { ins -> f.outputStream().use { out ->
                        val b = ByteArray(32768); var letti = 0L; var ultimo = 0L
                        while (true) {
                            val n = ins.read(b); if (n < 0) break
                            out.write(b, 0, n); letti += n
                            val ora = System.currentTimeMillis()
                            if (ora - ultimo > 250) {
                                ultimo = ora
                                Aggiorna.avanza?.invoke(letti, tot)
                                gestore.notify(41, nota(if (tot > 0) (letti * 100 / tot).toInt() else -1))
                            }
                        }
                        Aggiorna.avanza?.invoke(letti, tot)
                    } }
                } finally { c.disconnect() }
                pronto(f)
            } catch (e: Exception) { errore = e.message ?: e.javaClass.simpleName }
            finally {
                try { wl.release() } catch (_: Throwable) { }
                Aggiorna.inCorso = false
                Aggiorna.fine?.invoke(errore)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }.start()
        return START_NOT_STICKY
    }

    private fun avviaPrimoPiano(n: Notification) {
        if (android.os.Build.VERSION.SDK_INT >= 29)
            startForeground(41, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(41, n)
    }

    private fun nota(pct: Int): Notification = Notification.Builder(this, "aggiorna")
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle("Aggiornamento di MyWatch")
        .setContentText(if (pct >= 0) "Scarico… $pct%" else "Scarico…")
        .setProgress(100, pct.coerceAtLeast(0), pct < 0)
        .setOngoing(true).setOnlyAlertOnce(true).build()

    // Download finito: apre l'installazione; se lo schermo è spento la notifica lo riaccende
    private fun pronto(f: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.file", f)
        val installa = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try { startActivity(installa) } catch (_: Throwable) { }
        val pi = PendingIntent.getActivity(this, 42, installa,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        getSystemService(NotificationManager::class.java).notify(42,
            Notification.Builder(this, "aggiorna")
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Aggiornamento pronto")
                .setContentText("Tocca per installare MyWatch")
                .setCategory(Notification.CATEGORY_CALL)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi).setAutoCancel(true).build())
    }
}
