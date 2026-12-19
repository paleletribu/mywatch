package it.paleletribu.mywatch

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray
import org.json.JSONObject

// Elenco delle sveglie di WatchP: tocca una sveglia per accenderla o spegnerla.
class SveglieOrologio : Activity(), MessageClient.OnMessageReceivedListener {
    private lateinit var lista: LinearLayout
    private lateinit var stato: TextView
    private var risposto = false
    private var scroll: ScrollView? = null

    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean =
        Rotella.scorri(e, scroll) || super.onGenericMotionEvent(e)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        lista = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Stile.dp(c, 22), Stile.dp(c, 40), Stile.dp(c, 22), Stile.dp(c, 56))
        }
        stato = Stile.nota(this, "Cerco le sveglie…")
        lista.addView(Stile.titolo(this, "Sveglie"))
        lista.addView(stato)
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(lista); requestFocus() }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        risposto = false
        try {
            Wearable.getMessageClient(this).addListener(this)
            Collegamento.manda(this, "/sveglie", "") { if (it != "Inviato") stato.text = it }
            Handler(Looper.getMainLooper()).postDelayed({
                if (!risposto) stato.text = "Il telefono non risponde. Aggiorna WatchP sul telefono all'ultima versione e controlla che sia collegato."
            }, 6000)
        } catch (e: Throwable) { stato.text = "Errore: ${e.message}" }
    }

    override fun onPause() {
        try { Wearable.getMessageClient(this).removeListener(this) } catch (_: Throwable) { }
        super.onPause()
    }

    override fun onMessageReceived(e: MessageEvent) {
        if (e.path != "/sveglie_ris") return
        val testo = String(e.data)
        runOnUiThread {
            risposto = true
            try { mostra(testo) } catch (x: Throwable) { stato.text = "Errore: ${x.message}" }
        }
    }

    private fun mostra(testo: String) {
        val c = this
        lista.removeAllViews()
        lista.addView(Stile.titolo(this, "Sveglie"))
        val radice = if (testo.trim().startsWith("[")) JSONObject().put("sveglie", JSONArray(testo)) else JSONObject(testo)
        val a = radice.getJSONArray("sveglie")
        val sistema = radice.optString("sistema", "")
        if (a.length() == 0) lista.addView(Stile.nota(this, "Nessuna sveglia creata in WatchP."))
        for (i in 0 until a.length()) {
            val s = a.getJSONObject(i)
            val acc = s.getBoolean("attiva")
            val carta = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(Stile.dp(c, 8), Stile.dp(c, 8), Stile.dp(c, 8), Stile.dp(c, 8))
                background = GradientDrawable().apply {
                    cornerRadius = Stile.dp(c, 22).toFloat()
                    setColor(if (acc) Color.parseColor("#12332C") else Stile.CARTA)
                    setStroke(Stile.dp(c, 1), if (acc) Stile.VERDE else Color.parseColor("#33FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, Stile.dp(c, 4), 0, Stile.dp(c, 4)) }
                setOnClickListener {
                    Collegamento.manda(c, "/sveglia_attiva",
                        s.getInt("id").toString() + ":" + (if (acc) "0" else "1")) { }
                }
            }
            carta.addView(TextView(this).apply {
                text = "%02d:%02d".format(s.getInt("ora"), s.getInt("minuto"))
                textSize = 26f; setTextColor(if (acc) Color.WHITE else Stile.GRIGIO)
                typeface = android.graphics.Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            })
            val nome = s.optString("nome")
            carta.addView(TextView(this).apply {
                text = (if (nome.isBlank()) "" else nome + " · ") + (if (acc) "accesa" else "spenta")
                textSize = 12f; setTextColor(if (acc) Stile.VERDE else Stile.GRIGIO); gravity = Gravity.CENTER
            })
            lista.addView(carta)
        }
        if (sistema.isNotBlank())
            lista.addView(Stile.nota(this, "Prossima sveglia dell'app Orologio: $sistema"))
        lista.addView(Stile.nota(this, "Tocca una sveglia per accenderla o spegnerla."))
    }
}
