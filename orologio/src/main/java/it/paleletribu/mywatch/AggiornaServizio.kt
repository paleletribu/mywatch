package it.paleletribu.mywatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// Scarica e installa l'aggiornamento in un servizio in primo piano:
// continua anche se lo schermo dell'orologio si spegne.
class AggiornaServizio : Service() {
    private var urlApk = ""
    private var testoFine = "Aggiornata. Riapri l'app."
    private val AZIONE = "it.paleletribu.mywatch.orologio.INSTALLA"
    private var wl: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (Aggiornamento.inCorso) return START_NOT_STICKY
        Aggiornamento.inCorso = true
        urlApk = i?.getStringExtra("url") ?: (Aggiornamento.BASE + "MyWatchOrologio.apk")
        testoFine = i?.getStringExtra("fine") ?: testoFine
        val gestore = getSystemService(NotificationManager::class.java)
        gestore.createNotificationChannel(NotificationChannel("aggiorna", "Aggiornamento", NotificationManager.IMPORTANCE_HIGH))
        val n = nota(-1)
        if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(41, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(41, n)
        wl = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mywatch:aggiorna").apply { acquire(15 * 60 * 1000L) }
        Thread {
            try {
                // Se su GitHub c'è la stessa versione che ho già, lo dico e non scarico niente
                try {
                    val h = URL("https://github.com/paleletribu/mywatch/releases/latest").openConnection() as HttpURLConnection
                    h.instanceFollowRedirects = false; h.connectTimeout = 20000; h.readTimeout = 30000
                    val loc = h.getHeaderField("Location") ?: ""
                    val su = Regex("mk-(\\d+)").find(loc)?.groupValues?.get(1)?.toLong()
                    val mia = packageManager.getPackageInfo(packageName, 0).longVersionCode
                    if (su != null && su <= mia) {
                        fine("Già aggiornata: hai la Mk $mia, su GitHub c'è la Mk $su."); return@Thread
                    }
                    if (su != null) Aggiornamento.m("Trovata la Mk $su (hai la Mk $mia). Scarico…")
                } catch (_: Throwable) { }
                val file = File(cacheDir, "orologio.apk")
                file.delete()
                var totale = -1L
                var tentativo = 0
                // Connessione lenta: tempi lunghi e, se si interrompe, riparte da dove era arrivato
                while (true) {
                    try {
                        val c = URL(urlApk).openConnection() as HttpURLConnection
                        c.connectTimeout = 40000; c.readTimeout = 120000; c.instanceFollowRedirects = true
                        val gia = file.length()
                        if (gia > 0) c.setRequestProperty("Range", "bytes=$gia-")
                        val codice = c.responseCode
                        if (codice != 200 && codice != 206) { fine("Errore di rete: $codice"); return@Thread }
                        val scrivi = if (codice == 206) gia else 0L
                        if (codice == 200 && gia > 0) file.delete()
                        if (totale < 0) totale = scrivi + c.contentLengthLong
                        var letti = scrivi
                        c.inputStream.use { ins -> java.io.FileOutputStream(file, codice == 206).use { out ->
                            val b = ByteArray(32768); var ultimo = 0L
                            while (true) {
                                val k = ins.read(b); if (k < 0) break
                                out.write(b, 0, k); letti += k
                                if (totale > 0) Aggiornamento.p((letti * 100 / totale).toInt())
                                if (System.currentTimeMillis() - ultimo > 500) {
                                    ultimo = System.currentTimeMillis()
                                    gestore.notify(41, nota(if (totale > 0) (letti * 100 / totale).toInt() else -1))
                                    Aggiornamento.m("Scarico… " + (letti / 1024) + " KB")
                                }
                            }
                        } }
                        if (totale > 0 && file.length() < totale) throw java.io.IOException("download incompleto")
                        break
                    } catch (e: java.io.IOException) {
                        tentativo++
                        if (tentativo >= 8) {
                            fine("Rete troppo lenta o assente (" + e.javaClass.simpleName + "). Accendi il Wi-Fi dell'orologio e riprova.")
                            return@Thread
                        }
                        Aggiornamento.m("Rete lenta, riprovo ($tentativo/8)…")
                        Thread.sleep(2000)
                    }
                }
                Aggiornamento.p(100); Aggiornamento.m("Scaricato. Installo…")
                installa(file)
            } catch (e: Throwable) { fine("Errore: " + e.javaClass.simpleName + " " + e.message) }
        }.start()
        return START_NOT_STICKY
    }

    private fun nota(pct: Int): Notification = Notification.Builder(this, "aggiorna")
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle("Aggiornamento di WatchP")
        .setContentText(if (pct >= 0) "Scarico… $pct%" else "Scarico…")
        .setProgress(100, pct.coerceAtLeast(0), pct < 0)
        .setOngoing(true).setOnlyAlertOnce(true).build()

    private fun fine(testo: String) {
        Aggiornamento.p(-2); Aggiornamento.m(testo)
        Aggiornamento.inCorso = false
        try { wl?.release() } catch (_: Throwable) { }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun installa(file: File) {
        val pi = packageManager.packageInstaller
        val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        pi.openSession(id).use { s ->
            file.inputStream().use { i -> s.openWrite("orologio.apk", 0, file.length()).use { o -> i.copyTo(o); s.fsync(o) } }
            val rx = object : BroadcastReceiver() {
                override fun onReceive(c: Context, it: Intent) {
                    when (it.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
                        PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                            @Suppress("DEPRECATION")
                            val conferma = it.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                            conferma?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try { c.startActivity(conferma) } catch (_: Throwable) { }
                            // Con lo schermo spento la notifica lo riaccende per la conferma
                            val pend = PendingIntent.getActivity(c, 43, conferma,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                            c.getSystemService(NotificationManager::class.java).notify(42,
                                Notification.Builder(c, "aggiorna")
                                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                                    .setContentTitle("Aggiornamento pronto")
                                    .setContentText("Tocca per installare")
                                    .setCategory(Notification.CATEGORY_CALL)
                                    .setFullScreenIntent(pend, true)
                                    .setContentIntent(pend).setAutoCancel(true).build())
                            Aggiornamento.m("Conferma l'installazione")
                        }
                        PackageInstaller.STATUS_SUCCESS -> { c.getSystemService(NotificationManager::class.java).cancel(42); fine(testoFine) }
                        else -> fine("Installazione non riuscita: " + it.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
                    }
                }
            }
            val filtro = IntentFilter(AZIONE)
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(rx, filtro, Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(rx, filtro)
            val pend = PendingIntent.getBroadcast(this, id, Intent(AZIONE).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(pend.intentSender)
            // Il servizio resta in vita fino all'esito (al massimo 10 minuti)
            Handler(Looper.getMainLooper()).postDelayed({ if (Aggiornamento.inCorso) fine("Tempo scaduto") }, 15 * 60 * 1000L)
        }
    }
}
