package it.paleletribu.mywatch

import android.app.Activity
import android.content.Context
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject

// Quali voci mostrare nel menu dell'orologio e in che ordine: si sceglie sul telefono.
object MenuConfig {
    private fun pref(c: Context) = c.getSharedPreferences("watchp", Context.MODE_PRIVATE)

    fun ordine(c: Context): List<String> = try {
        val a = JSONObject(pref(c).getString("menu", "{}")!!).optJSONArray("ordine")
        if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    } catch (_: Throwable) { emptyList() }

    fun nascosti(c: Context): Set<String> = try {
        val a = JSONObject(pref(c).getString("menu", "{}")!!).optJSONArray("nascosti")
        if (a == null) emptySet() else (0 until a.length()).map { a.getString(it) }.toSet()
    } catch (_: Throwable) { emptySet() }

    // Chiede la scelta al telefono; quando arriva la salva e chiama «nuovo». Ritorna l'ascoltatore da togliere.
    fun chiedi(a: Activity, nuovo: () -> Unit): Any? = try {
        val l = MessageClient.OnMessageReceivedListener { e: MessageEvent ->
            if (e.path == "/menu_ris") {
                val t = String(e.data)
                if (t != pref(a).getString("menu", "")) {
                    pref(a).edit().putString("menu", t).apply()
                    a.runOnUiThread(nuovo)
                }
            }
        }
        Wearable.getMessageClient(a).addListener(l)
        Collegamento.manda(a, "/menu", "") { }
        l
    } catch (_: Throwable) { null }

    fun togli(a: Activity, l: Any?) {
        try { if (l != null) Wearable.getMessageClient(a).removeListener(l as MessageClient.OnMessageReceivedListener) } catch (_: Throwable) { }
    }
}
