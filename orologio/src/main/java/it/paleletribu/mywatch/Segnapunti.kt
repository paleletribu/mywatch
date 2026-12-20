package it.paleletribu.mywatch

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject

// Segnapunti per quattro squadre: tocchi le squadre nell'ordine di arrivo e prendono i punti
// del 1°, 2°, 3°, 4° posto (scelti qui). Il gioco si sceglie in Giocatorio sul telefono.
class Segnapunti : Activity(), MessageClient.OnMessageReceivedListener {
    private val squadre = listOf("Gialla", "Blu", "Rossa", "Verde")
    private val colori = listOf("#D9A62B", "#2E6F8E", "#B23A3A", "#3E7C6B").map { Color.parseColor(it) }
    private var punti = intArrayOf(10, 7, 5, 3)
    private val ordine = mutableListOf<Int>()          // indici delle squadre, dal 1° in giù
    private var gioco = ""
    private lateinit var stato: TextView
    private lateinit var titoloGioco: TextView
    private val valori = arrayOfNulls<TextView>(4)
    private val bottoni = arrayOfNulls<Button>(4)
    private var salva: Button? = null
    private var scroll: ScrollView? = null

    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean =
        Rotella.scorri(e, scroll) || super.onGenericMotionEvent(e)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        try {
            getSharedPreferences("watchp", MODE_PRIVATE).getString("punti", null)?.split(",")
                ?.map { it.trim().toInt() }?.takeIf { it.size == 4 }?.let { punti = it.toIntArray() }
        } catch (_: Throwable) { }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Stile.dp(c, 18), Stile.dp(c, 40), Stile.dp(c, 18), Stile.dp(c, 56))
        }
        col.addView(Stile.titolo(this, "Segnapunti"))
        titoloGioco = Stile.nota(this, "Chiedo il gioco al telefono…")
        col.addView(titoloGioco)
        col.addView(Stile.nota(this, "Punti per posto"))
        for (i in 0..3) {
            val riga = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            val meno = piccolo("−") { cambia(i, -1) }
            val v = TextView(this).apply {
                setTextColor(Color.WHITE); textSize = 16f; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(Stile.dp(c, 96), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            valori[i] = v
            val piu = piccolo("+") { cambia(i, +1) }
            riga.addView(meno); riga.addView(v); riga.addView(piu)
            col.addView(riga)
        }
        col.addView(Stile.nota(this, "Tocca le squadre nell'ordine di arrivo"))
        for (i in 0..3) {
            val bt = Stile.tasto(this, squadre[i]) { tocca(i) }
            bottoni[i] = bt
            col.addView(bt)
        }
        col.addView(Stile.tasto(this, "Annulla l'ultima") { annulla() })
        salva = Stile.tasto(this, "Salva sul telefono", true) { invia() }
        col.addView(salva)
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(col); requestFocus() }
        setContentView(scroll)
        stato = Stile.banner(this)
        aggiorna()
    }

    private fun piccolo(t: String, az: () -> Unit): Button = Stile.tasto(this, t, false, az).apply {
        textSize = 18f
        layoutParams = LinearLayout.LayoutParams(Stile.dp(this@Segnapunti, 52), Stile.dp(this@Segnapunti, 40))
            .apply { setMargins(4, 2, 4, 2) }
    }

    private fun cambia(i: Int, d: Int) {
        punti[i] = (punti[i] + d).coerceIn(0, 999)
        getSharedPreferences("watchp", MODE_PRIVATE).edit().putString("punti", punti.joinToString(",")).apply()
        aggiorna()
    }

    private fun tocca(s: Int) {
        if (s in ordine) { stato.text = squadre[s] + " ha già il suo posto"; return }
        ordine.add(s); aggiorna()
    }

    private fun annulla() { if (ordine.isNotEmpty()) { ordine.removeAt(ordine.size - 1); aggiorna() } }

    private fun aggiorna() {
        for (i in 0..3) valori[i]?.text = "${i + 1}°  ${punti[i]}"
        for (s in 0..3) {
            val pos = ordine.indexOf(s)
            Stile.colora(this, bottoni[s]!!,
                if (pos < 0) squadre[s] else "${pos + 1}° ${squadre[s]}  +${punti[pos]}",
                if (pos < 0) Stile.CARTA else colori[s], false)
            if (pos < 0) bottoni[s]!!.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = Stile.dp(this@Segnapunti, 26).toFloat()
                setColor(Stile.CARTA); setStroke(Stile.dp(this@Segnapunti, 3), colori[s])
            }
        }
        salva?.isEnabled = ordine.isNotEmpty()
        salva?.alpha = if (ordine.isNotEmpty()) 1f else 0.4f
    }

    private fun invia() {
        if (ordine.isEmpty()) return
        val p = JSONObject()
        for (s in 0..3) { val pos = ordine.indexOf(s); p.put(squadre[s], if (pos < 0) 0 else punti[pos]) }
        val m = JSONObject().put("game", if (gioco.isEmpty()) "Partita" else gioco)
            .put("points", p).put("ts", System.currentTimeMillis())
        stato.text = "Mando i punti…"
        try {
            Collegamento.manda(this, "/partita", m.toString()) { r ->
                runOnUiThread {
                    if (r == "Inviato") { ordine.clear(); aggiorna(); stato.text = "Punti salvati sul telefono" }
                    else stato.text = r
                }
            }
        } catch (e: Throwable) { stato.text = "Errore: ${e.message}" }
    }

    override fun onResume() {
        super.onResume()
        try {
            Wearable.getMessageClient(this).addListener(this)
            Collegamento.manda(this, "/gioco", "") { if (it != "Inviato") runOnUiThread { stato.text = it } }
        } catch (e: Throwable) { stato.text = "Errore: ${e.message}" }
    }

    override fun onPause() {
        try { Wearable.getMessageClient(this).removeListener(this) } catch (_: Throwable) { }
        super.onPause()
    }

    override fun onMessageReceived(e: MessageEvent) {
        if (e.path != "/gioco_ris") return
        val t = try { JSONObject(String(e.data)).optString("gioco") } catch (_: Throwable) { "" }
        runOnUiThread {
            gioco = t
            titoloGioco.text = if (t.isEmpty()) "Nessun gioco scelto: sceglilo in Giocatorio sul telefono" else t
        }
    }
}
