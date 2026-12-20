package it.paleletribu.mywatch

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// Gioco scelto in Giocatorio e punteggi mandati dall'orologio, in attesa di entrare in Giocatorio.
object Partite {
    private fun pref(c: Context) = c.getSharedPreferences("partite", Context.MODE_PRIVATE)

    fun gioco(c: Context): String = pref(c).getString("gioco", "") ?: ""
    fun impostaGioco(c: Context, titolo: String) { pref(c).edit().putString("gioco", titolo).apply() }

    fun coda(c: Context): JSONArray = JSONArray(pref(c).getString("coda", "[]"))

    fun aggiungi(c: Context, partita: JSONObject) {
        val l = coda(c)
        for (i in 0 until l.length()) if (l.getJSONObject(i).optLong("ts") == partita.optLong("ts")) return
        l.put(partita)
        pref(c).edit().putString("coda", l.toString()).apply()
    }

    fun togli(c: Context, ts: Set<Long>) {
        val l = coda(c); val resto = JSONArray()
        for (i in 0 until l.length()) if (l.getJSONObject(i).optLong("ts") !in ts) resto.put(l.get(i))
        pref(c).edit().putString("coda", resto.toString()).apply()
    }
}
