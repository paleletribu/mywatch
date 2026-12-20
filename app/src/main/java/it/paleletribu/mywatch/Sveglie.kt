package it.paleletribu.mywatch

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

// Le sveglie restano sul telefono; i giorni vanno da 1 (lunedì) a 7 (domenica)
object Sveglie {
    private const val RIMANDA = 1_000_000

    private fun archivio(c: Context) = c.getSharedPreferences("sveglie", Context.MODE_PRIVATE)

    fun lista(c: Context): List<JSONObject> {
        val a = JSONArray(archivio(c).getString("lista", "[]"))
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    fun trova(c: Context, id: Int) = lista(c).firstOrNull { it.getInt("id") == id }

    private fun scrivi(c: Context, l: List<JSONObject>) {
        archivio(c).edit().putString("lista",
            JSONArray(l.sortedBy { it.getInt("ora") * 60 + it.getInt("minuto") }).toString()).commit()
    }

    fun salva(c: Context, dati: JSONObject) {
        val l = lista(c)
        var id = dati.optInt("id", 0)
        if (id <= 0) id = (l.maxOfOrNull { it.getInt("id") } ?: 0) + 1
        val nuova = JSONObject()
            .put("id", id)
            .put("nome", dati.optString("nome").take(60))
            .put("ora", dati.getInt("ora").coerceIn(0, 23))
            .put("minuto", dati.getInt("minuto").coerceIn(0, 59))
            .put("giorni", dati.optJSONArray("giorni") ?: JSONArray())
            .put("attiva", dati.optBoolean("attiva", true))
        // Ripetizione mensile: n = 1..5 (n-esimo) oppure -1 (ultimo); giorno 1=lunedì..7=domenica
        dati.optJSONObject("mensile")?.let { m ->
            val n = m.optInt("n", 1).let { if (it == 0) 1 else it.coerceIn(-1, 5) }
            nuova.put("mensile", JSONObject().put("n", n).put("giorno", m.optInt("giorno", 1).coerceIn(1, 7)))
        }
        scrivi(c, l.filter { it.getInt("id") != id } + nuova)
        annulla(c, id)
        annulla(c, id + RIMANDA)
        programma(c, nuova)
    }

    fun elimina(c: Context, id: Int) {
        scrivi(c, lista(c).filter { it.getInt("id") != id })
        annulla(c, id)
        annulla(c, id + RIMANDA)
    }

    // Dopo il riavvio del telefono o un aggiornamento dell'app
    fun programmaTutte(c: Context) = lista(c).forEach { programma(c, it) }

    // La sveglia senza giorni suona una volta sola
    fun suonata(c: Context, id: Int) {
        val s = trova(c, id) ?: return
        if (s.getJSONArray("giorni").length() == 0 && !s.has("mensile")) {
            scrivi(c, lista(c).filter { it.getInt("id") != id } + s.put("attiva", false))
        } else programma(c, s)
    }

    fun rimanda(c: Context, id: Int, minuti: Int) =
        imposta(c, id + RIMANDA, id, System.currentTimeMillis() + minuti * 60_000L)

    private fun programma(c: Context, s: JSONObject) {
        if (!s.getBoolean("attiva")) return
        val giorni = s.getJSONArray("giorni").let { a -> (0 until a.length()).map { a.getInt(it) } }
        val alle = LocalTime.of(s.getInt("ora"), s.getInt("minuto"))
        val adesso = ZonedDateTime.now()
        val mens = s.optJSONObject("mensile")
        val quando = if (mens != null) {
            val n = mens.getInt("n"); val g = mens.getInt("giorno")
            (0L..400L).asSequence()
                .map { ZonedDateTime.of(LocalDate.now().plusDays(it), alle, ZoneId.systemDefault()) }
                .firstOrNull { it.isAfter(adesso) && it.dayOfWeek.value == g && giustoDelMese(it.toLocalDate(), n) }
        } else (0L..7L).asSequence()
            .map { ZonedDateTime.of(LocalDate.now().plusDays(it), alle, ZoneId.systemDefault()) }
            .firstOrNull { it.isAfter(adesso) && (giorni.isEmpty() || it.dayOfWeek.value in giorni) }
        if (quando == null) return
        imposta(c, s.getInt("id"), s.getInt("id"), quando.toInstant().toEpochMilli())
    }

    // n = 1..5: il primo, secondo... di quel giorno nel mese; -1: l'ultimo
    private fun giustoDelMese(d: LocalDate, n: Int) =
        if (n == -1) d.plusDays(7).month != d.month else (d.dayOfMonth - 1) / 7 + 1 == n

    private fun chiamata(c: Context, codice: Int, id: Int) = PendingIntent.getBroadcast(
        c, codice, Intent(c, Ricevitore::class.java).setAction(Ricevitore.SUONA).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun imposta(c: Context, codice: Int, id: Int, quando: Long) {
        val apri = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        try {
            c.getSystemService(AlarmManager::class.java)
                .setAlarmClock(AlarmManager.AlarmClockInfo(quando, apri), chiamata(c, codice, id))
        } catch (_: SecurityException) {
            // Senza il permesso "Sveglie e promemoria" la pagina lo segnala
        }
    }

    private fun annulla(c: Context, codice: Int) =
        c.getSystemService(AlarmManager::class.java).cancel(chiamata(c, codice, codice))

    fun esatte(c: Context) = android.os.Build.VERSION.SDK_INT < 31 ||
        c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    // Prossima sveglia di sistema (di solito dell'app Orologio): è l'unica
    // che Android lascia leggere a un'altra app. Le altre sveglie già nel
    // telefono non si possono elencare: vanno ricopiate una volta a mano
    // (importazione assistita in Strumenti), poi le gestisce MyWatch.
    fun prossimaSistema(c: Context): JSONObject? {
        val info = c.getSystemService(AlarmManager::class.java).nextAlarmClock ?: return null
        val quando = java.time.Instant.ofEpochMilli(info.triggerTime)
            .atZone(ZoneId.systemDefault())
        return JSONObject()
            .put("ora", quando.hour)
            .put("minuto", quando.minute)
            .put("giorno", quando.dayOfWeek.value)
            .put("quando", quando.toString())
    }

    // Importazione assistita: ricrea in WatchP una sveglia già presente
    // nel telefono (ora, giorni 1=lunedì..7=domenica, etichetta)
    fun importa(c: Context, nome: String, ora: Int, minuto: Int, giorni: List<Int>) {
        salva(c, JSONObject()
            .put("nome", nome.ifBlank { "Sveglia importata" })
            .put("ora", ora)
            .put("minuto", minuto)
            .put("giorni", JSONArray(giorni.filter { it in 1..7 }.distinct()))
            .put("attiva", true))
    }
}
