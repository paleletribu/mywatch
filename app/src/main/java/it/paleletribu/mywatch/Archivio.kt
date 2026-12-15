package it.paleletribu.mywatch

import android.content.Context
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

// Legge l'archivio locale delle importazioni (Zepp, Huawei, ...) e lo riduce a
// dati giornalieri e a misure (peso, massa grassa) da unire a quelli di Health Connect.
object Archivio {
    private val soloData = Regex("""^(\d{4})-(\d{2})-(\d{2})""")
    private val italiana = Regex("""^(\d{1,2})[/.](\d{1,2})[/.](\d{4})""")

    // Porta la data di un registro a "AAAA-MM-GG", o null se non si capisce
    fun giorno(s: String): String? {
        soloData.find(s)?.let { return "${it.groupValues[1]}-${it.groupValues[2]}-${it.groupValues[3]}" }
        italiana.find(s)?.let {
            return "%s-%02d-%02d".format(it.groupValues[3], it.groupValues[2].toInt(), it.groupValues[1].toInt())
        }
        val n = s.trim().toDoubleOrNull() ?: return null
        val ms = when { n > 1e12 -> n.toLong(); n > 1e9 -> (n * 1000).toLong(); else -> return null }
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    }

    // data -> {passi, battito, sonnoMin} (solo i campi presenti)
    fun giorni(c: Context): Map<String, JSONObject> {
        val passi = mutableMapOf<String, Double>()
        val battito = mutableMapOf<String, MutableList<Double>>()
        val sonno = mutableMapOf<String, MutableMap<String, Double>>() // data -> fonte -> minuti
        val l = Importatori.leggiArchivio(c)
        for (i in 0 until l.length()) {
            val r = l.getJSONObject(i)
            val d = giorno(r.optString("data")) ?: continue
            if (r.has("passi")) passi[d] = maxOf(passi[d] ?: 0.0, r.getDouble("passi"))
            if (r.has("battito")) battito.getOrPut(d) { mutableListOf() } += r.getDouble("battito")
            if (r.has("sonnoMin")) {
                val m = sonno.getOrPut(d) { mutableMapOf() }
                val f = r.optString("fonte")
                m[f] = (m[f] ?: 0.0) + r.getDouble("sonnoMin")
            }
        }
        val esito = sortedMapOf<String, JSONObject>()
        fun voce(d: String) = esito.getOrPut(d) { JSONObject().put("data", d) }
        passi.forEach { (d, v) -> voce(d).put("passi", Math.round(v)) }
        battito.forEach { (d, v) -> voce(d).put("battito", Math.round(v.average() * 10) / 10.0) }
        sonno.forEach { (d, m) -> voce(d).put("sonnoMin", Math.round(m.values.maxOrNull() ?: 0.0)) }
        return esito
    }

    // Misure puntuali (peso in kg, massa grassa in %) nel formato di Health Connect
    fun misure(c: Context, tipo: String): List<JSONObject> {
        val l = Importatori.leggiArchivio(c)
        return (0 until l.length()).mapNotNull { i ->
            val r = l.getJSONObject(i)
            if (!r.has(tipo)) return@mapNotNull null
            val d = giorno(r.optString("data")) ?: return@mapNotNull null
            JSONObject().put("data", d).put("valore", Math.round(r.getDouble(tipo) * 10) / 10.0)
                .put("fonte", r.optString("fonte"))
        }
    }
}
