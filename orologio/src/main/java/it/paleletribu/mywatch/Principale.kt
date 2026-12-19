package it.paleletribu.mywatch

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

// App di MyWatch per l'orologio. All'apertura NON tocca la libreria di Wear OS:
// la usa solo quando si preme il pulsante, dentro un try/catch.
class Principale : Activity() {
    private lateinit var stato: TextView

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
            text = "MyWatch Mk 32 · avvio ok"
        }
        val tasto = Button(this).apply {
            text = "Trova telefono"
            setOnClickListener { invia() }
        }
        val prova = Button(this).apply {
            text = "Telefoni visti"
            setOnClickListener { vedi() }
        }
        val aggiorna = Button(this).apply {
            text = "Aggiorna app"
            setOnClickListener {
                try { Aggiornamento.avvia(this@Principale) { stato.text = it } }
                catch (e: Throwable) { stato.text = "Errore: ${e.javaClass.simpleName} ${e.message}" }
            }
        }
        col.addView(tasto); col.addView(prova); col.addView(aggiorna); col.addView(stato)
        setContentView(col)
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
