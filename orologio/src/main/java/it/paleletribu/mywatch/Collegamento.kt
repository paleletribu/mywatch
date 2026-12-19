package it.paleletribu.mywatch

import android.content.Context
import com.google.android.gms.wearable.Wearable

object Collegamento {
    fun vedi(c: Context, esito: (String) -> Unit) {
        Wearable.getNodeClient(c).connectedNodes
            .addOnSuccessListener { n ->
                esito("Telefoni collegati: ${n.size}" + n.joinToString("") { "\n" + it.displayName })
            }
            .addOnFailureListener { esito("Canale Wear OS non disponibile: ${it.message}") }
    }

    fun invia(c: Context, esito: (String) -> Unit) {
        Wearable.getNodeClient(c).connectedNodes
            .addOnSuccessListener { nodi ->
                if (nodi.isEmpty()) { esito("Telefono non collegato"); return@addOnSuccessListener }
                for (n in nodi) {
                    Wearable.getMessageClient(c).sendMessage(n.id, "/trova", ByteArray(0))
                        .addOnSuccessListener { esito("Inviato a ${n.displayName}") }
                        .addOnFailureListener { esito("Errore: ${it.message}") }
                }
            }
            .addOnFailureListener { esito("Errore: ${it.message}") }
    }

    // Manda un messaggio a tutti i telefoni collegati
    fun manda(c: Context, percorso: String, dati: String, esito: (String) -> Unit) {
        Wearable.getNodeClient(c).connectedNodes
            .addOnSuccessListener { nodi ->
                if (nodi.isEmpty()) { esito("Telefono non collegato"); return@addOnSuccessListener }
                for (n in nodi) Wearable.getMessageClient(c).sendMessage(n.id, percorso, dati.toByteArray())
                    .addOnSuccessListener { esito("Inviato") }
                    .addOnFailureListener { esito("Errore: ${it.message}") }
            }
            .addOnFailureListener { esito("Errore: ${it.message}") }
    }
}
