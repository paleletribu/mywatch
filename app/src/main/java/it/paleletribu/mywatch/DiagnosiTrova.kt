package it.paleletribu.mywatch

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Registro del trova-telefono su file (non sulle preferenze): la schermata del
// video gira in un processo a parte e, se si chiude di colpo, l'app principale
// può leggere qui cosa stava facendo e il motivo dato da Android.
object DiagnosiTrova {
    private fun file(c: Context, nome: String) = File(c.filesDir, "trova_$nome.txt")

    fun righe(c: Context, nome: String): Set<String> = try {
        file(c, nome).readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    } catch (_: Throwable) { emptySet() }

    fun scriviRighe(c: Context, nome: String, valori: Collection<String>) = scriviTesto(c, nome, valori.joinToString("\n"))

    fun testo(c: Context, nome: String): String = try { file(c, nome).readText() } catch (_: Throwable) { "" }

    fun scriviTesto(c: Context, nome: String, t: String) {
        try { file(c, nome).writeText(t) } catch (_: Throwable) { }
    }

    fun nomeMotivo(codice: Int) = when (codice) {
        1 -> "uscita volontaria"; 2 -> "segnale"; 3 -> "poca memoria"; 4 -> "errore Java"
        5 -> "errore nativo (crash del codec o del sistema)"; 6 -> "app bloccata (ANR)"
        7 -> "avvio fallito"; 8 -> "permesso cambiato"; 9 -> "troppe risorse"
        10 -> "chiusa dall'utente"; 11 -> "fermata dall'utente"; 12 -> "dipendenza chiusa"
        13 -> "altro"; 14 -> "congelata"; else -> "codice $codice"
    }

    // Ultime chiusure del processo del video, come le ha registrate Android (11 o più)
    fun chiusureVideo(c: Context): String {
        if (Build.VERSION.SDK_INT < 30) return ""
        return try {
            val ora = SimpleDateFormat("dd/MM HH:mm:ss", Locale.ITALIAN)
            (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
                .getHistoricalProcessExitReasons(c.packageName, 0, 8)
                .filter { it.processName?.endsWith(":trova") == true }
                .take(2)
                .joinToString("\n") {
                    "• ${ora.format(Date(it.timestamp))} — ${nomeMotivo(it.reason)}" +
                        (it.description?.let { d -> " ($d)" } ?: "")
                }
        } catch (_: Throwable) { "" }
    }

    // Testo per Strumenti, sotto "Trova telefono"
    fun riassunto(c: Context): String {
        val sb = StringBuilder()
        val problema = testo(c, "problema")
        if (problema.isNotBlank()) sb.append("\nUltimo problema del video: ").append(problema.trim())
        val saltati = righe(c, "salta")
        if (saltati.isNotEmpty()) sb.append("\nPassi disattivati: ").append(saltati.joinToString())
        val inCorso = righe(c, "in_corso")
        if (inCorso.isNotEmpty()) sb.append("\nPassi in corso quando si è chiuso: ").append(inCorso.joinToString())
        val errore = testo(c, "errore")
        if (errore.isNotBlank()) sb.append("\nErrore: ").append(errore.trim())
        val chiusure = chiusureVideo(c)
        if (chiusure.isNotBlank()) sb.append("\nChiusure del video registrate da Android:\n").append(chiusure)
        return sb.toString()
    }
}
