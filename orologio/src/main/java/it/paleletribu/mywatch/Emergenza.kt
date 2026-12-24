package it.paleletribu.mywatch

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Spegne e riaccende il gesto SOS di sistema (pressioni ripetute del tasto).
// È un'impostazione protetta di Android: si può cambiare da qui solo dopo aver dato una volta, via ADB:
//   adb shell pm grant it.paleletribu.mywatch android.permission.WRITE_SECURE_SETTINGS
// Senza il permesso si aprono le Impostazioni. Il 112 resta sempre componibile a mano.
object GestoSos {
    private const val CHIAVE = "emergency_gesture_enabled"

    fun permesso(c: Context) =
        c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    // null = l'orologio non dice com'è impostato
    fun acceso(c: Context): Boolean? = try {
        Settings.Secure.getString(c.contentResolver, CHIAVE)?.let { it != "0" }
    } catch (_: Throwable) { null }

    // true solo se, riletto, il valore è davvero quello chiesto
    fun imposta(c: Context, si: Boolean): Boolean = try {
        Settings.Secure.putInt(c.contentResolver, CHIAVE, if (si) 1 else 0) && acceso(c) == si
    } catch (_: Throwable) { false }
}

class Emergenza : Activity() {
    private lateinit var info: TextView
    private lateinit var tasto: Button
    private var scroll: ScrollView? = null

    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean =
        Rotella.scorri(e, scroll) || super.onGenericMotionEvent(e)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Stile.dp(c, 26), Stile.dp(c, 40), Stile.dp(c, 26), Stile.dp(c, 60))
        }
        col.addView(Stile.titolo(this, "Chiamate SOS"))
        info = Stile.nota(this, "")
        col.addView(info)
        tasto = Stile.tasto(this, "Disattiva", true) { premuto() }
        col.addView(tasto)
        col.addView(Stile.tasto(this, "Apri Impostazioni", false) { impostazioni() })
        col.addView(Stile.nota(this, "Riguarda la chiamata che parte premendo più volte il tasto. Il 112 si può sempre comporre a mano."))
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(col); requestFocus() }
        setContentView(scroll)
    }

    override fun onResume() { super.onResume(); aggiorna("") }

    private fun premuto() {
        if (!GestoSos.permesso(this)) { impostazioni(); return }
        val nuovo = GestoSos.acceso(this) == false
        aggiorna(if (GestoSos.imposta(this, nuovo)) "Fatto. Controlla in Impostazioni che risulti ${if (nuovo) "acceso" else "spento"}."
            else "L'orologio non ha accettato la modifica: usa Impostazioni.")
    }

    private fun impostazioni() {
        try { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        catch (_: Throwable) { aggiorna("Apri tu le Impostazioni dell'orologio e cerca la voce SOS o emergenza.") }
    }

    private fun aggiorna(msg: String) {
        val stato = GestoSos.acceso(this)
        tasto.text = if (stato == false) "Riattiva" else "Disattiva"
        val righe = mutableListOf<String>()
        if (msg.isNotEmpty()) righe.add(msg)
        righe.add(when (stato) { true -> "Ora: acceso"; false -> "Ora: spento"; null -> "Stato non leggibile da qui" })
        if (!GestoSos.permesso(this)) righe.add("Manca il permesso: il tasto apre le Impostazioni, cerca la voce SOS o emergenza.")
        info.text = righe.joinToString("\n")
    }
}
