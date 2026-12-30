package it.paleletribu.mywatch

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Elenco delle cose che consumano batteria, con un tasto per spegnerle e riaccenderle.
// Usa le impostazioni protette di Android: serve il permesso WRITE_SECURE_SETTINGS (lo stesso del silenziatore).
// Oltre alle voci note, cerca nell'orologio le impostazioni 0/1 dello schermo sempre acceso e del gesto del polso,
// perché il nome cambia da modello a modello. Il SOS non viene toccato da qui.
object Consumo {
    class Voce(val tabella: String, val chiave: String, val nome: String, val acceso: String, val spento: String)

    private fun uri(t: String): Uri = when (t) {
        "global" -> Settings.Global.CONTENT_URI; "secure" -> Settings.Secure.CONTENT_URI; else -> Settings.System.CONTENT_URI
    }

    fun permesso(c: Context) = c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun leggi(c: Context, t: String, k: String): String? = try {
        when (t) {
            "global" -> Settings.Global.getString(c.contentResolver, k)
            "secure" -> Settings.Secure.getString(c.contentResolver, k)
            else -> Settings.System.getString(c.contentResolver, k)
        }
    } catch (_: Throwable) { null }

    fun scrivi(c: Context, t: String, k: String, v: String): Boolean = try {
        val ok = when (t) {
            "global" -> Settings.Global.putString(c.contentResolver, k, v)
            "secure" -> Settings.Secure.putString(c.contentResolver, k, v)
            else -> Settings.System.putString(c.contentResolver, k, v)
        }
        ok && leggi(c, t, k) == v
    } catch (_: Throwable) { false }

    private fun pr(c: Context) = c.getSharedPreferences("consumi", Context.MODE_PRIVATE)
    fun prima(c: Context, v: Voce): String? = pr(c).getString("prima_${v.tabella}_${v.chiave}", null)
    fun ricorda(c: Context, v: Voce, valore: String) {
        if (prima(c, v) == null) pr(c).edit().putString("prima_${v.tabella}_${v.chiave}", valore).apply()
    }
    fun dimentica(c: Context, v: Voce) { pr(c).edit().remove("prima_${v.tabella}_${v.chiave}").apply() }

    private val NOTE = listOf(
        Voce("global", "low_power", "Risparmio energetico", "1", "0"),
        Voce("secure", "location_mode", "Posizione (GPS)", "3", "0"),
    )
    private val PAROLE = listOf("ambient", "always_on", "aod", "doze_always", "tilt", "wrist", "raise", "lift_to", "wake_gesture")

    fun elenco(c: Context): List<Voce> {
        val r = ArrayList<Voce>()
        for (v in NOTE) if (leggi(c, v.tabella, v.chiave) != null) r.add(v)
        for (t in listOf("secure", "global", "system")) {
            try {
                c.contentResolver.query(uri(t), arrayOf("name", "value"), null, null, null)?.use { q ->
                    while (q.moveToNext()) {
                        val k = q.getString(0) ?: continue; val x = q.getString(1) ?: continue
                        val kl = k.lowercase()
                        if ((x == "0" || x == "1") && PAROLE.any { kl.contains(it) } && !kl.contains("emergency") && !kl.contains("sos") &&
                            r.none { it.chiave == k }) r.add(Voce(t, k, descrivi(kl, k), "1", "0"))
                    }
                }
            } catch (_: Throwable) { }
        }
        return r
    }

    private fun descrivi(kl: String, k: String) = when {
        kl.contains("always_on") || kl.contains("ambient") || kl.contains("aod") || kl.contains("doze_always") -> "Schermo sempre acceso"
        kl.contains("tilt") || kl.contains("wrist") || kl.contains("raise") || kl.contains("lift") -> "Si accende col polso"
        else -> k
    }
}

class Consumi : Activity() {
    private lateinit var info: TextView
    private lateinit var lista: LinearLayout
    private var scroll: ScrollView? = null

    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean =
        Rotella.scorri(e, scroll) || super.onGenericMotionEvent(e)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Stile.dp(c, 26), Stile.dp(c, 30), Stile.dp(c, 26), Stile.dp(c, 60))
        }
        col.addView(Stile.titolo(this, "Consumi"))
        info = Stile.nota(this, "")
        col.addView(info)
        lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(lista)
        col.addView(Stile.tasto(this, "Riaccendi come prima", true) { ripristina() })
        col.addView(Stile.nota(this, "Tocca una voce per spegnerla o riaccenderla. Posizione spenta: Trova telefono e le mappe non vedono dove sei."))
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(col); requestFocus() }
        setContentView(scroll)
    }

    override fun onResume() { super.onResume(); costruisci("") }

    private fun costruisci(msg: String) {
        lista.removeAllViews()
        if (!Consumo.permesso(this)) { info.text = "Manca il permesso: concedilo dal telefono come per il silenziatore."; return }
        val gruppi = Consumo.elenco(this).groupBy { it.nome }   // una sola riga per ogni cosa, anche se ha più impostazioni
        info.text = if (msg.isNotEmpty()) msg else if (gruppi.isEmpty()) "Non trovo impostazioni da cambiare su questo orologio." else ""
        info.visibility = if (info.text.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        for ((nome, vs) in gruppi) {
            val on = vs.any { v -> Consumo.leggi(this, v.tabella, v.chiave).let { it != null && it != v.spento } }
            lista.addView(Stile.tasto(this, (if (on) "● " else "○ ") + nome, false) { cambiaGruppo(nome, vs, on) })
        }
    }

    private fun cambiaGruppo(nome: String, vs: List<Consumo.Voce>, eraAcceso: Boolean) {
        var ok = true
        for (v in vs) {
            val att = Consumo.leggi(this, v.tabella, v.chiave) ?: continue
            val nuovo = if (eraAcceso) v.spento else (Consumo.prima(this, v)?.takeIf { it != v.spento } ?: v.acceso)
            if (eraAcceso) Consumo.ricorda(this, v, att)
            if (Consumo.scrivi(this, v.tabella, v.chiave, nuovo)) { if (!eraAcceso) Consumo.dimentica(this, v) } else ok = false
        }
        costruisci(if (ok) "$nome: ${if (eraAcceso) "spento" else "acceso"}" else "L'orologio non ha accettato: $nome")
    }

    private fun ripristina() {
        var n = 0
        for (v in Consumo.elenco(this)) {
            val p = Consumo.prima(this, v) ?: continue
            if (Consumo.scrivi(this, v.tabella, v.chiave, p)) { Consumo.dimentica(this, v); n++ }
        }
        costruisci(if (n > 0) "Riacceso $n voci" else "Niente da riaccendere")
    }
}
