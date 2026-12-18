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

    private fun salvaErrore(t: Throwable) {
        try {
            getSharedPreferences("err", MODE_PRIVATE).edit()
                .putString("ultimo", android.util.Log.getStackTraceString(t).take(1500)).apply()
        } catch (_: Throwable) { }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val vecchio = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e -> salvaErrore(e); vecchio?.uncaughtException(th, e) }
        try { costruisci() } catch (e: Throwable) {
            salvaErrore(e)
            setContentView(TextView(this).apply { textSize = 11f; text = "Errore all'avvio:\n" + android.util.Log.getStackTraceString(e).take(900) })
        }
    }

    private fun costruisci() {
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
            text = "MyWatch Mk 28"
        }
        val prec = getSharedPreferences("err", MODE_PRIVATE).getString("ultimo", null)
        if (prec != null) stato.text = "Errore precedente:\n" + prec.take(700)
        col.addView(tasto)
        col.addView(stato)
        setContentView(col)
        if (prec == null) mostraCollegamento()
    }

    // All'apertura mostra quanti telefoni vede il canale di Wear OS
    private fun mostraCollegamento() { try {
        Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { n ->
                stato.text = "Mk 28 · telefoni collegati: ${n.size}" +
                    n.joinToString("") { "\n" + it.displayName }
            }
            .addOnFailureListener { stato.text = "Mk 28 · canale Wear OS non disponibile: ${it.message}" }
    } catch (e: Throwable) { stato.text = "Mk 28 · errore: ${e.javaClass.simpleName} ${e.message}" } }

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
