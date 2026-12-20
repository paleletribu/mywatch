package it.paleletribu.mywatch

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject

// Ultima pesata e grafico delle ultime, chieste al telefono.
class PesoOrologio : Activity(), MessageClient.OnMessageReceivedListener {
    private lateinit var kg: TextView
    private lateinit var sotto: TextView
    private lateinit var stato: TextView
    private lateinit var grafico: Grafico
    private var scroll: ScrollView? = null
    private var risposto = false

    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean =
        Rotella.scorri(e, scroll) || super.onGenericMotionEvent(e)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Stile.dp(c, 22), Stile.dp(c, 40), Stile.dp(c, 22), Stile.dp(c, 56))
        }
        kg = TextView(this).apply {
            text = "—"; textSize = 40f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        sotto = Stile.nota(this, "")
        stato = Stile.nota(this, "Chiedo al telefono…")
        grafico = Grafico(this).apply { layoutParams = LinearLayout.LayoutParams(-1, Stile.dp(c, 110)) }
        col.addView(Stile.titolo(this, "Peso"))
        col.addView(kg); col.addView(sotto); col.addView(grafico); col.addView(stato)
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(col); requestFocus() }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        risposto = false
        try {
            Wearable.getMessageClient(this).addListener(this)
            Collegamento.manda(this, "/peso", "") { if (it != "Inviato") stato.text = it }
            Handler(Looper.getMainLooper()).postDelayed({
                if (!risposto) stato.text = "Il telefono non risponde. Aggiorna WatchP sul telefono e controlla il collegamento."
            }, 8000)
        } catch (e: Throwable) { stato.text = "Errore: ${e.message}" }
    }

    override fun onPause() {
        try { Wearable.getMessageClient(this).removeListener(this) } catch (_: Throwable) { }
        super.onPause()
    }

    override fun onMessageReceived(e: MessageEvent) {
        if (e.path != "/peso_ris") return
        val testo = String(e.data)
        runOnUiThread {
            risposto = true
            try {
                val a = JSONObject(testo).getJSONArray("serie")
                if (a.length() == 0) { stato.text = "Nessuna pesata trovata."; return@runOnUiThread }
                val v = (0 until a.length()).map { a.getJSONObject(it).getDouble("k") }
                val u = a.getJSONObject(a.length() - 1)
                kg.text = "%.1f kg".format(v.last())
                val diff = if (v.size > 1) v.last() - v[v.size - 2] else null
                sotto.text = u.getString("d").let { it.substring(8) + "/" + it.substring(5, 7) } +
                    (if (diff != null) "  " + (if (diff <= 0) "▼ " else "▲ ") + "%.1f kg".format(Math.abs(diff)) else "")
                grafico.valori = v
                stato.text = "Ultime ${v.size} pesate"
            } catch (x: Throwable) { stato.text = "Errore: ${x.message}" }
        }
    }
}
