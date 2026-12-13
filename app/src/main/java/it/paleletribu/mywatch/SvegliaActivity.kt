package it.paleletribu.mywatch

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.core.content.ContextCompat

// Schermata che compare quando suona, anche a telefono bloccato
class SvegliaActivity : Activity() {
    companion object { const val CHIUDI = "it.paleletribu.mywatch.CHIUDI" }

    private val chiusura = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = finish()
    }

    override fun onCreate(stato: Bundle?) {
        super.onCreate(stato)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val pagina = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#10151C"))
            setPadding(60, 60, 60, 60)
        }
        fun testo(t: TextView, grandezza: Float) = t.apply {
            textSize = grandezza
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        fun tasto(nome: String, azione: String) = Button(this).apply {
            text = nome
            textSize = 22f
            setOnClickListener {
                startService(Intent(this@SvegliaActivity, SvegliaService::class.java).setAction(azione))
                finish()
            }
        }
        pagina.addView(testo(TextClock(this).apply { format24Hour = "HH:mm"; format12Hour = "HH:mm" }, 72f))
        pagina.addView(testo(TextView(this).apply { text = intent.getStringExtra("nome") }, 30f))
        val largo = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 200)
            .apply { topMargin = 60 }
        pagina.addView(tasto("Spegni", SvegliaService.SPEGNI), largo)
        pagina.addView(tasto("Rimanda 9 min", SvegliaService.RIMANDA), largo)
        setContentView(pagina)
        ContextCompat.registerReceiver(this, chiusura, IntentFilter(CHIUDI),
            ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onDestroy() {
        unregisterReceiver(chiusura)
        super.onDestroy()
    }
}
