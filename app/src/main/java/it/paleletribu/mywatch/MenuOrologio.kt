package it.paleletribu.mywatch

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// Quali voci compaiono nel menu dell'orologio e in che ordine (la scelta si fa dalla pagina «Menu dell'orologio»).
object MenuOrologio {
    private fun pref(c: Context) = c.getSharedPreferences("menuorologio", Context.MODE_PRIVATE)

    fun json(c: Context): JSONObject = try { JSONObject(pref(c).getString("m", "{}")!!) } catch (_: Throwable) { JSONObject() }

    fun salva(c: Context, ordine: JSONArray, nascosti: JSONArray) {
        pref(c).edit().putString("m", JSONObject().put("ordine", ordine).put("nascosti", nascosti).toString()).apply()
    }
}
