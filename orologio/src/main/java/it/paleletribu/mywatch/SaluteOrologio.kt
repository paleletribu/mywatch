package it.paleletribu.mywatch

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject

// Legge passi e battito dell'orologio e li manda al telefono.
class SaluteOrologio : Activity(), SensorEventListener {
    private lateinit var stato: TextView
    private lateinit var passiTv: TextView
    private lateinit var bpmTv: TextView
    private var scroll: ScrollView? = null
    private var passi = -1L
    private var bpm = 0
    private var inviato = false
    private val ritardo = Handler(Looper.getMainLooper())
    private val scaduto = Runnable { invia() }

    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean =
        Rotella.scorri(e, scroll) || super.onGenericMotionEvent(e)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Stile.dp(c, 22), Stile.dp(c, 40), Stile.dp(c, 22), Stile.dp(c, 56))
        }
        fun grande(t: String) = TextView(this).apply {
            text = t; textSize = 30f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        passiTv = grande("👣 —"); bpmTv = grande("❤ —")
        stato = Stile.nota(this, "Leggo i sensori…")
        col.addView(Stile.titolo(this, "Passi e battito"))
        col.addView(passiTv); col.addView(bpmTv); col.addView(stato)
        col.addView(Stile.tasto(this, "Leggi e invia", primario = true) { avvia() })
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(col); requestFocus() }
        setContentView(scroll)
    }

    private val permessi = arrayOf(Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.BODY_SENSORS)

    override fun onResume() { super.onResume(); avvia() }
    override fun onPause() { fermaSensori(); super.onPause() }

    private fun avvia() {
        val mancanti = permessi.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (mancanti.isNotEmpty()) {
            stato.text = "Serve il permesso per passi e battito: accettalo."
            requestPermissions(mancanti.toTypedArray(), 7); return
        }
        inviato = false; passi = -1; bpm = 0
        val sm = getSystemService(SensorManager::class.java)
        val ps = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val hr = sm.getDefaultSensor(Sensor.TYPE_HEART_RATE)
        if (ps == null && hr == null) { stato.text = "Questo orologio non ha i sensori."; return }
        ps?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        hr?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        stato.text = "Leggo… tieni fermo l'orologio al polso."
        ritardo.removeCallbacks(scaduto); ritardo.postDelayed(scaduto, 25_000)
    }

    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) {
        if (g.isNotEmpty() && g.all { it == PackageManager.PERMISSION_GRANTED }) avvia()
        else stato.text = "Permesso negato: senza non posso leggere i sensori."
    }

    private fun fermaSensori() {
        ritardo.removeCallbacks(scaduto)
        try { getSystemService(SensorManager::class.java).unregisterListener(this) } catch (_: Throwable) { }
    }

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> { passi = e.values[0].toLong(); passiTv.text = "👣 $passi" }
            Sensor.TYPE_HEART_RATE -> if (e.values[0] > 0) { bpm = e.values[0].toInt(); bpmTv.text = "❤ $bpm" }
        }
        if (passi >= 0 && bpm > 0) invia()
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) { }

    private fun invia() {
        if (inviato) return
        fermaSensori()
        if (passi < 0 && bpm == 0) { stato.text = "Nessuna lettura. Riprova."; return }
        inviato = true
        val j = JSONObject().put("t", System.currentTimeMillis()).put("passi", maxOf(passi, 0)).put("bpm", bpm)
        try {
            Collegamento.manda(this, "/salute", j.toString()) {
                stato.text = if (it == "Inviato") "Inviato al telefono." else it
            }
        } catch (e: Throwable) { stato.text = "Errore: ${e.message}" }
    }
}
