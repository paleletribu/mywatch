package it.paleletribu.mywatch

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.gms.wearable.Wearable

// App di MyWatch per l'orologio, tappa 1: un pulsante che dice al telefono
// di far partire il video "trova telefono". Parla con il telefono tramite il
// canale di Wear OS (Data Layer), senza passare dalle notifiche.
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
        val tasto = Button(this).apply {
            text = "Trova telefono"
            setOnClickListener { invia() }
        }
        stato = TextView(this).apply {
            setTextColor(Color.LTGRAY); textSize = 12f; gravity = Gravity.CENTER
            text = "MyWatch Mk 26"
        }
        col.addView(tasto)
        col.addView(stato)
        setContentView(col)
        mostraCollegamento()
    }

    // All'apertura mostra quanti telefoni vede il canale di Wear OS
    private fun mostraCollegamento() {
        Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { n ->
                stato.text = "Mk 26 · telefoni collegati: ${n.size}" +
                    n.joinToString("") { "\n" + it.displayName }
            }
            .addOnFailureListener { stato.text = "Mk 26 · canale Wear OS non disponibile: ${it.message}" }
    }

    private fun invia() {
        stato.text = "Cerco il telefono…"
        Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { nodi ->
                if (nodi.isEmpty()) { stato.text = "Telefono non collegato"; return@addOnSuccessListener }
                var inviati = 0
                for (n in nodi) {
                    Wearable.getMessageClient(this).sendMessage(n.id, "/trova", ByteArray(0))
                        .addOnSuccessListener { inviati++; stato.text = "Inviato a $inviati telefono/i" }
                        .addOnFailureListener { stato.text = "Errore: ${it.message}" }
                }
            }
            .addOnFailureListener { stato.text = "Errore: ${it.message}" }
    }
}
