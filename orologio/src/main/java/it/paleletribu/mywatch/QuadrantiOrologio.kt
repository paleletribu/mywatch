package it.paleletribu.mywatch

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView

// Sezione quadranti: apre il negozio dell'orologio e spiega come cambiare quadrante.
class QuadrantiOrologio : Activity() {
    private lateinit var info: android.widget.TextView
    private var scroll: ScrollView? = null

    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean =
        Rotella.scorri(e, scroll) || super.onGenericMotionEvent(e)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Stile.dp(c, 22), Stile.dp(c, 40), Stile.dp(c, 22), Stile.dp(c, 56))
        }
        info = Stile.nota(this, "Per cambiare quadrante: tieni premuto sul quadrante attuale e scorri.")
        col.addView(Stile.titolo(this, "Quadranti"))
        col.addView(info)
        col.addView(Stile.tasto(this, "Installa quadrante WatchP 1", primario = true) {
            Aggiornamento.messaggio = { info.text = it }
            Aggiornamento.avvia(c, "WatchPQuadrante1.apk",
                "Fatto. Tieni premuto sul quadrante attuale, scorri e scegli WatchP 1.")
        })
        col.addView(Stile.tasto(this, "Installa quadrante WatchP 2", primario = true) {
            Aggiornamento.messaggio = { info.text = it }
            Aggiornamento.avvia(c, "WatchPQuadrante2.apk",
                "Fatto. Tieni premuto sul quadrante attuale, scorri e scegli WatchP 2.")
        })
        col.addView(Stile.tasto(this, "Cerca nuovi quadranti") {
            try {
                startActivity(Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://search?q=watch%20face&c=apps")).setPackage("com.android.vending"))
            } catch (e: Throwable) { info.text = "Negozio non disponibile su questo orologio." }
        })
        col.addView(Stile.nota(this,
            "I quadranti nuovi si installano dal negozio. Creare quadranti propri da WatchP non è ancora possibile."))
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(col); requestFocus() }
        setContentView(scroll)
    }
}
