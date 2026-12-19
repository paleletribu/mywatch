package it.paleletribu.mywatch

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray

// Elenco delle sveglie di MyWatch: tocca una sveglia per accenderla o spegnerla.
class SveglieOrologio : Activity(), MessageClient.OnMessageReceivedListener {
    private lateinit var lista: LinearLayout
    private lateinit var stato: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        lista = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(30, 40, 30, 60)
        }
        stato = TextView(this).apply { setTextColor(Color.LTGRAY); textSize = 12f; text = "Cerco le sveglie…" }
        lista.addView(stato)
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(lista) })
    }

    override fun onResume() {
        super.onResume()
        try {
            Wearable.getMessageClient(this).addListener(this)
            Collegamento.manda(this, "/sveglie", "") { if (it != "Inviato") stato.text = it }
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
            try {
                lista.removeAllViews()
                val a = JSONArray(testo)
                if (a.length() == 0) { lista.addView(TextView(this).apply { text = "Nessuna sveglia"; setTextColor(Color.LTGRAY) }) }
                for (i in 0 until a.length()) {
                    val s = a.getJSONObject(i)
                    val acc = s.getBoolean("attiva")
                    lista.addView(Button(this).apply {
                        text = "%02d:%02d %s\n%s".format(s.getInt("ora"), s.getInt("minuto"),
                            s.optString("nome"), if (acc) "ACCESA" else "spenta")
                        setOnClickListener {
                            Collegamento.manda(context, "/sveglia_attiva",
                                s.getInt("id").toString() + ":" + (if (acc) "0" else "1")) { }
                        }
                    })
                }
            } catch (x: Throwable) { stato.text = "Errore: ${x.message}" }
        }
    }
}
