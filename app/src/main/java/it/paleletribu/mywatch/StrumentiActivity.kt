package it.paleletribu.mywatch

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Schermata nativa con le tre aggiunte: trova-telefono col video,
// importazione assistita delle sveglie già nel telefono, importazione
// di file esportati da Huawei Health / Zepp / Samsung / Garmin / Fitbit.
// Stessa palette della pagina web (#10151C, schede #1A222C, accento #4FD1C5).
class StrumentiActivity : ComponentActivity() {
    private lateinit var statoTrova: TextView
    private lateinit var statoSveglie: TextView
    private lateinit var statoImporta: TextView
    private lateinit var statoBilancia: TextView
    private val giorniScelti = mutableSetOf<Int>()

    private val scegliFileImporta = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        statoImporta.text = "Importo…"
        lifecycleScope.launch {
            val esito = try {
                val nome = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
                    null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
                    ?: "export"
                val contenuto = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                }
                withContext(Dispatchers.IO) { Importatori.importa(this@StrumentiActivity, nome, contenuto) }
            } catch (e: Exception) {
                statoImporta.text = "Importazione non riuscita: ${e.message ?: e.javaClass.simpleName}"
                return@launch
            }
            val tipi = esito.perTipo.entries.joinToString(", ") { "${it.key}: ${it.value}" }
            statoImporta.text = "Fonte: ${esito.fonte}\n" +
                "Registri riconosciuti: ${esito.riconosciuti} " +
                "(nuovi ${esito.nuovi}, già presenti ${esito.duplicati})\n" +
                (if (tipi.isNotBlank()) "Per tipo — $tipi\n" else "") + esito.nota
        }
    }

    private val permessoBluetooth = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { aggiornaStati() }

    override fun onCreate(stato: Bundle?) {
        super.onCreate(stato)
        val colonna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#10151C"))
            setPadding(48, 48, 48, 48)
        }
        fun titolo(t: String) = TextView(this).apply {
            text = t; textSize = 22f; setTextColor(Color.parseColor("#27D3B0"))
            setPadding(0, 40, 0, 12)
        }
        fun testo(t: String) = TextView(this).apply {
            text = t; textSize = 16f; setTextColor(Color.parseColor("#C7D2DC"))
            setPadding(0, 8, 0, 8)
        }
        fun tasto(t: String, azione: () -> Unit) = Button(this).apply {
            text = t; textSize = 16f; isAllCaps = false
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 80f
                setColor(Color.parseColor("#1B2630"))
                setStroke(3, Color.parseColor("#5527D3B0"))
            }
            stateListAnimator = null
            setPadding(32, 28, 32, 28)
            setOnClickListener { azione() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = 18 }
        }
        fun campo(suggerimento: String, tipo: Int = InputType.TYPE_CLASS_TEXT) = EditText(this).apply {
            hint = suggerimento; inputType = tipo
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#93A1B0"))
        }

        // --- Trova telefono ---
        colonna.addView(titolo("Trova telefono"))
        colonna.addView(testo(
            "Quando dall'orologio cerchi il telefono, MyWatch ascolta la notifica " +
            "che compare sul telefono e fa partire il video del vetro opaco a tutto " +
            "schermo, con volume alto e vibrazione.\n" +
            "Serve il permesso «accesso alle notifiche»: Android lo concede solo " +
            "dalle impostazioni. Se il trova-telefono dell'orologio non fa comparire " +
            "nessuna notifica sul telefono, il video non parte da solo: in quel caso " +
            "sotto non vedrai nessun evento rilevato."))
        statoTrova = testo("")
        colonna.addView(statoTrova)
        colonna.addView(tasto("Apri impostazioni accesso notifiche") {
            TrovaTelefono.apriImpostazioni(this)
        })
        colonna.addView(tasto("Avvia diagnosi notifiche (90 s)") {
            TrovaTelefono.avviaDiagnosi(this)
            aggiornaStati()
        })
        colonna.addView(tasto("Aggiorna l'elenco della diagnosi") { aggiornaStati() })
        colonna.addView(tasto("Prova il video") {
            startActivity(Intent(this, TrovaTelefonoActivity::class.java))
        })
        // I passi che hanno chiuso l'app restano disattivati; qui si riattivano tutti
        colonna.addView(tasto("Riattiva i passi disattivati e riprova") {
            for (n in listOf("salta", "in_corso")) DiagnosiTrova.scriviRighe(this, n, emptyList())
            for (n in listOf("problema", "errore", "errore_letto")) DiagnosiTrova.scriviTesto(this, n, "")
            aggiornaStati()
            startActivity(Intent(this, TrovaTelefonoActivity::class.java))
        })

        // --- Sveglie già nel telefono ---
        colonna.addView(titolo("Sveglie già nel telefono"))
        colonna.addView(testo(
            "Android non consente a MyWatch di leggere tutte le sveglie dell'app " +
            "Orologio: si vede solo la prossima che suonerà. Le altre si ricopiano " +
            "una volta sola qui sotto, poi le gestisce MyWatch insieme alle sue."))
        statoSveglie = testo("")
        colonna.addView(statoSveglie)
        val etichetta = campo("Etichetta (es. Lodi)")
        val ora = campo("Ora (0-23)", InputType.TYPE_CLASS_NUMBER)
        val minuto = campo("Minuto (0-59)", InputType.TYPE_CLASS_NUMBER)
        colonna.addView(etichetta); colonna.addView(ora); colonna.addView(minuto)
        val nomiGiorni = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")
        // Due righe (4 + 3) con colonne di pari larghezza: su schermo stretto
        // i sette giorni in fila si spezzavano ("Dom" andava a capo).
        val righeGiorni = listOf(LinearLayout(this), LinearLayout(this))
        righeGiorni.forEach { it.orientation = LinearLayout.HORIZONTAL; colonna.addView(it) }
        nomiGiorni.forEachIndexed { i, nome ->
            righeGiorni[if (i < 4) 0 else 1].addView(CheckBox(this).apply {
                text = nome; setTextColor(Color.WHITE); maxLines = 1
                setOnCheckedChangeListener { _, scelto ->
                    if (scelto) giorniScelti += i + 1 else giorniScelti -= i + 1
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        colonna.addView(testo("Senza giorni selezionati suona una volta sola."))
        colonna.addView(tasto("Importa questa sveglia in MyWatch") {
            val o = ora.text.toString().toIntOrNull()
            val m = minuto.text.toString().toIntOrNull()
            if (o == null || m == null || o !in 0..23 || m !in 0..59) {
                statoSveglie.text = "Scrivi ora (0-23) e minuto (0-59) della sveglia da importare."
            } else {
                Sveglie.importa(this, etichetta.text.toString().trim(), o, m, giorniScelti.toList())
                statoSveglie.text = "Importata: %02d:%02d %s. Ora è tra le sveglie di MyWatch."
                    .format(o, m, etichetta.text.toString().trim())
                aggiornaStati()
            }
        })

        // --- Bilancia Xiaomi ---
        colonna.addView(titolo("Bilancia Xiaomi"))
        colonna.addView(testo(
            "MyWatch ascolta il Bluetooth e, quando sali sulla Mi Body Composition " +
            "Scale 2, registra il peso da solo e lo aggiunge alla scheda Peso. " +
            "Serve il permesso Bluetooth e il Bluetooth acceso. Conta solo la " +
            "pesata stabile (a display fermo). Per la massa grassa servono altezza, " +
            "età e sesso: per ora si salva il peso."))
        statoBilancia = testo("")
        colonna.addView(statoBilancia)
        colonna.addView(tasto("Consenti Bluetooth e attiva l'ascolto") {
            if (Bilancia.permessiOk(this)) aggiornaStati()
            else permessoBluetooth.launch(Bilancia.permessiNecessari())
        })

        // --- Importa dati da altri orologi/app ---
        colonna.addView(titolo("Importa dati (Huawei, Zepp, Samsung, Garmin, Fitbit)"))
        colonna.addView(testo(
            "Scegli il file esportato dall'app dell'orologio o della bilancia " +
            "(CSV, JSON o ZIP). MyWatch riconosce passi, battito, sonno, peso, " +
            "massa grassa, BMI, acqua, ossa, muscoli, proteine, grasso viscerale, " +
            "metabolismo basale, altezza, distanza e calorie, li salva nel suo archivio locale " +
            "senza doppioni e conserva anche il file originale. Se il formato " +
            "non si riconosce, lo segnala e non inventa dati. I dati importati " +
            "compaiono nelle schede Peso, Andamento e Oggi.\n\n" +
            "Zepp Life (bilancia Xiaomi, Mi Band): nell'app tocca Profilo → " +
            "Impostazioni → Informazioni → «Esercita i diritti dell'utente» → " +
            "Esporta dati; ti arriva un file ZIP: sceglilo qui sotto senza aprirlo. " +
            "Huawei Health: Privacy → Richiedi i tuoi dati → Salute."))
        statoImporta = testo("Archivio locale: ${Importatori.totaleArchivio(this)} registri.")
        colonna.addView(statoImporta)
        colonna.addView(tasto("Scegli file da importare") {
            scegliFileImporta.launch(arrayOf("*/*"))
        })

        // Android 15 disegna sotto le barre di sistema: si lascia spazio sopra
        // (stato) e sotto (tasti di navigazione), così nulla si sovrappone.
        val scorrevole = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#10151C"))
            clipToPadding = false
            addView(colonna)
        }
        ViewCompat.setOnApplyWindowInsetsListener(scorrevole) { vista, margini ->
            val b = margini.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            vista.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(scorrevole)
    }

    override fun onResume() {
        super.onResume()
        aggiornaStati()
    }

    private var orologiWear = "controllo…"

    private fun aggiornaStati() {
        if (!::statoTrova.isInitialized) return
        statoBilancia.text = Bilancia.avvia(this) + "\nPesate ricevute: ${Bilancia.totale(this)}" +
            "\nUltima: ${Bilancia.ultima(this)}"
        statoTrova.text = "Accesso alle notifiche: " +
            (if (TrovaTelefono.accessoConcesso(this)) "concesso" else "NON concesso") +
            "\nUltimo evento rilevato: ${TrovaTelefono.ultimoEvento(this)}" + DiagnosiTrova.riassunto(this) +
            "\n\n" + TrovaTelefono.diagnosiTesto(this) + "\nOrologi nel canale Wear OS: " + orologiWear
        try {
            com.google.android.gms.wearable.Wearable.getNodeClient(this).connectedNodes
                .addOnSuccessListener { n ->
                    orologiWear = if (n.isEmpty()) "nessuno" else n.joinToString(", ") { it.displayName }
                    statoTrova.text = statoTrova.text.toString().substringBefore("\nOrologi nel canale") +
                        "\nOrologi nel canale Wear OS: " + orologiWear
                }
                .addOnFailureListener { orologiWear = "non disponibile (" + it.message + ")" }
        } catch (e: Exception) { orologiWear = "non disponibile" }
        val prossima = Sveglie.prossimaSistema(this)
        val base = if (prossima == null) "Prossima sveglia di sistema: nessuna attiva."
            else "Prossima sveglia di sistema: %02d:%02d (giorno %d della settimana)."
                .format(prossima.getInt("ora"), prossima.getInt("minuto"), prossima.getInt("giorno"))
        if (!statoSveglie.text.startsWith("Importata")) statoSveglie.text = base
    }
}
