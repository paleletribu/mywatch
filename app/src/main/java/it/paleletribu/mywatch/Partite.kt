package it.paleletribu.mywatch

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// Gioco scelto in Giocatorio e punteggi mandati dall'orologio, in attesa di entrare in Giocatorio.
object Partite {
    fun url(c: Context): String = c.getSharedPreferences("partite", Context.MODE_PRIVATE).getString("url", "") ?: ""
    fun chiave(c: Context): String = c.getSharedPreferences("partite", Context.MODE_PRIVATE).getString("chiave", "") ?: ""
    fun impostaOnline(c: Context, url: String, chiave: String) {
        c.getSharedPreferences("partite", Context.MODE_PRIVATE).edit().putString("url", url).putString("chiave", chiave).apply()
    }

    // Manda al foglio online le partite in coda; quelle andate a buon fine escono dalla coda.
    fun inviaCoda(c: Context) {
        val u = url(c); val k = chiave(c)
        if (u.isEmpty() || k.isEmpty()) return
        Thread {
            try {
                val l = coda(c); val fatti = HashSet<Long>()
                for (i in 0 until l.length()) {
                    val p = l.getJSONObject(i)
                    try {
                        val corpo = JSONObject().put("chiave", k).put("azione", "aggiungi")
                            .put("punto", JSONObject().put("ts", p.getLong("ts")).put("game", p.optString("game", "Partita"))
                                .put("points", p.getJSONObject("points")).put("da", "orologio")
                                .put("gruppo", p.optString("group", "")))
                        val h = java.net.URL(u).openConnection() as java.net.HttpURLConnection
                        h.requestMethod = "POST"; h.doOutput = true; h.instanceFollowRedirects = true
                        h.connectTimeout = 20000; h.readTimeout = 30000
                        h.setRequestProperty("Content-Type", "text/plain;charset=utf-8")
                        h.outputStream.use { it.write(corpo.toString().toByteArray()) }
                        val r = h.inputStream.bufferedReader().readText()
                        if (JSONObject(r).optBoolean("ok")) fatti.add(p.getLong("ts"))
                    } catch (_: Throwable) { }
                }
                if (fatti.isNotEmpty()) togli(c, fatti)
            } catch (_: Throwable) { }
        }.start()
    }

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
