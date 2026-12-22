package it.paleletribu.mywatch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Riceve i comandi dall'app WatchP installata sull'orologio.
class DaOrologio : WearableListenerService() {
    override fun onMessageReceived(e: MessageEvent) {
        try {
            when (e.path) {
                "/trova" -> trova()
                "/ferma" -> ferma()
                "/sveglie" -> rispondiSveglie(e.sourceNodeId)
                "/salute" -> {
                    val j = JSONObject(String(e.data))
                    OrologioDati.salva(this, j.getLong("t"), j.getLong("passi"), j.optInt("bpm", 0))
                }
                "/peso" -> rispondiPeso(e.sourceNodeId)
                "/gioco" -> Wearable.getMessageClient(this).sendMessage(e.sourceNodeId, "/gioco_ris",
                    JSONObject().put("gioco", Partite.gioco(this)).toString().toByteArray())
                "/menu" -> Wearable.getMessageClient(this).sendMessage(e.sourceNodeId, "/menu_ris",
                    MenuOrologio.json(this).toString().toByteArray())
                "/partita" -> { Partite.aggiungi(this, JSONObject(String(e.data))); Partite.inviaCoda(this) }
                "/sveglia_attiva" -> {
                    val v = String(e.data).split(":")
                    Sveglie.trova(this, v[0].toInt())?.let {
                        Sveglie.salva(this, it.put("attiva", v.getOrNull(1) == "1"))
                    }
                    rispondiSveglie(e.sourceNodeId)
                }
            }
        } catch (_: Throwable) { }
    }

    private fun rispondiSveglie(nodo: String) {
        val a = JSONArray()
        for (s in Sveglie.lista(this)) a.put(JSONObject()
            .put("id", s.getInt("id")).put("nome", s.optString("nome"))
            .put("ora", s.getInt("ora")).put("minuto", s.getInt("minuto"))
            .put("attiva", s.optBoolean("attiva", true)))
        val sis = try { Sveglie.prossimaSistema(this) } catch (_: Throwable) { null }
        val risposta = JSONObject().put("sveglie", a)
            .put("sistema", if (sis == null) "" else "%02d:%02d".format(sis.getInt("ora"), sis.getInt("minuto")))
        Wearable.getMessageClient(this).sendMessage(nodo, "/sveglie_ris", risposta.toString().toByteArray())
    }

    // Ultime pesate (da Health Connect, bilancia e importazioni) per il grafico dell'orologio
    private fun rispondiPeso(nodo: String) {
        var voci = listOf<JSONObject>()
        val corpo = JSONObject()
        try {
            val j = JSONObject(kotlinx.coroutines.runBlocking { Salute(this@DaOrologio).leggi() })
            val cj = j.optJSONObject("corpo")
            for (k in listOf("grasso", "acquaPerc", "muscoliKg", "ossaKg", "viscerale", "metabolismo", "etaCorpo", "bmi", "proteinePerc")) {
                val arr = if (k == "grasso") j.optJSONArray("grasso") else cj?.optJSONArray(k)
                if (arr != null && arr.length() > 0) {
                    val u = arr.getJSONObject(arr.length() - 1)
                    corpo.put(k, u.getDouble("valore")).put(k + "_d", u.getString("data"))
                }
            }
            val a = j.optJSONArray("pesi")
            if (a != null) voci = (0 until a.length()).map { a.getJSONObject(it) }
        } catch (_: Throwable) { }
        if (voci.isEmpty()) voci = (Bilancia.voci(this) + Archivio.misure(this, "peso"))
            .sortedBy { it.getString("data") }
        val ultime = voci.takeLast(30)
        val serie = JSONArray()
        for (v in ultime) serie.put(JSONObject().put("d", v.getString("data")).put("k", v.getDouble("valore")))
        Wearable.getMessageClient(this).sendMessage(nodo, "/peso_ris",
            JSONObject().put("serie", serie).put("corpo", corpo).toString().toByteArray())
    }

    private fun ferma() {
        TrovaTelefonoActivity.corrente?.let { a -> a.runOnUiThread { a.finish() } }
        getSystemService(NotificationManager::class.java).cancel(1001)
    }

    private fun trova() {
        val quando = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ITALIAN).format(Date())
        TrovaTelefono.registra(this, "$quando — comando dall'app dell'orologio")
        val intento = Intent(this, TrovaTelefonoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try { startActivity(intento) } catch (_: Exception) { }
        val gestore = getSystemService(NotificationManager::class.java)
        gestore.createNotificationChannel(
            NotificationChannel("trova_telefono", "Trova telefono", NotificationManager.IMPORTANCE_HIGH))
        val schermo = PendingIntent.getActivity(this, 1001, intento,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        gestore.notify(1001, NotificationCompat.Builder(this, "trova_telefono")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Telefono cercato dall'orologio")
            .setContentText("Tocca per fermare il video")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(schermo, true)
            .setAutoCancel(true).build())
    }
}
