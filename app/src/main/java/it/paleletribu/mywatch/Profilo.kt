package it.paleletribu.mywatch

import android.content.Context
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// Altezza, data di nascita e sesso: servono per calcolare la composizione del corpo dalla bilancia.
// Restano solo sul telefono, non finiscono mai nel codice.
object Profilo {
    private fun p(c: Context) = c.getSharedPreferences("profilo", Context.MODE_PRIVATE)

    fun salva(c: Context, altezza: Double, nascita: String, maschio: Boolean) {
        p(c).edit().putFloat("h", altezza.toFloat()).putString("n", nascita).putBoolean("m", maschio).apply()
    }
    fun altezza(c: Context) = p(c).getFloat("h", 0f).toDouble()
    fun nascita(c: Context) = p(c).getString("n", "") ?: ""
    fun maschio(c: Context) = p(c).getBoolean("m", true)
    fun pronto(c: Context) = altezza(c) in 100.0..230.0 && try { LocalDate.parse(nascita(c)); true } catch (_: Throwable) { false }

    fun eta(c: Context, t: Long): Int {
        val n = LocalDate.parse(nascita(c))
        val d = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate()
        return java.time.Period.between(n, d).years
    }

    fun json(c: Context): JSONObject? =
        if (!pronto(c)) null
        else JSONObject().put("altezza", altezza(c)).put("nascita", nascita(c))
            .put("eta", eta(c, System.currentTimeMillis())).put("sesso", if (maschio(c)) "m" else "f")
}
