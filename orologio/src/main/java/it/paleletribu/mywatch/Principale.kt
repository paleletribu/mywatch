package it.paleletribu.mywatch

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// App di WatchP per l'orologio. All'apertura NON tocca la libreria di Wear OS:
// la usa solo quando si preme un pulsante, dentro un try/catch.
class Principale : Activity() {
    private lateinit var stato: TextView
    private lateinit var cerchio: Cerchio
    private var scroll: ScrollView? = null
    private lateinit var tastoTrova: android.widget.Button
    private var cercando = false
    private val ritardo = android.os.Handler(android.os.Looper.getMainLooper())
    private val scaduto = Runnable { mostraTrova(false) }

    // Il pulsante è uno solo: «Trova telefono» diventa «Ferma» e viceversa
    private fun mostraTrova(attivo: Boolean) {
        cercando = attivo
        ritardo.removeCallbacks(scaduto)
        if (attivo) ritardo.postDelayed(scaduto, 2 * 60 * 1000L)   // se il telefono si ferma da solo
        if (!::tastoTrova.isInitialized) return
        val rosso = Color.parseColor("#FF4D4D")
        if (icone) {
            if (idxTrova >= 0) { if (attivo) anello?.aggiorna(idxTrova, "⏹", rosso) else anello?.aggiorna(idxTrova, "📍", Stile.VERDE) }
        } else {
            if (attivo) Stile.colora(this, tastoTrova, "Ferma", rosso, true)
            else Stile.colora(this, tastoTrova, "Trova telefono", Stile.VERDE, true)
        }
    }

    private var icone = false
    private var anello: Anello? = null
    private var idxTrova = -1
    private var ascoltoMenu: Any? = null
    private lateinit var colonna: LinearLayout

    private fun vista(a: Boolean) {
        icone = a
        getSharedPreferences("watchp", MODE_PRIVATE).edit().putBoolean("icone", a).apply()
        costruisci()
    }

    private fun costruisci() {
        val c = this
        colonna.removeAllViews()
        anello = null
        colonna.setPadding(if (icone) 0 else Stile.dp(c, 22), if (icone) 0 else Stile.dp(c, 40),
            if (icone) 0 else Stile.dp(c, 22), if (icone) 0 else Stile.dp(c, 56))
        if (!icone) colonna.addView(Stile.titolo(this, "WatchP"))
        data class Voce(val icona: String, val testo: String, val primario: Boolean = false, val azione: () -> Unit) { var id = "" }
        val trova = {
            sicuro {
                if (!cercando) {
                    stato.text = "Cerco il telefono…"
                    Collegamento.invia(c) { stato.text = it }
                    mostraTrova(true)
                } else {
                    Collegamento.manda(c, "/ferma", "") { stato.text = "Fermato" }
                    mostraTrova(false)
                }
            }
        }
        val tutte = listOf(
            Voce("📍", "Trova telefono", true) { trova() },
            Voce("⏰", "Sveglie") { sicuro { startActivity(Intent(c, SveglieOrologio::class.java)) } },
            Voce("❤", "Passi e battito") { sicuro { startActivity(Intent(c, SaluteOrologio::class.java)) } },
            Voce("🏆", "Segnapunti") { sicuro { startActivity(Intent(c, Segnapunti::class.java)) } },
            Voce("🔕", "Silenzia") { sicuro { startActivity(Intent(c, Silenzia::class.java)) } },
            Voce("🆘", "Chiamate SOS") { sicuro { startActivity(Intent(c, Emergenza::class.java)) } },
            Voce("🧮", "Calcolatrice") { sicuro { startActivity(Intent(c, Calcolatrice::class.java)) } },
            Voce("⚖", "Peso") { sicuro { startActivity(Intent(c, PesoOrologio::class.java)) } },
            Voce("📱", "Telefoni visti") { sicuro { Collegamento.vedi(c) { stato.text = it } } },
            Voce("⚡", "Ottimizza") { sicuro { Pulizia.ottimizza(this) { stato.text = it } } },
            Voce("🧹", "Chiudi app in background") { sicuro { stato.text = "Chiudo…"; Pulizia.chiudi(c) { stato.text = it } } },
            Voce("🔌", "Consumi") { sicuro { startActivity(Intent(c, Consumi::class.java)) } },
            Voce("🔋", "Risparmio batteria") { sicuro { Pulizia.risparmio(c) { stato.text = it } } },
            Voce("⬆", "Aggiorna app") { sicuro { Aggiornamento.avvia(c) } },
            Voce(if (icone) "Aa" else "🔣", if (icone) "Mostra testi" else "Mostra icone") { vista(!icone) },
        )
        listOf("trova", "sveglie", "salute", "segnapunti", "silenzia", "sos", "calcolatrice", "peso", "telefoni", "ottimizza", "chiudi", "consumi", "risparmio", "aggiorna", "vista")
            .forEachIndexed { k, id -> tutte[k].id = id }
        // Ordine e voci nascoste scelti sul telefono (il tasto icone/testi resta sempre in fondo)
        val ord = MenuConfig.ordine(this); val nasc = MenuConfig.nascosti(this)
        val scelte = tutte.filter { it.id == "vista" || it.id !in nasc }
        val voci = if (ord.isEmpty()) scelte else
            scelte.filter { it.id != "vista" }.sortedBy { v -> ord.indexOf(v.id).let { if (it < 0) 999 else it } } + scelte.filter { it.id == "vista" }
        idxTrova = voci.indexOfFirst { it.id == "trova" }
        if (!icone) {
            for ((i, v) in voci.withIndex()) {
                val t = Stile.tasto(this, v.testo, primario = v.primario, azione = v.azione)
                if (v.id == "trova") { tastoTrova = t }
                colonna.addView(t)
            }
        } else {
            val lato = minOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
            val elementi = voci.map { Anello.Voce(it.icona, it.testo, if (it.primario) Stile.VERDE else Stile.CARTA) }.toMutableList()
            val an = Anello(this, elementi, "Mk ⎊1.1") { i -> voci[i].azione() }
            anello = an
            colonna.addView(an, LinearLayout.LayoutParams(lato, lato))
        }
        mostraTrova(cercando)
        if (!icone) colonna.addView(Stile.nota(this, "Mk ⎊1.1"))
    }

    override fun onGenericMotionEvent(e: android.view.MotionEvent): Boolean =
        (if (icone) anello?.rotella(e) == true else Rotella.scorri(e, scroll)) || super.onGenericMotionEvent(e)

    private fun sicuro(blocco: () -> Unit) {
        try { blocco() } catch (e: Throwable) { stato.text = "Errore: ${e.javaClass.simpleName} ${e.message}" }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        icone = getSharedPreferences("watchp", MODE_PRIVATE).getBoolean("icone", false)
        colonna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.BLACK)
            setPadding(Stile.dp(c, 22), Stile.dp(c, 40), Stile.dp(c, 22), Stile.dp(c, 56))
        }
        cerchio = Cerchio(this).apply { visibility = View.GONE }
        costruisci()
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(colonna); requestFocus() }
        setContentView(scroll)
        stato = Stile.banner(this)
        // Barra di avanzamento sul bordo dell'orologio, sopra a tutto
        addContentView(cerchio, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    // Rimette in vista lo stato dell'aggiornamento, anche se lo schermo si era spento
    override fun onResume() {
        super.onResume()
        Aggiornamento.progresso = { p ->
            cerchio.visibility = if (p == -2) View.GONE else View.VISIBLE
            if (p != -2) cerchio.valore = p
        }
        Aggiornamento.messaggio = { stato.text = it }
        ascoltoMenu = MenuConfig.chiedi(this) { costruisci() }
        val p = Aggiornamento.ultimoP
        if (Aggiornamento.inCorso && p != -2) { cerchio.visibility = View.VISIBLE; cerchio.valore = p }
        if (Aggiornamento.ultimoMsg.isNotEmpty()) stato.text = Aggiornamento.ultimoMsg
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 5)
        } catch (_: Throwable) { }
    }

    override fun onPause() {
        MenuConfig.togli(this, ascoltoMenu); ascoltoMenu = null
        Aggiornamento.progresso = null; Aggiornamento.messaggio = null
        super.onPause()
    }
}
