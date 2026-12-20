package it.paleletribu.mywatch

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// App di WatchP per l'orologio. All'apertura NON tocca la libreria di Wear OS:
// la usa solo quando si preme un pulsante, dentro un try/catch.
class Principale : Activity() {
    private lateinit var stato: TextView
    private lateinit var cerchio: Cerchio
    private var scroll: ScrollView? = null
    private lateinit var tastoTrova: android.widget.Button
    private var cercando = false
    private val ritardo = android.os.Handler(android.os.Looper.getMainLooper())
    private val scaduto = Runnable { mostraTrova(false) }

    // Il pulsante è uno solo: «Trova telefono» diventa «Ferma» e viceversa
    private fun mostraTrova(attivo: Boolean) {
        cercando = attivo
        ritardo.removeCallbacks(scaduto)
        if (attivo) {
            Stile.colora(this, tastoTrova, "Ferma", Color.parseColor("#FF4D4D"), true)
            ritardo.postDelayed(scaduto, 2 * 60 * 1000L)   // se il telefono si ferma da solo
        } else Stile.colora(this, tastoTrova, "Trova telefono", Stile.VERDE, true)
    }

    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean =
        Rotella.scorri(e, scroll) || super.onGenericMotionEvent(e)

    private fun sicuro(blocco: () -> Unit) {
        try { blocco() } catch (e: Throwable) { stato.text = "Errore: ${e.javaClass.simpleName} ${e.message}" }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.BLACK)
            setPadding(Stile.dp(c, 22), Stile.dp(c, 40), Stile.dp(c, 22), Stile.dp(c, 56))
        }
        stato = Stile.nota(this, "Mk 46")
        cerchio = Cerchio(this).apply { visibility = View.GONE }

        col.addView(Stile.titolo(this, "WatchP"))
        tastoTrova = Stile.tasto(this, "Trova telefono", primario = true) {
            sicuro {
                if (!cercando) {
                    stato.text = "Cerco il telefono…"
                    Collegamento.invia(c) { stato.text = it }
                    mostraTrova(true)
                } else {
                    Collegamento.manda(c, "/ferma", "") { stato.text = "Fermato" }
                    mostraTrova(false)
                }
            }
        }
        col.addView(tastoTrova)
        col.addView(Stile.tasto(this, "Sveglie") {
            sicuro { startActivity(Intent(c, SveglieOrologio::class.java)) }
        })
        col.addView(Stile.tasto(this, "Telefoni visti") {
            sicuro { Collegamento.vedi(c) { stato.text = it } }
        })
        col.addView(Stile.tasto(this, "Chiudi app in background") {
            sicuro { stato.text = "Chiudo…"; Pulizia.chiudi(c) { stato.text = it } }
        })
        col.addView(Stile.tasto(this, "Risparmio batteria") {
            sicuro { Pulizia.risparmio(c) { stato.text = it } }
        })
        col.addView(Stile.tasto(this, "Aggiorna app") {
            sicuro { Aggiornamento.avvia(c) }
        })
        col.addView(stato)
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(col); requestFocus() }
        setContentView(scroll)
        // Barra di avanzamento sul bordo dell'orologio, sopra a tutto
        addContentView(cerchio, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    // Rimette in vista lo stato dell'aggiornamento, anche se lo schermo si era spento
    override fun onResume() {
        super.onResume()
        Aggiornamento.progresso = { p ->
            cerchio.visibility = if (p == -2) View.GONE else View.VISIBLE
            if (p != -2) cerchio.valore = p
        }
        Aggiornamento.messaggio = { stato.text = it }
        val p = Aggiornamento.ultimoP
        if (Aggiornamento.inCorso && p != -2) { cerchio.visibility = View.VISIBLE; cerchio.valore = p }
        if (Aggiornamento.ultimoMsg.isNotEmpty()) stato.text = Aggiornamento.ultimoMsg
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 5)
        } catch (_: Throwable) { }
    }

    override fun onPause() {
        Aggiornamento.progresso = null; Aggiornamento.messaggio = null
        super.onPause()
    }
}
