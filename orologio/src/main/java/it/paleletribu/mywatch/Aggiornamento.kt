package it.paleletribu.mywatch

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings

// Stato dell'aggiornamento, condiviso tra il servizio che scarica e la schermata
object Aggiornamento {
    @Volatile var progresso: ((Int) -> Unit)? = null
    @Volatile var messaggio: ((String) -> Unit)? = null
    @Volatile var ultimoP = -2
    @Volatile var ultimoMsg = ""
    @Volatile var inCorso = false
    private val principale = Handler(Looper.getMainLooper())

    fun p(v: Int) { ultimoP = v; principale.post { progresso?.invoke(v) } }
    fun m(t: String) { ultimoMsg = t; principale.post { messaggio?.invoke(t) } }

    const val BASE = "https://github.com/paleletribu/mywatch/releases/latest/download/"

    fun avvia(a: Activity, file: String = "MyWatchOrologio.apk", fine: String = "Aggiornata. Riapri l'app.") {
        if (inCorso) return
        if (!a.packageManager.canRequestPackageInstalls()) {
            m("Serve il permesso «installa app sconosciute»: lo apro. Poi riprova.")
            try {
                a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + a.packageName)))
            } catch (e: Throwable) { m("Impostazione non disponibile su questo orologio: " + e.message) }
            return
        }
        m("Scarico…"); p(-1)
        a.startForegroundService(Intent(a, AggiornaServizio::class.java)
            .putExtra("url", BASE + file).putExtra("fine", fine))
    }
}
