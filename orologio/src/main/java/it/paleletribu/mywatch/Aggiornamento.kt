package it.paleletribu.mywatch

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// Scarica l'ultima versione dell'app dell'orologio da GitHub e la installa.
object Aggiornamento {
    private const val URL_APK = "https://github.com/paleletribu/mywatch/releases/latest/download/MyWatchOrologio.apk"
    private const val AZIONE = "it.paleletribu.mywatch.orologio.INSTALLA"

    fun avvia(a: Activity, progresso: (Int) -> Unit, esito: (String) -> Unit) {
        val ui = { t: String -> a.runOnUiThread { esito(t) } }
        val prog = { p: Int -> a.runOnUiThread { progresso(p) } }
        if (!a.packageManager.canRequestPackageInstalls()) {
            ui("Serve il permesso «installa app sconosciute»: lo apro. Poi riprova.")
            try {
                a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + a.packageName)))
            } catch (e: Throwable) { ui("Impostazione non disponibile su questo orologio: " + e.message) }
            return
        }
        ui("Scarico…"); prog(-1)
        Thread {
            try {
                val file = File(a.cacheDir, "orologio.apk")
                var c = URL(URL_APK).openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 30000
                c.instanceFollowRedirects = true
                if (c.responseCode != 200) { ui("Errore di rete: " + c.responseCode); prog(-2); return@Thread }
                val tot = c.contentLength
                c.inputStream.use { i -> file.outputStream().use { o ->
                    val buf = ByteArray(32768); var n: Int; var letti = 0L; var ultimo = 0L
                    while (i.read(buf).also { n = it } > 0) {
                        o.write(buf, 0, n); letti += n
                        if (tot > 0) prog((letti * 100 / tot).toInt())
                        if (letti - ultimo > 300000) { ultimo = letti; ui("Scarico… " + (letti / 1024) + " KB" + (if (tot > 0) " di " + (tot / 1024) else "")) }
                    }
                } }
                prog(100); ui("Scaricato. Installo…")
                installa(a, file, ui, prog)
            } catch (e: Throwable) { prog(-2); ui("Errore: " + e.javaClass.simpleName + " " + e.message) }
        }.start()
    }

    private fun installa(a: Activity, file: File, ui: (String) -> Unit, prog: (Int) -> Unit) {
        val pi = a.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            file.inputStream().use { i -> s.openWrite("orologio.apk", 0, file.length()).use { o ->
                i.copyTo(o); s.fsync(o) } }
            val rx = object : BroadcastReceiver() {
                override fun onReceive(c: Context, it: Intent) {
                    when (it.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
                        PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                            @Suppress("DEPRECATION")
                            val conferma = it.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                            conferma?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try { c.startActivity(conferma) } catch (e: Throwable) { ui("Conferma non aperta: " + e.message) }
                        }
                        PackageInstaller.STATUS_SUCCESS -> { prog(-2); ui("Aggiornata. Riapri l'app.") }
                        else -> { prog(-2); ui("Installazione non riuscita: " + it.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)) }
                    }
                }
            }
            val filtro = IntentFilter(AZIONE)
            if (android.os.Build.VERSION.SDK_INT >= 33) a.registerReceiver(rx, filtro, Context.RECEIVER_NOT_EXPORTED)
            else a.registerReceiver(rx, filtro)
            val pend = PendingIntent.getBroadcast(a, id,
                Intent(AZIONE).setPackage(a.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(pend.intentSender)
        }
    }
}
