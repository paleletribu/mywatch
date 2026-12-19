package it.paleletribu.mywatch

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.content.Intent

// App di MyWatch per l'orologio. All'apertura NON tocca la libreria di Wear OS:
// la usa solo quando si preme il pulsante, dentro un try/catch.
class Principale : Activity() {
    private lateinit var stato: TextView
    private lateinit var cerchio: Cerchio

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(40, 40, 40, 40)
        }
        stato = TextView(this).apply {
            setTextColor(Color.LTGRAY); textSize = 12f; gravity = Gravity.CENTER
            text = "MyWatch Mk 36 · avvio ok"
        }
        val tasto = Button(this).apply {
            text = "Trova telefono"
            setOnClickListener { invia() }
        }
        val prova = Button(this).apply {
            text = "Telefoni visti"
            setOnClickListener { vedi() }
        }
        cerchio = Cerchio(this).apply { visibility = android.view.View.GONE }
        val aggiorna = Button(this).apply {
            text = "Aggiorna app"
            setOnClickListener {
                try {
                    Aggiornamento.avvia(this@Principale, { p ->
                        cerchio.visibility = if (p == -2) android.view.View.GONE else android.view.View.VISIBLE
                        if (p != -2) cerchio.valore = p
                    }) { stato.text = it }
                }
                catch (e: Throwable) { stato.text = "Errore: ${e.javaClass.simpleName} ${e.message}" }
            }
        }
        val ferma = Button(this).apply {
            text = "Trovato! Ferma"
            setOnClickListener { try { Collegamento.manda(this@Principale, "/ferma", "") { stato.text = it } }
                catch (e: Throwable) { stato.text = "Errore: ${e.message}" } }
        }
        val sveglie = Button(this).apply {
            text = "Sveglie"
            setOnClickListener { try { startActivity(Intent(this@Principale, SveglieOrologio::class.java)) }
                catch (e: Throwable) { stato.text = "Errore: ${e.message}" } }
        }
        col.addView(tasto); col.addView(ferma); col.addView(sveglie); col.addView(prova); col.addView(aggiorna); col.addView(stato)
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(col) })
        // Barra di avanzamento sul bordo dell'orologio, sopra a tutto
        addContentView(cerchio, android.view.ViewGroup.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun invia() {
        stato.text = "Cerco il telefono…"
        try { Collegamento.invia(this) { stato.text = it } }
        catch (e: Throwable) { stato.text = "Errore: ${e.javaClass.simpleName} ${e.message}" }
    }

    private fun vedi() {
        try { Collegamento.vedi(this) { stato.text = it } }
        catch (e: Throwable) { stato.text = "Errore: ${e.javaClass.simpleName} ${e.message}" }
    }
}
