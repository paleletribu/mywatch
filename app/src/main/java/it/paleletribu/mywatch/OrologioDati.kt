package it.paleletribu.mywatch

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// Passi e battito mandati dall'orologio (contatore dei passi dell'orologio, battito del momento)
object OrologioDati {
    private fun pref(c: Context) = c.getSharedPreferences("orologio_dati", Context.MODE_PRIVATE)

    fun salva(c: Context, t: Long, passi: Long, bpm: Int) {
        val l = JSONArray(pref(c).getString("lista", "[]"))
        l.put(JSONObject().put("t", t).put("passi", passi).put("bpm", bpm))
        val tenute = JSONArray()
        for (i in maxOf(0, l.length() - 500) until l.length()) tenute.put(l.get(i))
        pref(c).edit().putString("lista", tenute.toString()).apply()
    }

    fun ultimo(c: Context): JSONObject? {
        val l = JSONArray(pref(c).getString("lista", "[]"))
        if (l.length() == 0) return null
        val u = l.getJSONObject(l.length() - 1)
        // l'ultimo battito valido, anche se la lettura più recente non lo aveva
        var bpm = 0; var tb = 0L
        for (i in l.length() - 1 downTo 0) {
            val o = l.getJSONObject(i)
            if (o.optInt("bpm") > 0) { bpm = o.getInt("bpm"); tb = o.getLong("t"); break }
        }
        return JSONObject().put("t", u.getLong("t")).put("passi", u.getLong("passi"))
            .put("bpm", bpm).put("tBpm", tb)
    }
}
