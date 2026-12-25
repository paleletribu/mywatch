package it.paleletribu.mywatch

import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Silenzia l'orologio per il tempo scelto (resta solo la sveglia) e ricorda l'ultima durata usata.
object Silenzio {
    private fun pr(c: Context) = c.getSharedPreferences("silenzio", Context.MODE_PRIVATE)
    fun fine(c: Context) = pr(c).getLong("fine", 0L)
    fun attivo(c: Context) = fine(c) > System.currentTimeMillis()
    fun ultimaDurata(c: Context) = pr(c).getInt("ultima", 0)
    fun ultimaData(c: Context) = pr(c).getLong("quando", 0L)

    fun nome(min: Int) = if (min % 60 == 0 && min >= 60) "${min / 60} h" else if (min > 60) "${min / 60} h ${min % 60} min" else "$min min"

    private fun intento(c: Context) = PendingIntent.getBroadcast(c, 77,
        Intent(c, FineSilenzio::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    // Ritorna true se ha potuto davvero silenziare (Non disturbare). Senza permesso non fa nulla.
    fun possibile(c: Context): Boolean {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return try { nm.isNotificationPolicyAccessGranted } catch (_: Throwable) { false } ||
            c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    fun avvia(c: Context, min: Int): Boolean {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val prima = if (!attivo(c)) pr(c).edit() else null
        var fatto = false
        try {
            if (nm.isNotificationPolicyAccessGranted) {
                prima?.putInt("filtroPrima", nm.currentInterruptionFilter)?.putInt("suoneriaPrima", am.ringerMode)?.putString("modo", "policy")?.apply()
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS); fatto = true
            }
        } catch (_: Throwable) { }
        if (!fatto) try {
            val r = c.contentResolver
            prima?.putInt("zenPrima", android.provider.Settings.Global.getInt(r, "zen_mode", 0))?.putString("modo", "secure")?.apply()
            fatto = android.provider.Settings.Global.putInt(r, "zen_mode", 3)
        } catch (_: Throwable) { }
        if (!fatto) return false
        val fine = System.currentTimeMillis() + min * 60000L
        pr(c).edit().putLong("fine", fine).putInt("ultima", min).putLong("quando", System.currentTimeMillis()).apply()
        try { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fine, intento(c)) } catch (_: Throwable) { }
        return true
    }

    fun termina(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(intento(c)) } catch (_: Throwable) { }
        try {
            if (pr(c).getString("modo", "") == "secure") android.provider.Settings.Global.putInt(c.contentResolver, "zen_mode", pr(c).getInt("zenPrima", 0))
            else if (nm.isNotificationPolicyAccessGranted) nm.setInterruptionFilter(pr(c).getInt("filtroPrima", NotificationManager.INTERRUPTION_FILTER_ALL))
        } catch (_: Throwable) { }
        pr(c).edit().putLong("fine", 0L).apply()
    }
}

class FineSilenzio : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Silenzio.termina(c) }
}

class Silenzia : Activity() {
    private lateinit var info: TextView
    private var scroll: ScrollView? = null

    private var scelta = 30
    private lateinit var durata: TextView

    // La rotella cambia la durata: 5 minuti a scatto fino a 1 h, poi 15, poi 30 minuti
    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean {
        val rotella = e.action == android.view.MotionEvent.ACTION_SCROLL && e.isFromSource(android.view.InputDevice.SOURCE_ROTARY_ENCODER)
        if (rotella && !modifica) return Rotella.scorri(e, scroll) || super.onGenericMotionEvent(e)
        if (rotella) {
            val su = e.getAxisValue(android.view.MotionEvent.AXIS_SCROLL) < 0
            val passo = if (scelta < 60 || (scelta == 60 && !su)) 5 else if (scelta < 180 || (scelta == 180 && !su)) 15 else 30
            scelta = (scelta + if (su) passo else -passo).coerceIn(5, 720)
            mostraDurata(); return true
        }
        return super.onGenericMotionEvent(e)
    }

    private var modifica = false
    private fun mostraDurata() {
        durata.text = Silenzio.nome(scelta)
        durata.setTextColor(if (modifica) Stile.VERDE else Color.WHITE)
        suggerimento.text = if (modifica) "Gira la corona per cambiare il tempo, tocca il numero per fermarti" else "Tocca il numero per sceglierlo con la corona"
    }
    private lateinit var suggerimento: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Stile.dp(c, 26), Stile.dp(c, 14), Stile.dp(c, 26), Stile.dp(c, 60))
        }
        col.addView(Stile.titolo(this, "Silenzia"))
        info = Stile.nota(this, "")
        col.addView(info)
        scelta = Silenzio.ultimaDurata(this).let { if (it > 0) it else 30 }
        durata = TextView(this).apply {
            textSize = 34f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        durata.setOnClickListener { modifica = !modifica; mostraDurata() }
        suggerimento = Stile.nota(this, "")
        mostraDurata()
        col.addView(durata)
        col.addView(suggerimento)
        col.addView(Stile.tasto(this, "Silenzia", true) { avvia(scelta) })
        col.addView(Stile.nota(this, "Oppure scegli:"))
        for (m in listOf(15, 30, 60, 120, 240, 480)) col.addView(Stile.tasto(this, Silenzio.nome(m), false) { avvia(m) })
        col.addView(Stile.tasto(this, "Riattiva ora", true) { Silenzio.termina(this); aggiorna("Riattivato") })
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(col); requestFocus() }
        setContentView(scroll)
    }

    private fun avvia(min: Int) {
        if (Silenzio.avvia(this, min)) { aggiorna("Silenzioso"); return }
        // Manca il permesso: provo ad aprire la pagina di sistema, poi spiego come concederlo dal telefono/PC
        try { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } catch (_: Throwable) { }
        aggiorna("Permesso mancante: non ho silenziato. Concedilo con il comando che ti ha dato WatchP in chat.")
    }

    override fun onResume() { super.onResume(); if (!Silenzio.attivo(this) && Silenzio.fine(this) != 0L) Silenzio.termina(this); aggiorna("") }

    private fun aggiorna(msg: String) {
        val f = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ITALY)
        val sb = StringBuilder()
        if (msg.isNotEmpty()) sb.append(msg).append("\n")
        if (Silenzio.attivo(this)) sb.append("Silenzioso fino alle ").append(f.format(Silenzio.fine(this))).append("\n")
        val u = Silenzio.ultimaDurata(this)
        if (u > 0) sb.append("Ultima volta: ").append(Silenzio.nome(u)).append(" (")
            .append(java.text.SimpleDateFormat("d/M HH:mm", java.util.Locale.ITALY).format(Silenzio.ultimaData(this))).append(")")
        else sb.append("Scegli per quanto tempo")
        info.text = sb.toString()
    }
}
